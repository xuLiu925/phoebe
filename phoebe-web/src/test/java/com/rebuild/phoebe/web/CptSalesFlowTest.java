package com.rebuild.phoebe.web;

import com.rebuild.phoebe.common.BizException;
import com.rebuild.phoebe.common.TextRules;
import com.rebuild.phoebe.common.UserContext;
import com.rebuild.phoebe.domain.lock.DistributedLock;
import com.rebuild.phoebe.domain.service.cpt.CptQuestionLockService;
import com.rebuild.phoebe.domain.dto.PlanRequest;
import com.rebuild.phoebe.domain.dto.QaRequest;
import com.rebuild.phoebe.domain.dto.UnitRequest;
import com.rebuild.phoebe.domain.entity.CptAskOrder;
import com.rebuild.phoebe.domain.entity.CptOrder;
import com.rebuild.phoebe.domain.entity.CptSalesOrder;
import com.rebuild.phoebe.domain.entity.Plan;
import com.rebuild.phoebe.domain.entity.QuestionAnswer;
import com.rebuild.phoebe.domain.enums.CptAskOrderStatus;
import com.rebuild.phoebe.domain.enums.CptOrderStatus;
import com.rebuild.phoebe.domain.enums.PlanType;
import com.rebuild.phoebe.domain.enums.RunStatus;
import com.rebuild.phoebe.domain.repository.AccountRepository;
import com.rebuild.phoebe.domain.repository.CptAskOrderRepository;
import com.rebuild.phoebe.domain.repository.CptOrderRepository;
import com.rebuild.phoebe.domain.repository.CptSalesOrderRepository;
import com.rebuild.phoebe.domain.repository.PlanRepository;
import com.rebuild.phoebe.domain.service.PlanService;
import com.rebuild.phoebe.domain.service.QaService;
import com.rebuild.phoebe.domain.service.UnitService;
import com.rebuild.phoebe.domain.service.cpt.CptSalesService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** CPT 售卖流程：询价单 → 订单 → CPT 计划/问题锁定 → 补量 → 下线退款。 */
@SpringBootTest
@Transactional
class CptSalesFlowTest extends TestSupport {
    @Autowired CptSalesService sales;
    @Autowired PlanService planService;
    @Autowired UnitService unitService;
    @Autowired QaService qaService;
    @Autowired PlanRepository planRepository;
    @Autowired CptOrderRepository scheduleRepository;
    @Autowired CptSalesOrderRepository orderRepository;
    @Autowired CptAskOrderRepository askOrderRepository;
    @Autowired AccountRepository accountRepository;
    @Autowired DistributedLock distributedLock;

    private void asAdmin() {
        UserContext.set(new UserContext.CurrentUser(1L, "admin", UserContext.Role.ADMIN, null));
    }

    private CptAskOrder newAskOrder(LocalDate effect) {
        asAdmin();
        CptSalesService.AskOrderRequest r = new CptSalesService.AskOrderRequest();
        r.setAccountId(1L);
        r.setPackageCode("ZSYX_CPT_LITE");
        r.setPeriodDays(7);
        r.setCopies(2);
        r.setEffectDate(effect);
        r.setSalesEmail("sales@example.com");
        return sales.createAskOrder(r);
    }

    private PlanRequest planReq(String name, Long askOrderId) {
        PlanRequest r = new PlanRequest();
        r.setName(name);
        r.setMobileBidRatio(new BigDecimal("1.00"));
        r.setPlanType(PlanType.CPT);
        r.setAskOrderId(askOrderId);
        return r;
    }

    private QaRequest qaReq(String question) {
        QaRequest r = new QaRequest();
        r.setQuestion(question);
        r.setAnswer(QaServiceTest.ANSWER);
        return r;
    }

    private List<CptOrder> active(Long qaId) {
        return scheduleRepository.findByQaIdAndStatus(qaId, CptOrder.ACTIVE);
    }

