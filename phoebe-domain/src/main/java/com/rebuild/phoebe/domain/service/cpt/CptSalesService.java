package com.rebuild.phoebe.domain.service.cpt;

import com.rebuild.phoebe.common.BizException;
import com.rebuild.phoebe.common.Evidence;
import com.rebuild.phoebe.common.EvidenceLevel;
import com.rebuild.phoebe.common.TextRules;
import com.rebuild.phoebe.common.UserContext;
import com.rebuild.phoebe.domain.config.CptSalesProperties;
import com.rebuild.phoebe.domain.entity.CptAskOrder;
import com.rebuild.phoebe.domain.entity.CptOrder;
import com.rebuild.phoebe.domain.entity.CptSalesOrder;
import com.rebuild.phoebe.domain.entity.Plan;
import com.rebuild.phoebe.domain.entity.QuestionAnswer;
import com.rebuild.phoebe.domain.enums.CptAskOrderStatus;
import com.rebuild.phoebe.domain.enums.CptOrderStatus;
import com.rebuild.phoebe.domain.event.CptOrderRefundEvent;
import com.rebuild.phoebe.domain.repository.AccountRepository;
import com.rebuild.phoebe.domain.repository.CptAskOrderRepository;
import com.rebuild.phoebe.domain.repository.CptOrderRepository;
import com.rebuild.phoebe.domain.repository.CptSalesOrderRepository;
import com.rebuild.phoebe.domain.repository.PlanRepository;
import com.rebuild.phoebe.domain.repository.QuestionAnswerRepository;
import com.rebuild.phoebe.domain.service.AccountService;
import com.rebuild.phoebe.domain.service.Guard;
import com.rebuild.phoebe.domain.service.OpLogService;
import com.rebuild.phoebe.domain.validate.CptCheckService;
import com.rebuild.phoebe.domain.validate.base.ErrorCode;
import com.rebuild.phoebe.domain.validate.dto.CheckResult;
import com.rebuild.phoebe.domain.validate.dto.CptBizObject;
import com.rebuild.phoebe.domain.validate.dto.CptDateRange;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * CPT 售卖流程：询价单 → 订单 → CPT 计划/单元/问题 → 补量 → 下线退款。
 * <ul>
 *   <li>[C] 手动创建 CPT 计划时按询价单找最新的“等待上线/已上线”订单，计划上下线日期取订单投放日期</li>
 *   <li>[C] 订单状态 WAIT_ONLINE → ONLINE → OFFLINE；等待上线和已上线的订单下线都要退款</li>
 *   <li>[C] 下线加锁，防止重复退款（“订单退款中，请勿重复操作”）</li>
 *   <li>[C] 询价单下的订单全部下线后，询价单标记为退款</li>
 *   <li>[C] 下线后发布 CptOrderRefundEvent</li>
 *   <li>[C] 补量：为问题追加投放时段，锁定方式与订单时段相同</li>
 *   <li>[I] 原项目付款与退款走合同系统；重建版从账户余额扣款、按未投放天数比例退回余额</li>
 * </ul>
 */
@Slf4j
@Service
@Evidence(level = EvidenceLevel.CONFIRMED, note = "流程与状态取自原项目代码；付款方式与退款金额计算为推测")
public class CptSalesService {
    private static final Set<CptOrderStatus> LIVE = EnumSet.of(CptOrderStatus.WAIT_ONLINE, CptOrderStatus.ONLINE);
    /** 正在下线的订单（原项目用分布式锁，重建版单进程用内存锁）。 */
    private final Set<Long> offliningOrders = ConcurrentHashMap.newKeySet();

    @Autowired
    private CptAskOrderRepository askOrderRepository;
    @Autowired
    private CptSalesOrderRepository orderRepository;
    @Autowired
    private CptOrderRepository scheduleRepository;
    @Autowired
    private PlanRepository planRepository;
    @Autowired
    private QuestionAnswerRepository qaRepository;
    @Autowired
    private AccountRepository accountRepository;
    @Autowired
    private AccountService accountService;
    @Autowired
    private CptSalesProperties props;
    @Autowired
    private CptCheckService cptCheckService;
    @Autowired
    private CptQuestionLockService lockService;
    @Autowired
    private CptPromotionService promotionService;
    @Autowired
    private Guard guard;
    @Autowired
    private OpLogService opLog;
    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Data
    public static class AskOrderRequest {
        private Long accountId;
        private String packageCode;
        private Integer periodDays;
        private Integer copies;
        private LocalDate effectDate;
        private String salesEmail;
        private String remark;
        /** 限时优惠 id；为空时自动使用该套餐优先级最高的未隐藏有效优惠。 */
        private Long promotionId;
    }

