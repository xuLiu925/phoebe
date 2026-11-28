package com.rebuild.phoebe.domain.service;

import com.rebuild.phoebe.domain.repository.Pages;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import java.util.ArrayList;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rebuild.phoebe.common.BizException;
import com.rebuild.phoebe.common.PageResult;
import com.rebuild.phoebe.common.UserContext;
import com.rebuild.phoebe.domain.config.AuditProperties;
import com.rebuild.phoebe.domain.entity.AuditTask;
import com.rebuild.phoebe.domain.enums.AuditStatus;
import com.rebuild.phoebe.domain.enums.AuditTargetType;
import com.rebuild.phoebe.domain.repository.AuditTaskRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 模拟审核（快照式）。提交时保存内容快照，审核结果回写到对应物料。
 * 真实产品：业审承诺 3 个工作日 [P:B]，可优审；此处为人工审核台 + 可选自动通过。
 */
@Service
@RequiredArgsConstructor
public class AuditService {
    private final AuditTaskRepository repository;
    private final AuditProperties props;
    private final ContentChecker checker;
    private final ObjectMapper objectMapper;
    private final ObjectProvider<AuditTargetHandler> handlers;
    private final OpLogService opLog;

    @Transactional
    public AuditTask submit(Long accountId, AuditTargetType type, Long targetId, int version,
                            String title, Object snapshot, List<String> preCheckWarnings) {
        // 同一对象的旧待审任务作废（逐条改状态，持久化上下文中的实体同步更新）
        List<AuditTask> stale = repository.findByTargetTypeAndTargetIdAndStatus(type, targetId, AuditStatus.PENDING);
        stale.forEach(old -> old.setStatus(AuditStatus.CANCELED));
        repository.saveAll(stale);

        String snapshotJson = toJson(snapshot);
        List<String> banned = checker.bannedWords(snapshotJson);

        AuditTask t = new AuditTask();
        t.setAccountId(accountId);
        t.setTargetType(type);
        t.setTargetId(targetId);
        t.setTargetVersion(version);
        t.setTitle(title != null && title.length() > 250 ? title.substring(0, 250) : title);
        t.setSnapshot(snapshotJson);
        t.setStatus(AuditStatus.PENDING);
        StringBuilder pre = new StringBuilder();
        if (!banned.isEmpty()) {
            pre.append("命中违禁词: ").append(String.join("、", banned)).append("；");
        }
        if (preCheckWarnings != null && !preCheckWarnings.isEmpty()) {
            pre.append(String.join("；", preCheckWarnings));
        }
        t.setPreCheckResult(pre.length() == 0 ? "机器预审通过" : truncate(pre.toString(), 500));
        t = repository.save(t);

        if (!banned.isEmpty()) {
            t = decide(t, false, "机器预审拒绝：含违禁词 " + String.join("、", banned), null);
        } else if (props.isAutoApprove()) {
            t = decide(t, true, "自动审核通过（模拟）", null);
        }
        return t;
    }

    @Transactional
    public AuditTask approve(Long taskId, String remark) {
        return decide(pending(taskId), true, remark, UserContext.userIdOrNull());
    }

    @Transactional
    public AuditTask reject(Long taskId, String reason) {
        if (reason == null || reason.isBlank()) {
            throw BizException.badRequest("拒绝时必须填写拒绝理由");
        }
        return decide(pending(taskId), false, reason, UserContext.userIdOrNull());
    }

    private AuditTask pending(Long taskId) {
        AuditTask t = repository.findById(taskId).orElse(null);
        if (t == null) {
            throw BizException.notFound("审核任务");
        }
        if (t.getStatus() != AuditStatus.PENDING) {
            throw BizException.state("该审核任务已处理");
        }
        return t;
    }

    private AuditTask decide(AuditTask t, boolean approved, String reason, Long auditorId) {
        t.setStatus(approved ? AuditStatus.APPROVED : AuditStatus.REJECTED);
        t.setReason(reason);
        t.setAuditorId(auditorId);
        t.setAuditedAt(LocalDateTime.now());
        AuditTask saved = repository.save(t);
        AuditTargetHandler h = handlers.orderedStream()
                .filter(x -> x.type() == saved.getTargetType())
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("no audit handler for " + saved.getTargetType()));
        if (approved) {
            h.onApproved(saved);
        } else {
            h.onRejected(saved, reason);
        }
        opLog.log(saved.getAccountId(), "AUDIT", saved.getId(), approved ? "APPROVE" : "REJECT",
                saved.getTargetType() + "#" + saved.getTargetId() + " " + (reason == null ? "" : reason));
        return saved;
    }

    public PageResult<AuditTask> page(AuditStatus status, AuditTargetType type, int pageNo, int size) {
        Specification<AuditTask> spec = (root, q, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (status != null) {
                ps.add(cb.equal(root.get("status"), status));
            }
            if (type != null) {
                ps.add(cb.equal(root.get("targetType"), type));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
        return Pages.result(repository.findAll(spec, Pages.idDesc(pageNo, size)));
    }

    public AuditTask get(Long id) {
        AuditTask t = repository.findById(id).orElse(null);
        if (t == null) {
            throw BizException.notFound("审核任务");
        }
        return t;
    }

    private String toJson(Object o) {
        try {
            return o instanceof String s ? s : objectMapper.writeValueAsString(o);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String truncate(String s, int n) {
        return s.length() > n ? s.substring(0, n) : s;
    }
}