    @Test
    void askOrderToOrderToCptPlanAndQuestions() {
        LocalDate effect = LocalDate.now().plusDays(1);
        CptAskOrder ask = newAskOrder(effect);
        assertThat(ask.getStatus()).isEqualTo(CptAskOrderStatus.ASKING);
        assertThat(ask.getExpireDate()).isEqualTo(effect.plusDays(6));
        assertThat(ask.getTotalPrice()).isEqualByComparingTo("1600");

        // 广告主不能录入询价单
        asAdvertiser(1);
        assertThatThrownBy(() -> sales.createAskOrder(new CptSalesService.AskOrderRequest()))
                .isInstanceOf(BizException.class).hasMessageContaining("销售");

        // 未确认的询价单不能建 CPT 计划
        assertThatThrownBy(() -> planService.create(planReq("CPT售卖计划", ask.getId())))
                .hasMessageContaining("尚未确认");

        BigDecimal before = accountRepository.findById(1L).orElseThrow().getBalance();
        CptSalesOrder order = sales.confirmAskOrder(ask.getId());
        assertThat(order.getStatus()).isEqualTo(CptOrderStatus.WAIT_ONLINE);
        assertThat(order.getIdeaLimit()).isEqualTo(2);
        assertThat(accountRepository.findById(1L).orElseThrow().getBalance()).isEqualByComparingTo(before.subtract(new BigDecimal("1600")));
        assertThat(askOrderRepository.findById(ask.getId()).orElseThrow().getStatus()).isEqualTo(CptAskOrderStatus.ORDERED);

        // CPT 计划必须选询价单，绑定订单并填充上下线日期
        assertThatThrownBy(() -> planService.create(planReq("CPT无询价单", null))).hasMessageContaining("询价单");
        Plan plan = planService.create(planReq("CPT售卖计划", ask.getId()));
        assertThat(plan.getCptOrderId()).isEqualTo(order.getId());
        assertThat(plan.getOnlineDate()).isEqualTo(effect);
        assertThat(plan.getOfflineDate()).isEqualTo(effect.plusDays(6));
        assertThatThrownBy(() -> planService.create(planReq("CPT售卖计划2", ask.getId()))).hasMessageContaining("已绑定");

        UnitRequest ur = new UnitRequest();
        ur.setName("CPT售卖单元");
        ur.setBid(new BigDecimal("1.00"));
        Long unitId = unitService.create(plan.getId(), ur).getId();

        // 问题标题锁定订单投放时段
        QuestionAnswer qa1 = qaService.create(unitId, qaReq("眼霜CPT售卖流程测试怎么选？"));
        List<CptOrder> locks = active(qa1.getId());
        assertThat(locks).hasSize(1);
        assertThat(locks.get(0).getSalesOrderId()).isEqualTo(order.getId());
        assertThat(locks.get(0).getStartDate()).isEqualTo(effect);
        assertThat(locks.get(0).getEndDate()).isEqualTo(effect.plusDays(6));
        assertThat(locks.get(0).getSupplement()).isFalse();
        // 冲突检查 + 写排期期间持有词锁，直到事务结束才释放（本测试方法是一个事务）
        assertThat(distributedLock.isLocked(CptQuestionLockService.keywordLockKey(
                TextRules.normalizeKeyword("眼霜CPT售卖流程测试怎么选？")))).isTrue();

        // 问题数上限 = 每份 1 个 × 2 份
        QuestionAnswer qa2 = qaService.create(unitId, qaReq("面部精华CPT售卖流程测试哪个好？"));
        assertThatThrownBy(() -> qaService.create(unitId, qaReq("防晒霜CPT售卖流程测试哪个好？")))
                .hasMessageContaining("问题数已达订单上限");

        // 删除问题释放排期；同一个标题已被另一个问题锁定时整段冲突（另一个单元，避开单元内重复检查）
        qaService.delete(qa2.getId());
        assertThat(active(qa2.getId())).isEmpty();
        ur.setName("CPT售卖单元2");
        Long unit2 = unitService.create(plan.getId(), ur).getId();
        assertThatThrownBy(() -> qaService.create(unit2, qaReq("眼霜CPT售卖流程测试怎么选？")))
                .hasMessageContaining("已被包断");

        // 补量：追加订单结束后的 3 天；与订单时段重合的部分不重复锁定
        asAdmin();
        CptSalesService.SupplementRequest sr = new CptSalesService.SupplementRequest();
        sr.setQaId(qa1.getId());
        sr.setStartDate(effect.plusDays(5));
        sr.setEndDate(effect.plusDays(9));
        List<CptOrder> sup = sales.addSupplement(order.getId(), sr);
        assertThat(sup).hasSize(1);
        assertThat(sup.get(0).getSupplement()).isTrue();
        assertThat(sup.get(0).getStartDate()).isEqualTo(effect.plusDays(7));
        assertThat(sup.get(0).getEndDate()).isEqualTo(effect.plusDays(9));
        sr.setStartDate(effect);
        sr.setEndDate(effect.plusDays(2));
        assertThatThrownBy(() -> sales.addSupplement(order.getId(), sr)).hasMessageContaining("已在该问题的投放排期内");

        // 改标题：释放旧标题，按订单时段 + 补量时段重新锁定
        asAdvertiser(1);
        qaService.update(qa1.getId(), qaReq("眼霜CPT售卖流程改标题测试怎么选？"));
        List<CptOrder> relocked = active(qa1.getId());
        assertThat(relocked).hasSize(2);
        assertThat(relocked).allMatch(s -> s.getKeyword().equals("眼霜CPT售卖流程改标题测试怎么选？"));
        assertThat(relocked).anyMatch(s -> Boolean.TRUE.equals(s.getSupplement()));

        // 下线：等待上线全额退款，释放排期，询价单标记退款，计划暂停
        BigDecimal beforeRefund = accountRepository.findById(1L).orElseThrow().getBalance();
        CptSalesOrder off = sales.offlineOrder(order.getId(), true);
        assertThat(off.getStatus()).isEqualTo(CptOrderStatus.OFFLINE);
        assertThat(off.getRefundAmount()).isEqualByComparingTo("1600");
        assertThat(accountRepository.findById(1L).orElseThrow().getBalance()).isEqualByComparingTo(beforeRefund.add(new BigDecimal("1600")));
        assertThat(active(qa1.getId())).isEmpty();
        assertThat(askOrderRepository.findById(ask.getId()).orElseThrow().getStatus()).isEqualTo(CptAskOrderStatus.REFUND);
        assertThat(planRepository.findById(plan.getId()).orElseThrow().getStatus()).isEqualTo(RunStatus.PAUSED);
        assertThatThrownBy(() -> sales.offlineOrder(order.getId(), true)).hasMessageContaining("已下线");
        assertThatThrownBy(() -> qaService.create(unitId, qaReq("防晒霜CPT售卖流程下线后测试？")))
                .hasMessageContaining("订单已下线");
    }

