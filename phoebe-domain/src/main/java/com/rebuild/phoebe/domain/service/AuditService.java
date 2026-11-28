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
import com.rebuild.phoebe.domain.entity.AuditResult;
import com.rebuild.phoebe.domain.entity.AuditTask;
import com.rebuild.phoebe.domain.enums.AuditMode;
import com.rebuild.phoebe.domain.enums.AuditWritebackMode;
import com.rebuild.phoebe.domain.repository.AuditResultRepository;
import com.rebuild.phoebe.domain.service.audit.AuditResultNotifyService;
import com.rebuild.phoebe.domain.enums.AuditStatus;
import com.rebuild.phoebe.domain.enums.AuditTargetType;
import com.rebuild.phoebe.domain.repository.AuditTaskRepository;
import lombok.RequiredArgsConstructor;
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
    private final OpLogService opLog;
    private final AuditResultRepository auditResultRepository;
    private final AuditResultNotifyService auditResultNotifyService;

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
        t.setAuditMode(AuditMode.INCREMENT);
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
            t = decide(t, false, "机器预审拒绝：含违禁词 " + String.join("、", banned), null,
                    List.of("含违禁词：" + String.join("、", banned)));
        } else if (props.isAutoApprove()) {
            t = decide(t, true, "自动审核通过（模拟）", null, List.of());
        }
        return t;
    }

    @Transactional
    public AuditTask approve(Long taskId, String remark) {
        return decide(pending(taskId), true, remark, UserContext.userIdOrNull(), List.of());
    }

    @Transactional
    public AuditTask reject(Long taskId, String reason) {
        if (reason == null || reason.isBlank()) {
            throw BizException.badRequest("拒绝时必须填写拒绝理由");
        }
        return decide(pending(taskId), false, reason, UserContext.userIdOrNull(), List.of());
    }

    /**
     * 巡审：对已审核通过（已上线）的物料复查并拒绝。生成一条巡审任务与巡审结果，
     * 回写后物料下线；TASK 模式下由 auditNotifyTask PATROL 处理。
     */
    @Transactional
    public AuditTask patrolReject(Long approvedTaskId, String reason) {
        if (reason == null || reason.isBlank()) {
            throw BizException.badRequest("巡审拒绝必须填写理由");
        }
        AuditTask origin = get(approvedTaskId);
        if (origin.getStatus() != AuditStatus.APPROVED) {
            throw BizException.state("只能对审核通过的物料发起巡审");
        }
        AuditTask t = new AuditTask();
        t.setAccountId(origin.getAccountId());
        t.setTargetType(origin.getTargetType());
        t.setTargetId(origin.getTargetId());
        t.setTargetVersion(origin.getTargetVersion());
        t.setTitle(origin.getTitle());
        t.setSnapshot(origin.getSnapshot());
        t.setStatus(AuditStatus.PENDING);
        t.setAuditMode(AuditMode.PATROL);
        t.setPreCheckResult("巡审（原审核任务 #" + approvedTaskId + "）");
        t = repository.save(t);
        return decide(t, false, reason, UserContext.userIdOrNull(), List.of());
    }

    public List<AuditResult> recentResults() {
        return auditResultRepository.findTop100ByOrderByIdDesc();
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

    /**
     * 审核结论：任务置为通过/拒绝，并产出一条审核结果（模拟外部审核系统）。
     * 人审结论把理由记为人审理由；机器结论（auditorId 为空）记为机审理由。
     * SYNC 模式立即回写物料；TASK 模式等 auditNotifyTask 回写。
     */
    private AuditTask decide(AuditTask t, boolean approved, String reason, Long auditorId, List<String> machineReasons) {
        t.setStatus(approved ? AuditStatus.APPROVED : AuditStatus.REJECTED);
        t.setReason(reason);
        t.setAuditorId(auditorId);
        t.setAuditedAt(LocalDateTime.now());
        AuditTask saved = repository.save(t);

        AuditResult result = new AuditResult();
        result.setAuditTaskId(saved.getId());
        result.setAccountId(saved.getAccountId());
        result.setMaterialType(saved.getTargetType());
        result.setMaterialId(saved.getTargetId());
        result.setStatus(saved.getStatus());
        result.setAuditMode(saved.getAuditMode() == null ? AuditMode.INCREMENT : saved.getAuditMode());
        result.setAuditorId(auditorId);
        boolean manual = auditorId != null && machineReasons.isEmpty();
        if (!approved) {
            result.setManualReasons(manual ? toJson(List.of(reason)) : null);
            result.setMachineReasons(toJson(manual ? List.of() : (machineReasons.isEmpty() ? List.of(reason) : machineReasons)));
        }
        result.setCompleted(0);
        auditResultRepository.save(result);
        if (props.getWritebackMode() == AuditWritebackMode.SYNC) {
            auditResultNotifyService.notifyMaterial(saved.getTargetType(), saved.getTargetId());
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