    @Data
    public static class SupplementRequest {
        private Long qaId;
        private LocalDate startDate;
        private LocalDate endDate;
        private Boolean ignoreConflict;
    }

    public List<CptSalesProperties.Package> packages() {
        return props.getPackages();
    }

    // ------------------------------------------------------------------ 询价单

    /** 销售录入询价单（管理员）。 */
    @Transactional
    public CptAskOrder createAskOrder(AskOrderRequest req) {
        requireAdmin();
        if (req.getAccountId() == null || accountRepository.findById(req.getAccountId()).isEmpty()) {
            throw BizException.notFound("广告账户");
        }
        CptSalesProperties.Package pkg = props.getPackages().stream()
                .filter(p -> Objects.equals(p.getCode(), req.getPackageCode())).findFirst()
                .orElseThrow(() -> BizException.badRequest("套餐不存在"));
        CptSalesProperties.Period period = pkg.getPeriods().stream()
                .filter(p -> Objects.equals(p.getDays(), req.getPeriodDays())).findFirst()
                .orElseThrow(() -> BizException.badRequest("套餐没有 " + req.getPeriodDays() + " 天的周期"));
        int copies = req.getCopies() == null ? 1 : req.getCopies();
        if (copies < 1 || copies > 100) {
            throw BizException.badRequest("份数需在 1~100 之间");
        }
        if (req.getEffectDate() == null || req.getEffectDate().isBefore(LocalDate.now())) {
            throw BizException.badRequest("投放开始日期不能早于今天");
        }
        CptAskOrder a = new CptAskOrder();
        a.setAccountId(req.getAccountId());
        a.setPackageCode(pkg.getCode());
        a.setPackageName(pkg.getName());
        a.setPeriodDays(period.getDays());
        a.setCopies(copies);
        a.setIdeaLimitSize(period.getIdeaLimitSize());
        a.setEffectDate(req.getEffectDate());
        a.setExpireDate(req.getEffectDate().plusDays(period.getDays() - 1L));
        // 限时优惠：按优惠配置计算每份价格
        com.rebuild.phoebe.domain.entity.CptPromotion promotion = promotionService.resolve(pkg.getCode(), req.getPromotionId()).orElse(null);
        BigDecimal unitPrice = CptPromotionService.apply(period.getPrice(), promotion);
        a.setOriginalUnitPrice(period.getPrice());
        a.setUnitPrice(unitPrice);
        a.setPromotionId(promotion == null ? null : promotion.getId());
        a.setPromotionTitle(promotion == null ? null : promotion.getTitle());
        a.setTotalPrice(unitPrice.multiply(BigDecimal.valueOf(copies)));
        a.setSalesEmail(req.getSalesEmail() == null || req.getSalesEmail().isBlank() ? null : req.getSalesEmail().trim());
        a.setRemark(req.getRemark());
        a.setStatus(CptAskOrderStatus.ASKING);
        a = askOrderRepository.save(a);
        opLog.log(a.getAccountId(), "CPT_ASK_ORDER", a.getId(), "CREATE",
                a.getPackageName() + " " + a.getPeriodDays() + " 天 × " + copies + " 份，" + a.getTotalPrice() + " 元");
        return a;
    }

    /** 作废询价单（确认前）。 */
    @Transactional
    public CptAskOrder cancelAskOrder(Long id) {
        requireAdmin();
        CptAskOrder a = askOrder(id);
        if (a.getStatus() != CptAskOrderStatus.ASKING) {
            throw BizException.state("只有待确认的询价单可以作废");
        }
        a.setStatus(CptAskOrderStatus.CANCELED);
        a = askOrderRepository.save(a);
        opLog.log(a.getAccountId(), "CPT_ASK_ORDER", id, "CANCEL", null);
        return a;
    }