    @Test
    void refundAndStatusRefresh() {
        CptSalesOrder o = new CptSalesOrder();
        LocalDate today = LocalDate.now();
        o.setEffectDate(today.minusDays(2));
        o.setExpireDate(today.plusDays(7));
        o.setAmount(new BigDecimal("1000"));
        // 共 10 天，已投放 3 天（含今天），退明天起 7 天
        assertThat(CptSalesService.calRefund(o, today)).isEqualByComparingTo("700.00");
        o.setEffectDate(today.plusDays(1));
        assertThat(CptSalesService.calRefund(o, today)).isEqualByComparingTo("1000");

        CptAskOrder ask = newAskOrder(today.plusDays(2));
        asAdvertiser(1);
        CptSalesOrder order = sales.confirmAskOrder(ask.getId());
        assertThat(order.getStatus()).isEqualTo(CptOrderStatus.WAIT_ONLINE);
        CptSalesOrder saved = orderRepository.findById(order.getId()).orElseThrow();
        saved.setEffectDate(today);
        orderRepository.save(saved);
        sales.refreshStatus();
        assertThat(orderRepository.findById(order.getId()).orElseThrow().getStatus()).isEqualTo(CptOrderStatus.ONLINE);
        saved = orderRepository.findById(order.getId()).orElseThrow();
        saved.setEffectDate(today.minusDays(8));
        saved.setExpireDate(today.minusDays(1));
        orderRepository.save(saved);
        sales.refreshStatus();
        assertThat(orderRepository.findById(order.getId()).orElseThrow().getStatus()).isEqualTo(CptOrderStatus.OFFLINE);
    }
}
