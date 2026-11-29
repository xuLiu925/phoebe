package com.rebuild.phoebe.domain.service;

import com.rebuild.phoebe.common.BizException;
import com.rebuild.phoebe.common.Evidence;
import com.rebuild.phoebe.common.EvidenceLevel;
import com.rebuild.phoebe.common.UserContext;
import com.rebuild.phoebe.domain.config.PhoebeRules;
import com.rebuild.phoebe.domain.dto.PlanRequest;
import com.rebuild.phoebe.domain.dto.PlanView;
import com.rebuild.phoebe.domain.entity.Account;
import com.rebuild.phoebe.domain.entity.MiddlePage;
import com.rebuild.phoebe.domain.entity.Plan;
import com.rebuild.phoebe.domain.enums.RunStatus;
import com.rebuild.phoebe.domain.repository.AccountRepository;
import com.rebuild.phoebe.domain.repository.CreativeRepository;
import com.rebuild.phoebe.domain.repository.MiddlePageRepository;
import com.rebuild.phoebe.domain.repository.PlanRepository;
import com.rebuild.phoebe.domain.repository.QuestionAnswerRepository;
import com.rebuild.phoebe.domain.repository.UnitRepository;
import com.rebuild.phoebe.domain.service.frontchain.PlanFrontChainPublisher;
import com.rebuild.phoebe.domain.enums.PlanType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/** 推广计划：创建、编辑、删除、启停、列表统计 [P:A]。 */
@Service
@RequiredArgsConstructor
public class PlanService {
    private final PlanRepository planRepository;
    private final UnitRepository unitRepository;
    private final QuestionAnswerRepository qaRepository;
    private final CreativeRepository creativeRepository;
    private final MiddlePageRepository middlePageRepository;
    private final AccountRepository accountRepository;
    private final PhoebeRules rules;
    private final Guard guard;
    private final EligibilityService eligibility;
    private final StatService statService;
    private final OpLogService opLog;
    private final PlanFrontChainPublisher planFrontChainPublisher;
    private final com.rebuild.phoebe.domain.service.cpt.CptSalesService cptSalesService;
    private final com.rebuild.phoebe.domain.service.whitelist.WhiteListService whiteListService;
    private final com.rebuild.phoebe.domain.validate.PlanCheckService planCheckService;

    public List<PlanView> list(Long accountId) {
        Account account = accountRepository.findById(accountId).orElse(null);
        return planRepository.findByAccountIdOrderByIdDesc(accountId)
                .stream().map(p -> view(p, account)).collect(Collectors.toList());
    }

    public PlanView detail(Long id) {
        Plan p = guard.plan(id);
        return view(p, accountRepository.findById(p.getAccountId()).orElse(null));
    }

    private PlanView view(Plan p, Account account) {
        PlanView v = new PlanView();
        v.setPlan(p);
        v.setUnitCount(unitRepository.countByPlanId(p.getId()));
        v.setQaCount(qaRepository.countByPlanId(p.getId()));
        v.setMiddlePageCount(middlePageRepository.countByPlanId(p.getId()));
        MiddlePage enabled = eligibility.enabledValidPage(p.getId());
        v.setEnabledMiddlePageName(enabled == null ? null : enabled.getName());
        v.setTodayCost(statService.planCost(p.getId(), LocalDate.now()));
        v.setBlockers(eligibility.planBlockers(p, account));
        return v;
    }

    @Transactional
    @Evidence(level = EvidenceLevel.CONFIRMED, source = "B", note = "一个账户下最多有100个计划；原项目按计划类型分别计数，内部账户不限")
    public Plan create(PlanRequest req) {
        Long accountId = UserContext.requireAccountId();
        com.rebuild.phoebe.domain.validate.dto.PlanBizObject biz = new com.rebuild.phoebe.domain.validate.dto.PlanBizObject();
        biz.setAccountId(accountId);
        biz.setPlanType(req.getPlanType() == null ? PlanType.CPC : req.getPlanType());
        biz.setName(req.getName());
        planCheckService.checkOrThrow(biz);
        Plan p = new Plan();
        p.setAccountId(accountId);
        apply(p, req);
        p.setStatus(RunStatus.ACTIVE);
        p = planRepository.save(p);
        opLog.log(accountId, "PLAN", p.getId(), "CREATE", req);
        planFrontChainPublisher.publish(accountId, p.getId());
        return p;
    }