    /** 广告主确认询价单：从余额扣款并生成订单。 */
    @Transactional
    public CptSalesOrder confirmAskOrder(Long id) {
        CptAskOrder a = askOrder(id);
        guard.check(a.getAccountId());
        if (a.getStatus() != CptAskOrderStatus.ASKING) {
            throw BizException.state("询价单不是待确认状态");
        }
        if (a.getEffectDate().isBefore(LocalDate.now())) {
            throw BizException.state("投放开始日期已过，请联系销售重新询价");
        }
        accountService.charge(a.getAccountId(), a.getTotalPrice(), "CPT 订单（询价单#" + id + " " + a.getPackageName()
                + " " + a.getPeriodDays() + " 天 × " + a.getCopies() + " 份）");
        CptSalesOrder o = new CptSalesOrder();
        o.setAccountId(a.getAccountId());
        o.setAskOrderId(id);
        o.setEffectDate(a.getEffectDate());
        o.setExpireDate(a.getExpireDate());
        o.setCopies(a.getCopies());
        o.setIdeaLimit(a.getIdeaLimitSize() * a.getCopies());
        o.setAmount(a.getTotalPrice());
        o.setRefundAmount(BigDecimal.ZERO);
        o.setStatus(a.getEffectDate().isAfter(LocalDate.now()) ? CptOrderStatus.WAIT_ONLINE : CptOrderStatus.ONLINE);
        o = orderRepository.save(o);
        a.setStatus(CptAskOrderStatus.ORDERED);
        askOrderRepository.save(a);
        opLog.log(a.getAccountId(), "CPT_ORDER", o.getId(), "CREATE",
                "询价单#" + id + "，" + o.getEffectDate() + "~" + o.getExpireDate() + "，扣款 " + o.getAmount());
        return decorate(List.of(o)).get(0);
    }

    public List<CptAskOrder> listAskOrders(Long accountId) {
        return accountId == null ? askOrderRepository.findAllByOrderByIdDesc()
                : askOrderRepository.findByAccountIdOrderByIdDesc(accountId);
    }

    // ------------------------------------------------------------------ 订单

    @Transactional
    public List<CptSalesOrder> listOrders(Long accountId) {
        refreshStatus();
        return decorate(accountId == null ? orderRepository.findAllByOrderByIdDesc()
                : orderRepository.findByAccountIdOrderByIdDesc(accountId));
    }

    public CptSalesOrder getOrder(Long id) {
        CptSalesOrder o = orderRepository.findById(id).orElseThrow(() -> BizException.notFound("订单"));
        guard.check(o.getAccountId());
        return decorate(List.of(o)).get(0);
    }

    /**
     * 刷新订单状态：到达投放日期的等待上线订单改为已上线，过了结束日期的订单改为已下线（自然结束，不退款）。
     *
     * @return 状态有变化的订单数
     */
    @Transactional
    public int refreshStatus() {
        LocalDate today = LocalDate.now();
        int changed = 0;
        for (CptSalesOrder o : orderRepository.findByStatusIn(LIVE)) {
            CptOrderStatus to = o.getStatus();
            if (o.getExpireDate().isBefore(today)) {
                to = CptOrderStatus.OFFLINE;
            } else if (!o.getEffectDate().isAfter(today)) {
                to = CptOrderStatus.ONLINE;
            }
            if (to != o.getStatus()) {
                log.info("cpt order {} status {} -> {}", o.getId(), o.getStatus(), to);
                o.setStatus(to);
                if (to == CptOrderStatus.OFFLINE) {
                    o.setOfflineAt(LocalDateTime.now());
                }
                orderRepository.save(o);
                changed++;
            }
        }
        return changed;
    }

    /**
     * 订单下线（对应原项目 offlineOrder）。
     *
     * @param checkStatus 是否按状态判断退款（等待上线、已上线的订单需要退款）
     */
    @Transactional
    public CptSalesOrder offlineOrder(Long orderId, boolean checkStatus) {
        if (!offliningOrders.add(orderId)) {
            throw BizException.state("订单退款中，请勿重复操作");
        }
        try {
            CptSalesOrder o = orderRepository.findById(orderId).orElse(null);
            if (o == null) {
                throw BizException.notFound("订单");
            }
            guard.check(o.getAccountId());
            if (o.getStatus() == CptOrderStatus.OFFLINE) {
                throw BizException.state("订单已下线");
            }
            BigDecimal refund = BigDecimal.ZERO;
            if (checkStatus && o.getStatus().needRefund()) {
                refund = calRefund(o, LocalDate.now());
                log.info("start offlineOrder orderId: {}, refund: {}", orderId, refund);
                accountService.refund(o.getAccountId(), refund, "CPT 订单#" + orderId + " 下线退款");
            }
            o.setStatus(CptOrderStatus.OFFLINE);
            o.setRefundAmount(refund);
            o.setOfflineAt(LocalDateTime.now());
            o = orderRepository.save(o);
            // 释放该订单下所有问题锁定的时段
            lockService.releaseOrder(orderId);

            // 全部订单下线，询价单标记为退款
            List<CptSalesOrder> orders = orderRepository.findByAskOrderId(o.getAskOrderId());
            if (orders.stream().allMatch(x -> x.getStatus() == CptOrderStatus.OFFLINE)) {
                askOrderRepository.findById(o.getAskOrderId()).ifPresent(a -> {
                    a.setStatus(CptAskOrderStatus.REFUND);
                    askOrderRepository.save(a);
                });
            }
            opLog.log(o.getAccountId(), "CPT_ORDER", orderId, "OFFLINE", "退款 " + refund);
            eventPublisher.publishEvent(new CptOrderRefundEvent(o.getAccountId(), orderId));
            return decorate(List.of(o)).get(0);
        } finally {
            offliningOrders.remove(orderId);
        }
    }

