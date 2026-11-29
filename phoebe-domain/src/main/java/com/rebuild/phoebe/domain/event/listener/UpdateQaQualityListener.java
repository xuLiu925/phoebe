package com.rebuild.phoebe.domain.event.listener;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import com.rebuild.phoebe.common.TextRules;
import com.rebuild.phoebe.domain.common.utils.JsonUtils;
import com.rebuild.phoebe.domain.dto.QaAttachInfo;
import com.rebuild.phoebe.domain.entity.QuestionAnswer;
import com.rebuild.phoebe.domain.event.UpdateQaQualityEvent;
import com.rebuild.phoebe.domain.repository.QuestionAnswerRepository;
import com.rebuild.phoebe.domain.service.ContentChecker;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 问答质量分计算。
 * <p>
 * 原项目质量分来自外部质量服务，算法 [U]；重建版用文本规则模拟 [I]：
 * 基础 3 分；答案（去 HTML）≥600 字符 +1；有分段（≥2 个段落/换行标签）+1；
 * 命中违禁词 -2；问题不是疑问句 -1；结果限制在 1~5。
 */
@Slf4j
@Service
public class UpdateQaQualityListener {
    static final long LOCK_MILLIS = 10_000;
    static final long LOCK_WAIT_MILLIS = 100;
    static final int MAX_RETRY = 3;

    private record LockValue(String token, long expireAt) {
    }

    /** 单条问答的更新锁（原项目放在 Redis，重建版单进程放内存）。 */
    private static final java.util.concurrent.ConcurrentHashMap<String, LockValue> LOCKS = new java.util.concurrent.ConcurrentHashMap<>();

    @Autowired
    private QuestionAnswerRepository qaRepository;
    @Autowired
    private ContentChecker contentChecker;
    @PersistenceContext
    private EntityManager entityManager;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onUpdateQaQuality(UpdateQaQualityEvent event) {
        log.info("listen to update qa quality event: {}", JsonUtils.toJson(event));
        updateQaQuality(event);
    }

    /** 同步计算并写回，返回更新的条数。 */
    public int updateQaQuality(UpdateQaQualityEvent event) {
        if (event == null || event.getQaIds() == null || event.getQaIds().isEmpty()) {
            return 0;
        }
        int updated = 0;
        for (QuestionAnswer qa : qaRepository.findAllById(event.getQaIds())) {
            // 同一条问答同一时间只允许一个更新（原项目 Redis key = aderId_ideaId，10 秒过期），失败重试
            String key = String.format("%s_%s", qa.getAccountId(), qa.getId());
            String token = null;
            try {
                token = lock(key);
                runWithRetry(() -> doUpdateQaQuality(qa));
                updated++;
            } catch (Exception ex) {
                log.error("update qa quality failed, qaId: {}", qa.getId(), ex);
            } finally {
                unlock(key, token);
            }
        }
        log.info("update qa quality finished, updated: {}", updated);
        return updated;
    }

    /** 等待锁释放（或过期）后加锁，返回本次加锁的标记。 */
    public String lock(String key) throws InterruptedException {
        String token = java.util.UUID.randomUUID().toString();
        while (true) {
            long now = System.currentTimeMillis();
            LockValue mine = new LockValue(token, now + LOCK_MILLIS);
            LockValue cur = LOCKS.compute(key, (k, v) -> v == null || v.expireAt() < now ? mine : v);
            if (cur == mine) {
                return token;
            }
            Thread.sleep(LOCK_WAIT_MILLIS);
        }
    }

    public void unlock(String key, String token) {
        if (token != null) {
            LOCKS.computeIfPresent(key, (k, v) -> token.equals(v.token()) ? null : v);
        }
    }

    public boolean isLocked(String key) {
        LockValue v = LOCKS.get(key);
        return v != null && v.expireAt() >= System.currentTimeMillis();
    }

    /** 失败重试（原项目 RetryUtils.runWithRetry），最多 {@value #MAX_RETRY} 次。 */
    public static void runWithRetry(Runnable r) {
        RuntimeException last = null;
        for (int i = 0; i < MAX_RETRY; i++) {
            try {
                r.run();
                return;
            } catch (RuntimeException e) {
                last = e;
                log.warn("retry {} failed: {}", i + 1, e.getMessage());
            }
        }
        throw last;
    }

    private void doUpdateQaQuality(QuestionAnswer qa) {
        QaAttachInfo info = Optional.ofNullable(JsonUtils.fromJson(qa.getAttachInfo(), QaAttachInfo.class))
                .orElseGet(QaAttachInfo::new);
        List<String> reasons = new ArrayList<>();
        info.setQuality(calculate(qa, reasons));
        info.setQualityReason(String.join("；", reasons));
        info.setQualityTime(LocalDateTime.now());
        // 只写 attach_info 一列（不动乐观锁版本），异步执行时不会与用户编辑冲突
        qaRepository.updateAttachInfo(qa.getId(), JsonUtils.toJson(info), LocalDateTime.now());
        if (entityManager.contains(qa)) {
            // 同步调用且处于外层事务中时，让持久化上下文里的实体读到新值
            entityManager.refresh(qa);
        }
    }

    int calculate(QuestionAnswer qa, List<String> reasons) {
        int score = 3;
        String answer = qa.getAnswer() == null ? "" : qa.getAnswer();
        String plain = TextRules.stripHtml(answer);
        if (TextRules.countChars(plain) >= 600) {
            score++;
            reasons.add("答案充实 +1");
        }
        int paragraphs = answer.split("(?i)</p>|<br\\s*/?>|\\n").length;
        if (paragraphs >= 2) {
            score++;
            reasons.add("有分段 +1");
        }
        if (!contentChecker.bannedWords(qa.getQuestion(), plain).isEmpty()) {
            score -= 2;
            reasons.add("命中违禁词 -2");
        }
        String q = qa.getQuestion() == null ? "" : qa.getQuestion();
        if (!(q.endsWith("?") || q.endsWith("？") || q.matches(".*(吗|呢|什么|怎么|如何|哪|多少|几|为什么|是否).*"))) {
            score--;
            reasons.add("问题不是疑问句 -1");
        }
        return Math.max(1, Math.min(5, score));
    }
}
