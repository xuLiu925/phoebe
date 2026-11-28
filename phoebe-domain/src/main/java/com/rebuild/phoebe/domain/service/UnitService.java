package com.rebuild.phoebe.domain.service;

import com.rebuild.phoebe.common.BizException;
import com.rebuild.phoebe.common.Evidence;
import com.rebuild.phoebe.common.EvidenceLevel;
import com.rebuild.phoebe.domain.config.PhoebeRules;
import com.rebuild.phoebe.domain.dto.UnitRequest;
import com.rebuild.phoebe.domain.dto.UnitView;
import com.rebuild.phoebe.domain.entity.Plan;
import com.rebuild.phoebe.domain.entity.SubscribeWord;
import com.rebuild.phoebe.domain.entity.Unit;
import com.rebuild.phoebe.domain.enums.AuditStatus;
import com.rebuild.phoebe.domain.enums.RunStatus;
import com.rebuild.phoebe.domain.repository.CreativeRepository;
import com.rebuild.phoebe.domain.repository.PlanRepository;
import com.rebuild.phoebe.domain.repository.QuestionAnswerRepository;
import com.rebuild.phoebe.domain.repository.SubscribeWordRepository;
import com.rebuild.phoebe.domain.repository.UnitRepository;
import com.rebuild.phoebe.domain.service.frontchain.PlanFrontChainPublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** 推广单元：名称、出价、订阅词 [P:A]。 */
@Service
@RequiredArgsConstructor
public class UnitService {
    private final UnitRepository unitRepository;
    private final PlanRepository planRepository;
    private final QuestionAnswerRepository qaRepository;
    private final CreativeRepository creativeRepository;
    private final SubscribeWordRepository wordRepository;
    private final PhoebeRules rules;
    private final Guard guard;
    private final OpLogService opLog;
    private final PlanFrontChainPublisher planFrontChainPublisher;

    public List<UnitView> listByPlan(Long planId) {
        guard.plan(planId);
        return views(unitRepository.findByPlanIdOrderByIdDesc(planId));
    }

    public List<UnitView> listByAccount(Long accountId) {
        return views(unitRepository.findByAccountIdOrderByIdDesc(accountId));
    }

    public UnitView detail(Long id) {
        return views(List.of(guard.unit(id))).get(0);
    }

    private List<UnitView> views(List<Unit> units) {
        if (units.isEmpty()) {
            return List.of();
        }
        Set<Long> planIds = units.stream().map(Unit::getPlanId).collect(Collectors.toSet());
        Map<Long, String> planNames = planRepository.findAllById(planIds).stream().collect(Collectors.toMap(Plan::getId, Plan::getName));
        return units.stream().map(u -> {
            UnitView v = new UnitView();
            v.setUnit(u);
            v.setPlanName(planNames.get(u.getPlanId()));
            v.setQaCount(qaRepository.countByUnitId(u.getId()));
            v.setApprovedQaCount(qaRepository.countByUnitIdAndAuditStatus(u.getId(), AuditStatus.APPROVED));
            v.setCreativeCount(creativeRepository.countByUnitId(u.getId()));
            v.setSubscribeWords(subscribeWords(u.getId()));
            return v;
        }).collect(Collectors.toList());
    }

    public List<String> subscribeWords(Long unitId) {
        return wordRepository.findByUnitIdOrderByIdAsc(unitId)
                .stream().map(SubscribeWord::getWord).collect(Collectors.toList());
    }

    public Map<Long, List<String>> subscribeWordsByUnits(Collection<Long> unitIds) {
        if (unitIds.isEmpty()) {
            return Map.of();
        }
        return wordRepository.findByUnitIdIn(unitIds)
                .stream().collect(Collectors.groupingBy(SubscribeWord::getUnitId,
                        Collectors.mapping(SubscribeWord::getWord, Collectors.toList())));
    }

