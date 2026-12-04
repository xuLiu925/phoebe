package com.rebuild.phoebe.domain.service.cpt;

import com.rebuild.phoebe.common.BizException;
import com.rebuild.phoebe.common.Evidence;
import com.rebuild.phoebe.common.EvidenceLevel;
import com.rebuild.phoebe.common.TextRules;
import com.rebuild.phoebe.domain.common.utils.JsonUtils;
import com.rebuild.phoebe.domain.entity.CptOrder;
import com.rebuild.phoebe.domain.entity.CptSalesOrder;
import com.rebuild.phoebe.domain.entity.Plan;
import com.rebuild.phoebe.domain.entity.QuestionAnswer;
import com.rebuild.phoebe.domain.enums.CptOrderStatus;
import com.rebuild.phoebe.domain.enums.PlanType;
import com.rebuild.phoebe.domain.lock.DistributedLock;
import com.rebuild.phoebe.domain.lock.TransactionalLocks;
import com.rebuild.phoebe.domain.repository.CptOrderRepository;
import com.rebuild.phoebe.domain.repository.CptSalesOrderRepository;
import com.rebuild.phoebe.domain.repository.PlanRepository;
import com.rebuild.phoebe.domain.repository.QuestionAnswerRepository;
import com.rebuild.phoebe.domain.service.eventtrack.EventTrackCtx;
import com.rebuild.phoebe.domain.service.eventtrack.EventTrackService;
import com.rebuild.phoebe.domain.validate.CptCheckService;
import com.rebuild.phoebe.domain.validate.base.ErrorCode;
import com.rebuild.phoebe.domain.validate.dto.CheckResult;
import com.rebuild.phoebe.domain.validate.dto.CptBizObject;
import com.rebuild.phoebe.domain.validate.dto.CptDateRange;
import com.google.common.collect.Lists;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * CPT 计划下问题的时段锁定（对应原项目 CptIdeaDuplicateFilter + cacheIdeaRange）。
 * <ul>
 *   <li>[C] 问题应锁定的时段 = 订单投放日期 + 该问题的补量时段，去掉已经过去的日期</li>
 *   <li>[C] 所有时段都已过去时不允许再修改问题</li>
 *   <li>[C] 整段冲突拒绝；部分冲突可以忽略，只锁定可用日期</li>
 *   <li>[C] 问题数上限 = 套餐周期每份问题数 × 份数</li>
 *   <li>[C] 锁定后发送锁定时段埋点</li>
 * </ul>
 * 原项目锁定时段存 Redis（key 为清洗后的标题），重建版直接写排期表 pb_cpt_order；
 * "检查冲突 + 写排期"用按词的分布式锁串行化（{@link TransactionalLocks}，redis profile 下为 Redis 锁）。
 */
@Slf4j
@Service
@Evidence(level = EvidenceLevel.CONFIRMED, note = "锁定时段来源、过期不可改、问题数上限为原项目规则；存储方式为重建实现")
public class CptQuestionLockService {
    @Autowired
    private CptOrderRepository scheduleRepository;
    @Autowired
    private CptSalesOrderRepository salesOrderRepository;
    @Autowired
    private PlanRepository planRepository;
    @Autowired
    private QuestionAnswerRepository qaRepository;
    @Autowired
    private CptCheckService cptCheckService;
    @Autowired
    private EventTrackService eventTrackService;
    @Autowired
    private TransactionalLocks transactionalLocks;

    /** 一段待锁定的时段。 */
    @Data
    @AllArgsConstructor
    public static class LockRange {
        private LocalDate start;
        private LocalDate end;
        private boolean supplement;
    }

    /** 检查结果：可锁定的时段与被忽略的冲突。 */
    @Data
    public static class LockPlan {
        private String keyword;
        private String keywordNorm;
        private List<LockRange> ranges = Lists.newArrayList();
        private List<String> ignoredConflicts = Lists.newArrayList();
    }

    /** CPT 计划返回计划本身，否则返回 null。 */
    public Plan cptPlanOf(Long planId) {
        Plan plan = planRepository.findById(planId).orElse(null);
        return plan != null && plan.getPlanType() == PlanType.CPT ? plan : null;
    }

    public CptSalesOrder orderOf(Plan plan) {
        CptSalesOrder order = plan.getCptOrderId() == null ? null
                : salesOrderRepository.findById(plan.getCptOrderId()).orElse(null);
        if (order == null) {
            throw BizException.state("CPT 计划未绑定订单");
        }
        return order;
    }