    @Transactional
    public Plan update(Long id, PlanRequest req) {
        Plan p = guard.plan(id);
        apply(p, req);
        p = planRepository.save(p);
        opLog.log(p.getAccountId(), "PLAN", id, "UPDATE", req);
        planFrontChainPublisher.publish(p.getAccountId(), id);
        return p;
    }

    private void apply(Plan p, PlanRequest req) {
        if (p.getId() == null) {
            p.setPlanType(req.getPlanType() == null ? PlanType.CPC : req.getPlanType());
            if (p.getPlanType() == PlanType.CPM
                    && !whiteListService.isInWhiteList(p.getAccountId(), com.rebuild.phoebe.domain.enums.WhiteListType.CPM_WHITE_ACCOUNT)) {
                // 新增 CPM 计划要检查白名单
                throw BizException.state("当前账户未开通CPM投放权限");
            }
            if (p.getPlanType() == PlanType.CPT) {
                // 手动创建 CPT 计划：填充订单 id 和上下线日期
                cptSalesService.bindPlan(p, req.getAskOrderId());
            }
        } else if (req.getPlanType() != null && req.getPlanType() != p.getPlanType()) {
            throw BizException.badRequest("计划类型创建后不能修改");
        }
        String name = req.getName().trim();
        long dup = p.getId() == null
                ? planRepository.countByAccountIdAndName(p.getAccountId(), name)
                : planRepository.countByAccountIdAndNameAndIdNot(p.getAccountId(), name, p.getId());
        if (dup > 0) {
            throw BizException.badRequest("计划名称已存在");
        }
        if (req.getBudget() != null && req.getBudget().compareTo(rules.getBudgetMin()) < 0) {
            throw BizException.badRequest("计划日预算不能低于 " + rules.getBudgetMin() + " 元（或选择不限预算）");
        }
        boolean cpm = p.getPlanType() == PlanType.CPM;
        if (!cpm && (req.getMobileBidRatio().compareTo(rules.getMobileRatioMin()) < 0
                || req.getMobileBidRatio().compareTo(rules.getMobileRatioMax()) > 0)) {
            throw BizException.badRequest("移动出价比例需在 " + rules.getMobileRatioMin() + "~" + rules.getMobileRatioMax() + " 之间");
        }
        p.setName(name);
        p.setBudget(req.getBudget());
        // CPM 计划移动出价比例固定，不校验比例
        p.setMobileBidRatio(cpm ? rules.getCpmFixedWiseRatio() : req.getMobileBidRatio());
        p.setRegions(req.getRegions() == null || req.getRegions().isEmpty() ? null
                : req.getRegions().stream().map(String::trim).filter(s -> !s.isEmpty()).distinct().collect(Collectors.joining(",")));
        p.setMobilePhone(req.getMobilePhone() == null || req.getMobilePhone().isBlank() ? null : req.getMobilePhone().trim());
        p.setSchedule(TargetingRules.normalizeSchedule(req.getSchedule()));
        p.setExcludedIps(TargetingRules.normalizeIps(req.getExcludedIps(), rules.getMaxExcludedIpsPerPlan()));
    }

    @Transactional
    public Plan setStatus(Long id, RunStatus status) {
        Plan p = guard.plan(id);
        if (!Objects.equals(p.getStatus(), status)) {
            p.setStatus(status);
            p = planRepository.save(p);
            opLog.log(p.getAccountId(), "PLAN", id, status == RunStatus.ACTIVE ? "ENABLE" : "PAUSE", null);
            planFrontChainPublisher.publish(p.getAccountId(), id);
        }
        return p;
    }

    /** 逻辑删除计划及其下单元、问答、创意、中间页 [I]。 */
    @Transactional
    public void delete(Long id) {
        Plan p = guard.plan(id);
        // 逐条 remove：@SQLDelete 改写为 UPDATE deleted = 1，并同步移出持久化上下文
        qaRepository.deleteAll(qaRepository.findByPlanId(id));
        creativeRepository.deleteAll(creativeRepository.findByPlanId(id));
        unitRepository.deleteAll(unitRepository.findByPlanId(id));
        middlePageRepository.deleteAll(middlePageRepository.findByPlanId(id));
        planRepository.delete(p);
        opLog.log(p.getAccountId(), "PLAN", id, "DELETE", p.getName());
    }
}