    /** 退款金额：未开始全额退；投放中按明天起未投放天数比例退 [I]。 */
    public static BigDecimal calRefund(CptSalesOrder o, LocalDate today) {
        if (o.getEffectDate().isAfter(today)) {
            return o.getAmount();
        }
        long totalDays = ChronoUnit.DAYS.between(o.getEffectDate(), o.getExpireDate()) + 1;
        long remainDays = Math.max(0, ChronoUnit.DAYS.between(today, o.getExpireDate()));
        return o.getAmount().multiply(BigDecimal.valueOf(remainDays))
                .divide(BigDecimal.valueOf(totalDays), 2, RoundingMode.DOWN);
    }

    // ------------------------------------------------------------------ CPT 计划绑定

    /** 创建 CPT 计划时绑定订单，填充订单 id 和上下线日期。 */
    public void bindPlan(Plan plan, Long askOrderId) {
        if (askOrderId == null) {
            throw BizException.badRequest("CPT 计划需要选择已确认的询价单");
        }
        CptAskOrder a = askOrder(askOrderId);
        if (!Objects.equals(a.getAccountId(), plan.getAccountId())) {
            throw BizException.forbidden();
        }
        if (a.getStatus() != CptAskOrderStatus.ORDERED) {
            throw BizException.state("询价单尚未确认下单");
        }
        CptSalesOrder order = orderRepository.findByAskOrderIdAndStatusIn(askOrderId, LIVE).stream()
                .max(Comparator.comparingLong(CptSalesOrder::getId))
                .orElseThrow(() -> BizException.state("未找到订单"));
        if (!planRepository.findByCptOrderId(order.getId()).isEmpty()) {
            throw BizException.state("该订单已绑定 CPT 计划");
        }
        plan.setCptAskOrderId(askOrderId);
        plan.setCptOrderId(order.getId());
        plan.setOnlineDate(order.getEffectDate());
        plan.setOfflineDate(order.getExpireDate());
    }

    // ------------------------------------------------------------------ 补量 / 排期

