package com.rebuild.phoebe.domain.service.frontchain;

import com.rebuild.phoebe.domain.entity.Plan;
import com.rebuild.phoebe.domain.repository.PlanRepository;
import com.rebuild.phoebe.domain.service.EligibilityService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 计划前链信息刷新（对应原项目计划前链刷新处理器）。
 * <p>
 * “前链”指计划的物料链路是否完整、能否送到前台展现：账户、计划开关、启用且审核通过的中间页、
 * 至少一条可投放的问答。余额、预算、投放时段这类运行时条件不算在前链里（投放诊断里实时计算）。
 * 结果写回计划的 front_status / front_reasons / front_refresh_time。
 */
@Slf4j
@Service
public class PlanFrontChainRefreshProcessor {
    public static final String VALID = "VALID";
    public static final String INVALID = "INVALID";

    @Autowired
    private PlanRepository planRepository;
    @Autowired
    private EligibilityService eligibilityService;

    @Transactional
    public String process(Long planId, Long userId) {
        Plan plan = planRepository.findById(planId).orElse(null);
        if (plan == null || !plan.getAccountId().equals(userId)) {
            log.info("plan {} of user {} not found, skip refreshing front chain", planId, userId);
            return null;
        }
        List<String> reasons = eligibilityService.frontChainBlockers(plan);
        String status = reasons.isEmpty() ? VALID : INVALID;
        String reasonText = String.join("；", reasons);
        if (reasonText.length() > 500) {
            reasonText = reasonText.substring(0, 500);
        }
        planRepository.updateFrontChain(planId, status, reasonText.isEmpty() ? null : reasonText, LocalDateTime.now());
        log.info("plan {} front chain refreshed: {} {}", planId, status, reasonText);
        return status;
    }
}
