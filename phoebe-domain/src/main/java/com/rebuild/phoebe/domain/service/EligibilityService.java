package com.rebuild.phoebe.domain.service;

import com.rebuild.phoebe.common.Evidence;
import com.rebuild.phoebe.common.EvidenceLevel;
import com.rebuild.phoebe.domain.entity.Account;
import com.rebuild.phoebe.domain.entity.MiddlePage;
import com.rebuild.phoebe.domain.entity.Plan;
import com.rebuild.phoebe.domain.entity.QuestionAnswer;
import com.rebuild.phoebe.domain.entity.Unit;
import com.rebuild.phoebe.domain.enums.AccountStatus;
import com.rebuild.phoebe.domain.enums.AuditStatus;
import com.rebuild.phoebe.domain.enums.RunStatus;
import com.rebuild.phoebe.domain.repository.AccountRepository;
import com.rebuild.phoebe.domain.repository.MiddlePageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * 投放资格判定。
 * <p>
 * [P:B] 前台展现必须有一条审核通过的问答和一套审核通过的中间页；
 * [P:A] 余额不足或预算过早消耗会导致竞价展现失败；
 * 其余（暂停开关、地域）[I]。
 */
@Service
@RequiredArgsConstructor
public class EligibilityService {
    private final AccountRepository accountRepository;
    private final MiddlePageRepository middlePageRepository;
    private final StatService statService;
    private final com.rebuild.phoebe.domain.repository.UnitRepository unitRepository;
    private final com.rebuild.phoebe.domain.repository.QuestionAnswerRepository qaRepository;
    private final com.rebuild.phoebe.domain.repository.CptSalesOrderRepository cptSalesOrderRepository;

    /** 计划层面的不可投放原因；空列表 = 计划可投放。 */
    @Evidence(level = EvidenceLevel.PUBLIC, source = "A,B")
    public List<String> planBlockers(Plan plan, Account account) {
        return planBlockers(plan, account, java.time.LocalDateTime.now());
    }

    /** @param time 判断投放时段用的时刻（模拟器可指定模拟时间） */
    public List<String> planBlockers(Plan plan, Account account, java.time.LocalDateTime time) {
        List<String> reasons = new ArrayList<>();
        if (account == null) {
            account = accountRepository.findById(plan.getAccountId()).orElse(null);
        }
        if (account.getStatus() != AccountStatus.ACTIVE) {
            reasons.add("账户已停用");
        }
        if (account.getBalance() == null || account.getBalance().compareTo(BigDecimal.ZERO) <= 0) {
            reasons.add("账户余额不足");
        }
        if (plan.getStatus() != RunStatus.ACTIVE) {
            reasons.add("计划已暂停");
        }
        if (plan.getBudget() != null && statService.planCost(plan.getId(), LocalDate.now()).compareTo(plan.getBudget()) >= 0) {
            reasons.add("今日预算已用完");
        }
        if (!TargetingRules.inSchedule(plan, time)) {
            reasons.add("不在投放时段");
        }
        if (enabledValidPage(plan.getId()) == null) {
            reasons.add("无启用且审核通过的中间页");
        }
        return reasons;
    }

    /**
     * 前链（物料链路）不可投放原因：账户停用、计划暂停、没有启用且有效的中间页、没有可投放的问答。
     * 不含余额、预算、投放时段这类运行时条件。CPT 计划的问答只通过 CPT 订单展现，同样要求物料完整。
     */
    public List<String> frontChainBlockers(Plan plan) {
        List<String> reasons = new ArrayList<>();
        Account account = accountRepository.findById(plan.getAccountId()).orElse(null);
        if (account == null || account.getStatus() != AccountStatus.ACTIVE) {
            reasons.add("账户已停用");
        }
        if (plan.getStatus() != RunStatus.ACTIVE) {
            reasons.add("计划已暂停");
        }
        if (enabledValidPage(plan.getId()) == null) {
            reasons.add("无启用且审核通过的中间页");
        }
        if (plan.getPlanType() == com.rebuild.phoebe.domain.enums.PlanType.CPT) {
            com.rebuild.phoebe.domain.entity.CptSalesOrder order = plan.getCptOrderId() == null ? null
                    : cptSalesOrderRepository.findById(plan.getCptOrderId()).orElse(null);
            if (order == null || order.getStatus() == com.rebuild.phoebe.domain.enums.CptOrderStatus.OFFLINE) {
                reasons.add("CPT 订单已下线");
            }
        }
        java.util.Map<Long, Unit> units = unitRepository.findByPlanId(plan.getId()).stream()
                .collect(java.util.stream.Collectors.toMap(Unit::getId, u -> u));
        boolean hasServableQa = qaRepository.findByPlanId(plan.getId()).stream()
                .anyMatch(qa -> qaBlockers(qa, units.get(qa.getUnitId())).isEmpty());
        if (!hasServableQa) {
            reasons.add("没有审核通过且启用的问答");
        }
        return reasons;
    }

    public MiddlePage enabledValidPage(Long planId) {
        return middlePageRepository.findFirstByPlanIdAndEnabledAndOnlineVersionIdIsNotNull(planId, true).orElse(null);
    }

    /** 问答自身及所属单元的不可投放原因（不含计划层）。 */
    public List<String> qaBlockers(QuestionAnswer qa, Unit unit) {
        List<String> reasons = new ArrayList<>();
        if (qa.getAuditStatus() != AuditStatus.APPROVED) {
            reasons.add(qa.getAuditStatus() == AuditStatus.REJECTED ? "问答审核未通过" : "问答待审核");
        }
        if (qa.getStatus() != RunStatus.ACTIVE) {
            reasons.add("问答已暂停");
        }
        if (unit == null) {
            reasons.add("单元不存在");
        } else if (unit.getStatus() != RunStatus.ACTIVE) {
            reasons.add("单元已暂停");
        }
        return reasons;
    }

    public static boolean regionMatches(Plan plan, String region) {
        if (plan.getRegions() == null || plan.getRegions().isBlank() || region == null || region.isBlank()) {
            return true;
        }
        for (String r : plan.getRegions().split(",")) {
            if (r.trim().equals(region.trim())) {
                return true;
            }
        }
        return false;
    }
}