    /** 为订单下的问题补量（管理员）：追加投放时段，冲突检查与订单时段相同，不另收费。 */
    @Transactional
    public List<CptOrder> addSupplement(Long orderId, SupplementRequest req) {
        requireAdmin();
        CptSalesOrder order = orderRepository.findById(orderId).orElseThrow(() -> BizException.notFound("订单"));
        if (order.getStatus() == CptOrderStatus.OFFLINE) {
            throw BizException.state(ErrorCode.CPT_ORDER_OFFLINE.getMsg() + "，不能补量");
        }
        if (req.getQaId() == null) {
            throw BizException.badRequest("请选择要补量的问题");
        }
        QuestionAnswer qa = qaRepository.findById(req.getQaId()).orElseThrow(() -> BizException.notFound("问题"));
        Plan plan = planRepository.findById(qa.getPlanId()).orElse(null);
        if (plan == null || !Objects.equals(plan.getCptOrderId(), orderId)) {
            throw BizException.badRequest("问题不属于该订单的 CPT 计划");
        }
        LocalDate start = req.getStartDate();
        LocalDate end = req.getEndDate();
        if (start == null || end == null || end.isBefore(start)) {
            throw BizException.badRequest("请选择正确的补量日期");
        }
        if (start.isBefore(LocalDate.now())) {
            throw BizException.badRequest("补量开始日期不能早于今天");
        }
        if (ChronoUnit.DAYS.between(start, end) + 1 > props.getMaxSupplementDays()) {
            throw BizException.limit("单次补量最长 " + props.getMaxSupplementDays() + " 天");
        }
        CptBizObject biz = new CptBizObject();
        biz.setAccountId(qa.getAccountId());
        biz.setQaId(qa.getId());
        biz.setKeyword(qa.getQuestion().trim());
        biz.setKeywordNorm(TextRules.normalizeKeyword(qa.getQuestion()));
        biz.setStartDate(start);
        biz.setEndDate(end);
        biz.setIgnoreConflict(Boolean.TRUE.equals(req.getIgnoreConflict()));
        biz.setExcludeQaId(qa.getId());
        lockService.lockKeyword(biz.getKeywordNorm());
        CheckResult<CptBizObject> r = cptCheckService.check(biz);
        if (!r.isPassed()) {
            throw new BizException(CptCheckService.PARTIAL_CONFLICT, r.getError().getMsg());
        }
        // 去掉该问题自己已经锁定的日期
        List<CptDateRange> own = scheduleRepository.findByQaIdAndStatus(qa.getId(), CptOrder.ACTIVE).stream()
                .map(s -> new CptDateRange(s.getStartDate(), s.getEndDate())).toList();
        List<CptDateRange> ranges = CptDateRange.subtract(r.getData().getAvailableRanges(), own);
        if (ranges.isEmpty()) {
            throw BizException.state("补量日期已在该问题的投放排期内");
        }
        List<CptOrder> created = lockService.append(order, qa, biz.getKeyword(), biz.getKeywordNorm(),
                ranges.stream().map(x -> new CptQuestionLockService.LockRange(x.getStart(), x.getEnd(), true)).toList(),
                r.getData().getIgnoredConflicts());
        opLog.log(order.getAccountId(), "CPT_ORDER", orderId, "SUPPLEMENT",
                "问题#" + qa.getId() + " 补量 " + CptDateRange.join(ranges));
        return created;
    }

    /** 订单下的排期（含补量）。 */
    public List<CptOrder> schedules(Long orderId) {
        CptSalesOrder order = orderRepository.findById(orderId).orElseThrow(() -> BizException.notFound("订单"));
        guard.check(order.getAccountId());
        List<CptOrder> list = scheduleRepository.findBySalesOrderIdOrderByIdDesc(orderId);
        Map<Long, String> questions = qaRepository.findAllById(list.stream().map(CptOrder::getQaId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(QuestionAnswer::getId, QuestionAnswer::getQuestion));
        LocalDate today = LocalDate.now();
        for (CptOrder s : list) {
            s.setQuestion(questions.getOrDefault(s.getQaId(), "(问题已删除 #" + s.getQaId() + ")"));
            s.setPhase(CptOrder.CANCELED.equals(s.getStatus()) ? "已释放"
                    : s.getStartDate().isAfter(today) ? "待开始" : s.getEndDate().isBefore(today) ? "已结束" : "投放中");
        }
        return list;
    }

    // ------------------------------------------------------------------ internals

    private CptAskOrder askOrder(Long id) {
        return askOrderRepository.findById(id).orElseThrow(() -> BizException.notFound("询价单"));
    }

    private static void requireAdmin() {
        UserContext.CurrentUser u = UserContext.get();
        if (u != null && u.role() != UserContext.Role.ADMIN) {
            throw new BizException(com.rebuild.phoebe.common.ErrorCode.FORBIDDEN, "只有销售（管理员）可以操作");
        }
    }

    private List<CptSalesOrder> decorate(List<CptSalesOrder> orders) {
        if (orders.isEmpty()) {
            return orders;
        }
        Map<Long, Plan> plans = planRepository.findByCptOrderIdIn(orders.stream().map(CptSalesOrder::getId).toList())
                .stream().collect(Collectors.toMap(Plan::getCptOrderId, Function.identity(), (x, y) -> x));
        Map<Long, String> packageNames = askOrderRepository.findAllById(orders.stream().map(CptSalesOrder::getAskOrderId).toList())
                .stream().collect(Collectors.toMap(CptAskOrder::getId, CptAskOrder::getPackageName));
        for (CptSalesOrder o : orders) {
            Plan p = plans.get(o.getId());
            o.setPlanId(p == null ? null : p.getId());
            o.setPlanName(p == null ? null : p.getName());
            o.setIdeaCount(p == null ? 0L : qaRepository.countByPlanId(p.getId()));
            o.setPackageName(packageNames.get(o.getAskOrderId()));
        }
        return orders;
    }
}
