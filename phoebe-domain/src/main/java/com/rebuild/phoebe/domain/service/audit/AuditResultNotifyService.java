package com.rebuild.phoebe.domain.service.audit;

import com.fasterxml.jackson.core.type.TypeReference;
import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.Lists;
import com.rebuild.phoebe.domain.common.utils.JsonUtils;
import com.rebuild.phoebe.domain.entity.AuditResult;
import com.rebuild.phoebe.domain.entity.AuditTask;
import com.rebuild.phoebe.domain.enums.AuditMode;
import com.rebuild.phoebe.domain.enums.AuditStatus;
import com.rebuild.phoebe.domain.enums.AuditTargetType;
import com.rebuild.phoebe.domain.event.UpdateQaQualityEvent;
import com.rebuild.phoebe.domain.repository.AuditResultRepository;
import com.rebuild.phoebe.domain.repository.AuditTaskRepository;
import com.rebuild.phoebe.domain.service.AuditTargetHandler;
import com.rebuild.phoebe.domain.service.frontchain.PlanFrontChainPublisher;
import com.rebuild.phoebe.domain.service.hialert.HiAlertType;
import com.rebuild.phoebe.domain.service.hialert.PhoebeWarningAlertHelper;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 审核结果回写（对应原项目审核回写定时任务的处理逻辑）。
 * <ol>
 *   <li>取所有未完成的审核结果；默认只处理增量审核，传 PATROL 只处理巡审</li>
 *   <li>同一个物料可能有多条结果，取创建时间最新的一条（其余的作为日志一并标记完成）</li>
 *   <li>理由：人审理由优先，没有人审理由时用机审理由</li>
 *   <li>回写物料（通知业务）；成功后把该物料本批所有结果标记为已完成，失败的留到下次</li>
 *   <li>审核通过的问答发出“待计算质量分”事件；所有涉及的计划刷新前链状态</li>
 * </ol>
 */
@Slf4j
@Service
public class AuditResultNotifyService {
    private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() {
    };

    @Autowired
    private AuditResultRepository auditResultRepository;
    @Autowired
    private AuditTaskRepository auditTaskRepository;
    @Autowired
    private ObjectProvider<AuditTargetHandler> handlers;
    @Autowired
    private ApplicationEventPublisher eventPublisher;
    @Autowired
    private PlanFrontChainPublisher planFrontChainPublisher;
    @Autowired
    private PhoebeWarningAlertHelper hiWarningAlert;

    @Data
    public static class NotifySummary {
        private int results;
        private int materials;
        private int success;
        private int failed;
        private List<Long> passedQaIds = Lists.newArrayList();
    }

    /** 定时任务入口。 */
    @Transactional
    public NotifySummary notifyAll(AuditMode mode) {
        List<AuditResult> resultList = auditResultRepository.findByCompletedOrderByIdAsc(0).stream()
                .filter(e -> (mode == AuditMode.PATROL) == (e.getAuditMode() == AuditMode.PATROL))
                .collect(Collectors.toList());
        return process(resultList);
    }

    /** 同步回写某个物料（SYNC 模式下审核后立即调用）。 */
    @Transactional
    public NotifySummary notifyMaterial(AuditTargetType type, Long materialId) {
        return process(auditResultRepository.findByMaterialTypeAndMaterialIdAndCompleted(type, materialId, 0));
    }

    private NotifySummary process(List<AuditResult> resultList) {
        NotifySummary summary = new NotifySummary();
        summary.setResults(resultList.size());
        log.info("get audit result size: {}", resultList.size());

        // 每个物料对应最新的审核记录
        Map<String, AuditResult> uniqMap = new HashMap<>();
        ArrayListMultimap<String, AuditResult> logMap = ArrayListMultimap.create();
        for (AuditResult entity : resultList) {
            String key = entity.getMaterialType() + "#" + entity.getMaterialId();
            logMap.put(key, entity);
            AuditResult exist = uniqMap.get(key);
            if (exist != null && Comparator.comparing(AuditResult::getCreatedAt, Comparator.nullsFirst(Comparator.naturalOrder()))
                    .thenComparing(AuditResult::getId).compare(entity, exist) < 0) {
                continue;
            }
            uniqMap.put(key, entity);
        }
        summary.setMaterials(uniqMap.size());
        log.info("get audit result uniq size: {}", uniqMap.size());

        for (Map.Entry<String, AuditResult> e : uniqMap.entrySet()) {
            AuditResult newest = e.getValue();
            try {
                log.info("material doing audit {}", JsonUtils.toJson(newest));
                notifyProduct(newest);
                LocalDateTime now = LocalDateTime.now();
                logMap.get(e.getKey()).forEach(r -> {
                    r.setCompleted(1);
                    r.setCompletedAt(now);
                });
                auditResultRepository.saveAll(logMap.get(e.getKey()));
                summary.setSuccess(summary.getSuccess() + 1);
                if (newest.getMaterialType() == AuditTargetType.QA && newest.getStatus() == AuditStatus.APPROVED) {
                    summary.getPassedQaIds().add(newest.getMaterialId());
                }
            } catch (Exception ex) {
                log.error("notify audit result failed, material: {}", e.getKey(), ex);
                summary.setFailed(summary.getFailed() + 1);
                hiWarningAlert.asyncSendByType(HiAlertType.TASK,
                        "审核结果回写失败，物料 " + e.getKey() + "：" + ex.getMessage());
            }
        }
        if (!summary.getPassedQaIds().isEmpty()) {
            // 审核通过的问答等待计算质量分（对应原项目 PASSED_IDEA_WAIT_FOR_CREATING_RECOM_TASK）
            eventPublisher.publishEvent(UpdateQaQualityEvent.builder().qaIds(summary.getPassedQaIds()).build());
        }
        log.info("audit notify finished: {}", JsonUtils.toJson(summary));
        return summary;
    }

    private void notifyProduct(AuditResult result) {
        AuditTask task = auditTaskRepository.findById(result.getAuditTaskId())
                .orElseThrow(() -> new IllegalStateException("audit task not found: " + result.getAuditTaskId()));
        AuditTargetHandler handler = handlers.orderedStream()
                .filter(x -> x.type() == result.getMaterialType())
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("no audit handler for " + result.getMaterialType()));
        if (result.getStatus() == AuditStatus.APPROVED) {
            handler.onApproved(task);
        } else {
            handler.onRejected(task, buildReason(result));
        }
        Long planId = handler.planIdOf(task);
        if (planId != null) {
            planFrontChainPublisher.publish(result.getAccountId(), planId);
        }
    }

    /** 人审理由优先，其次机审理由。 */
    public static String buildReason(AuditResult result) {
        List<String> manual = parse(result.getManualReasons());
        if (!manual.isEmpty()) {
            return manual.get(0);
        }
        List<String> machine = parse(result.getMachineReasons());
        return machine.isEmpty() ? "审核未通过" : String.join("；", machine);
    }

    private static List<String> parse(String json) {
        if (StringUtils.isBlank(json)) {
            return Lists.newArrayList();
        }
        List<String> list = JsonUtils.fromJson(json, STRING_LIST);
        return list == null ? Lists.newArrayList()
                : list.stream().filter(Objects::nonNull).filter(StringUtils::isNotBlank).collect(Collectors.toList());
    }
}