    /** 新建问题前：订单不能已下线，问题数不能超过上限。 */
    public CptSalesOrder checkBeforeCreate(Plan plan, int adding) {
        CptSalesOrder order = orderOf(plan);
        if (order.getStatus() == CptOrderStatus.OFFLINE) {
            throw BizException.state(ErrorCode.CPT_ORDER_OFFLINE.getMsg() + "，不能新增问题");
        }
        long count = qaRepository.countByPlanId(plan.getId());
        if (count + adding > order.getIdeaLimit()) {
            throw BizException.limit(String.format("%s（%d 个 = 每份问题数 × %d 份）",
                    ErrorCode.CPT_IDEA_COUNT_EXCEED.getMsg(), order.getIdeaLimit(), order.getCopies()));
        }
        return order;
    }

    /**
     * 计算问题应锁定的时段并走 CPT 过滤链（长度、华表、包断冲突）。不落库。
     *
     * @param qaId 修改时为问题 id（排除自己已锁定的排期，并带上补量时段）；新建为 null
     */
    public LockPlan check(Plan plan, Long qaId, String question, boolean ignoreConflict) {
        return check(plan, qaId, question, ignoreConflict, null);
    }

    /**
     * @param moveFromQaId 转移问题时的来源问题：它锁定的时段不算冲突（原项目 moveFromIdeaId）
     */
    public LockPlan check(Plan plan, Long qaId, String question, boolean ignoreConflict, Long moveFromQaId) {
        CptSalesOrder order = orderOf(plan);
        if (order.getStatus() == CptOrderStatus.OFFLINE) {
            throw BizException.state(ErrorCode.CPT_ORDER_OFFLINE.getMsg() + "，不能修改问题");
        }
        // 默认用订单的投放时间
        List<LockRange> sources = Lists.newArrayList(new LockRange(order.getEffectDate(), order.getExpireDate(), false));
        if (qaId != null) {
            // 加上补量的时段
            scheduleRepository.findByQaIdAndStatus(qaId, CptOrder.ACTIVE).stream()
                    .filter(s -> Boolean.TRUE.equals(s.getSupplement()))
                    .map(s -> new LockRange(s.getStartDate(), s.getEndDate(), true))
                    .forEach(sources::add);
        }
        // 统一处理时段，除去已经过去的日期
        LocalDate today = LocalDate.now();
        sources.removeIf(r -> r.getEnd().isBefore(today));
        sources.forEach(r -> r.setStart(r.getStart().isBefore(today) ? today : r.getStart()));
        if (sources.isEmpty()) {
            // 到今天为止所有已锁定的日期都已过期，不允许再修改问题
            throw BizException.state(ErrorCode.CPT_IDEA_CANNOT_UPDATE_AFTER_COMPLETED.getMsg());
        }

        LockPlan lockPlan = new LockPlan();
        lockPlan.setKeyword(question.trim());
        lockPlan.setKeywordNorm(TextRules.normalizeKeyword(question));
        // 冲突检查 → 写排期 必须串行：按词加锁，事务提交后才释放（否则并发请求会把同一个词同一天卖给两家）
        lockKeyword(lockPlan.getKeywordNorm());
        for (LockRange source : sources) {
            CptBizObject biz = new CptBizObject();
            biz.setAccountId(plan.getAccountId());
            biz.setQaId(qaId);
            biz.setKeyword(lockPlan.getKeyword());
            biz.setKeywordNorm(lockPlan.getKeywordNorm());
            biz.setStartDate(source.getStart());
            biz.setEndDate(source.getEnd());
            biz.setIgnoreConflict(ignoreConflict);
            biz.setExcludeQaId(qaId != null ? qaId : moveFromQaId);
            CheckResult<CptBizObject> r = cptCheckService.check(biz);
            if (!r.isPassed()) {
                throw new BizException(CptCheckService.PARTIAL_CONFLICT, r.getError().getMsg());
            }
            r.getData().getAvailableRanges()
                    .forEach(a -> lockPlan.getRanges().add(new LockRange(a.getStart(), a.getEnd(), source.isSupplement())));
            lockPlan.getIgnoredConflicts().addAll(r.getData().getIgnoredConflicts());
        }
        log.info("qaId: {}, keyword: {}, lockRanges: {}", qaId, lockPlan.getKeywordNorm(), JsonUtils.toJson(lockPlan.getRanges()));
        return lockPlan;
    }