    @Transactional
    @Evidence(level = EvidenceLevel.PUBLIC, source = "B", note = "一个计划下最多有100个单元")
    public Unit create(Long planId, UnitRequest req) {
        Plan plan = guard.plan(planId);
        long count = unitRepository.countByPlanId(planId);
        if (count >= rules.getMaxUnitsPerPlan()) {
            throw BizException.limit("每个计划最多 " + rules.getMaxUnitsPerPlan() + " 个单元");
        }
        Unit u = new Unit();
        u.setAccountId(plan.getAccountId());
        u.setPlanId(planId);
        apply(u, req);
        u.setStatus(RunStatus.ACTIVE);
        u = unitRepository.save(u);
        if (req.getSubscribeWords() != null) {
            replaceWords(u, req.getSubscribeWords());
        }
        opLog.log(u.getAccountId(), "UNIT", u.getId(), "CREATE", req);
        planFrontChainPublisher.publish(u.getAccountId(), u.getPlanId());
        return u;
    }

    @Transactional
    public Unit update(Long id, UnitRequest req) {
        Unit u = guard.unit(id);
        apply(u, req);
        u = unitRepository.save(u);
        if (req.getSubscribeWords() != null) {
            replaceWords(u, req.getSubscribeWords());
        }
        opLog.log(u.getAccountId(), "UNIT", id, "UPDATE", req);
        return u;
    }

    private void apply(Unit u, UnitRequest req) {
        String name = req.getName().trim();
        long dup = u.getId() == null
                ? unitRepository.countByPlanIdAndName(u.getPlanId(), name)
                : unitRepository.countByPlanIdAndNameAndIdNot(u.getPlanId(), name, u.getId());
        if (dup > 0) {
            throw BizException.badRequest("同一计划下单元名称已存在");
        }
        Plan plan = planRepository.findById(u.getPlanId()).orElse(null);
        checkBid(req.getBid(), rules, plan == null ? null : plan.getPlanType());
        u.setName(name);
        u.setBid(req.getBid());
    }

    static void checkBid(BigDecimal bid, PhoebeRules rules, com.rebuild.phoebe.domain.enums.PlanType planType) {
        if (bid == null) {
            return;
        }
        BigDecimal min = rules.bidMinOf(planType);
        if (bid.compareTo(min) < 0 || bid.compareTo(rules.getBidMax()) > 0) {
            throw BizException.badRequest("出价需在 " + min + "~" + rules.getBidMax() + " 元之间"
                    + (planType == com.rebuild.phoebe.domain.enums.PlanType.CPM ? "（CPM 为千次展现价）" : ""));
        }
    }

    @Transactional
    public List<String> setSubscribeWords(Long id, List<String> words) {
        Unit u = guard.unit(id);
        replaceWords(u, words);
        opLog.log(u.getAccountId(), "UNIT", id, "SUBSCRIBE_WORDS", words);
        return subscribeWords(id);
    }

    private void replaceWords(Unit u, List<String> words) {
        Set<String> clean = new LinkedHashSet<>();
        for (String w : words) {
            if (w != null && !w.isBlank()) {
                clean.add(w.trim());
            }
        }
        if (clean.size() > rules.getMaxSubscribeWordsPerUnit()) {
            throw BizException.limit("每个单元最多 " + rules.getMaxSubscribeWordsPerUnit() + " 个订阅词");
        }
        wordRepository.deleteByUnitId(u.getId());
        for (String w : clean) {
            SubscribeWord sw = new SubscribeWord();
            sw.setAccountId(u.getAccountId());
            sw.setUnitId(u.getId());
            sw.setWord(w);
            wordRepository.save(sw);
        }
    }

    @Transactional
    public Unit setStatus(Long id, RunStatus status) {
        Unit u = guard.unit(id);
        u.setStatus(status);
        u = unitRepository.save(u);
        opLog.log(u.getAccountId(), "UNIT", id, status == RunStatus.ACTIVE ? "ENABLE" : "PAUSE", null);
        planFrontChainPublisher.publish(u.getAccountId(), u.getPlanId());
        return u;
    }

    @Transactional
    public void delete(Long id) {
        Unit u = guard.unit(id);
        qaRepository.deleteAll(qaRepository.findByUnitId(id));
        creativeRepository.deleteAll(creativeRepository.findByUnitId(id));
        wordRepository.deleteByUnitId(id);
        unitRepository.delete(u);
        opLog.log(u.getAccountId(), "UNIT", id, "DELETE", u.getName());
        planFrontChainPublisher.publish(u.getAccountId(), u.getPlanId());
    }
}
