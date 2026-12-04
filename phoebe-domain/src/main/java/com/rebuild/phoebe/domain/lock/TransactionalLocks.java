package com.rebuild.phoebe.domain.lock;

import com.rebuild.phoebe.common.BizException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 持有到事务结束的锁。
 * <p>
 * "先检查冲突、再写排期"这类操作，锁必须在<b>事务提交之后</b>才释放：
 * 如果在方法内 finally 释放，锁已经放开而事务还没提交，下一个请求读不到刚写的排期，照样通过冲突检查。
 * 所以这里加锁后注册事务同步回调，在 afterCompletion（提交或回滚之后）统一释放。
 * <p>
 * 同一事务内对同一个 key 重复加锁直接跳过（批量复制问题时同一个词可能出现多次），相当于事务级可重入。
 */
@Slf4j
@Component
public class TransactionalLocks {
    public static final Duration DEFAULT_TTL = Duration.ofSeconds(30);
    public static final Duration DEFAULT_WAIT = Duration.ofSeconds(3);

    private final DistributedLock lock;

    public TransactionalLocks(DistributedLock lock) {
        this.lock = lock;
    }

    public void lockUntilTransactionEnd(String key) {
        lockUntilTransactionEnd(key, DEFAULT_TTL, DEFAULT_WAIT);
    }

    public void lockUntilTransactionEnd(String key, Duration ttl, Duration wait) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("lockUntilTransactionEnd 必须在事务内调用: " + key);
        }
        Map<String, String> held = heldLocks();
        if (held.containsKey(key)) {
            return;
        }
        String token;
        try {
            token = lock.tryLock(key, ttl, wait);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw BizException.state("操作被中断，请稍后重试");
        }
        if (token == null) {
            log.warn("lock busy: {}", key);
            throw BizException.state("该关键词正在被其他操作处理，请稍后重试");
        }
        held.put(key, token);
    }

    @SuppressWarnings("unchecked")
    private Map<String, String> heldLocks() {
        Map<String, String> held = (Map<String, String>) TransactionSynchronizationManager.getResource(this);
        if (held == null) {
            Map<String, String> created = new LinkedHashMap<>();
            TransactionSynchronizationManager.bindResource(this, created);
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    TransactionSynchronizationManager.unbindResourceIfPossible(TransactionalLocks.this);
                    created.forEach((k, t) -> {
                        if (!lock.unlock(k, t)) {
                            // 锁已过期（临界区超过 ttl）：记录下来，靠数据库层兜底
                            log.warn("lock expired before transaction end: {}", k);
                        }
                    });
                }
            });
            held = created;
        }
        return held;
    }
}