    /** CPT 词锁 key（原项目以清洗后的标题为 Redis key [C]）。 */
    public static String keywordLockKey(String keywordNorm) {
        return DistributedLock.KEY_PREFIX + "cpt-keyword:" + keywordNorm;
    }

    /** 给词加锁，持有到当前事务结束；必须在事务内调用。 */
    public void lockKeyword(String keywordNorm) {
        transactionalLocks.lockUntilTransactionEnd(keywordLockKey(keywordNorm));
    }

    /** 锁定问题的时段：先释放该问题原有排期，再按检查结果写入新排期。 */
    public List<CptOrder> lock(Plan plan, QuestionAnswer qa, LockPlan lockPlan) {
        release(qa.getId());
        CptSalesOrder order = orderOf(plan);
        List<CptOrder> created = Lists.newArrayList();
        for (LockRange r : lockPlan.getRanges()) {
            created.add(saveSchedule(order, qa, lockPlan.getKeyword(), lockPlan.getKeywordNorm(), r));
        }
        sendLockEvent(qa, created, lockPlan.getIgnoredConflicts());
        return created;
    }

    /** 追加排期（补量），不释放原有排期。 */
    public List<CptOrder> append(CptSalesOrder order, QuestionAnswer qa, String keyword, String keywordNorm,
                                 List<LockRange> ranges, List<String> ignoredConflicts) {
        List<CptOrder> created = Lists.newArrayList();
        for (LockRange r : ranges) {
            created.add(saveSchedule(order, qa, keyword, keywordNorm, r));
        }
        sendLockEvent(qa, created, ignoredConflicts);
        return created;
    }

    /** 释放问题的全部有效排期（删除问题、修改标题时）。 */
    public void release(Long qaId) {
        List<CptOrder> active = scheduleRepository.findByQaIdAndStatus(qaId, CptOrder.ACTIVE);
        active.forEach(this::cancelSchedule);
        scheduleRepository.saveAll(active);
    }

    /** 释放订单下的全部有效排期（订单下线时）。 */
    public void releaseOrder(Long salesOrderId) {
        List<CptOrder> active = scheduleRepository.findBySalesOrderIdAndStatus(salesOrderId, CptOrder.ACTIVE);
        active.forEach(this::cancelSchedule);
        scheduleRepository.saveAll(active);
    }

    private void cancelSchedule(CptOrder s) {
        s.setStatus(CptOrder.CANCELED);
        s.setCanceledAt(LocalDateTime.now());
    }

    private CptOrder saveSchedule(CptSalesOrder order, QuestionAnswer qa, String keyword, String keywordNorm, LockRange r) {
        CptOrder s = new CptOrder();
        s.setAccountId(qa.getAccountId());
        s.setPlanId(qa.getPlanId());
        s.setUnitId(qa.getUnitId());
        s.setQaId(qa.getId());
        s.setKeyword(keyword);
        s.setKeywordNorm(keywordNorm);
        s.setStartDate(r.getStart());
        s.setEndDate(r.getEnd());
        // 费用在订单上结算，排期本身不计价
        s.setDailyPrice(BigDecimal.ZERO);
        s.setTotalPrice(BigDecimal.ZERO);
        s.setRefundAmount(BigDecimal.ZERO);
        s.setStatus(CptOrder.ACTIVE);
        s.setSalesOrderId(order.getId());
        s.setSupplement(r.isSupplement());
        return scheduleRepository.save(s);
    }

    private void sendLockEvent(QuestionAnswer qa, List<CptOrder> created, List<String> ignoredConflicts) {
        if (created.isEmpty()) {
            return;
        }
        eventTrackService.sendEventTrackCtx(EventTrackCtx.builder()
                .eventType(EventTrackCtx.TYPE_CPT)
                .eventStage(EventTrackCtx.STAGE_LOCK_DATE_RANGES)
                .aderId(qa.getAccountId())
                .bizId(qa.getId())
                .detail(Map.of("qaId", qa.getId(), "keyword", created.get(0).getKeyword(),
                        "ranges", CptDateRange.join(created.stream()
                                .map(s -> new CptDateRange(s.getStartDate(), s.getEndDate())).toList()),
                        "supplement", created.stream().anyMatch(s -> Boolean.TRUE.equals(s.getSupplement())),
                        "ignoredConflicts", ignoredConflicts))
                .build());
    }
}
