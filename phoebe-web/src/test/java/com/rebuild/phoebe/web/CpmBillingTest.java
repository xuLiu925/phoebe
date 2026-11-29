package com.rebuild.phoebe.web;

import com.rebuild.phoebe.domain.dto.PlanRequest;
import com.rebuild.phoebe.domain.entity.CpmAccrual;
import com.rebuild.phoebe.domain.entity.ImpressionLog;
import com.rebuild.phoebe.domain.entity.Plan;
import com.rebuild.phoebe.domain.entity.QuestionAnswer;
import com.rebuild.phoebe.domain.enums.Channel;
import com.rebuild.phoebe.domain.enums.Device;
import com.rebuild.phoebe.domain.enums.PlanType;
import com.rebuild.phoebe.domain.repository.AccountRepository;
import com.rebuild.phoebe.domain.repository.CpmAccrualRepository;
import com.rebuild.phoebe.domain.repository.QuestionAnswerRepository;
import com.rebuild.phoebe.domain.service.PlanService;
import com.rebuild.phoebe.simulator.SimulatorProperties;
import com.rebuild.phoebe.simulator.auction.Candidate;
import com.rebuild.phoebe.simulator.auction.GspAuctionEngine;
import com.rebuild.phoebe.simulator.billing.BillingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** CPM：白名单、固定移动出价比例、与 CPC 按 eCPM 混排、按千次展现累计扣费。 */
@SpringBootTest
@Transactional
class CpmBillingTest extends TestSupport {
    @Autowired PlanService planService;
    @Autowired BillingService billingService;
    @Autowired QuestionAnswerRepository qaRepository;
    @Autowired CpmAccrualRepository accrualRepository;
    @Autowired AccountRepository accountRepository;

    private static Candidate cand(long qaId, long accountId, String billingType, String eBid, double q) {
        Candidate c = new Candidate();
        c.setQaId(qaId);
        c.setAccountId(accountId);
        c.setBillingType(billingType);
        c.setEffectiveBid(new BigDecimal(eBid));
        c.setQuality(q);
        return c;
    }

    @Test
    void cpcAndCpmRankByEcpm() {
        GspAuctionEngine engine = new GspAuctionEngine(new SimulatorProperties());
        // CPC 1.00 × 质量度 1.0 × 基准点击率 0.05 × 1000 = eCPM 50；CPM 60 胜出，按下一名 eCPM + 0.01 计费
        List<Candidate> r = engine.run(List.of(cand(1, 1, "CPC", "1.00", 1.0), cand(2, 2, "CPM", "60.00", 1.0)), 1);
        assertThat(r.get(0).getQaId()).isEqualTo(2);
        assertThat(r.get(0).getScore()).isEqualTo(60.0);
        assertThat(r.get(0).getChargePrice()).isEqualByComparingTo("50.01");
        assertThat(r.get(1).getScore()).isEqualTo(50.0);
        assertThat(r.get(1).getChargePrice()).isEqualByComparingTo("0.30");

        // CPC 胜出时，按下一名 CPM 的 eCPM 折算回单次点击价：40 / (1.0 × 0.05 × 1000) + 0.01 = 0.81
        r = engine.run(List.of(cand(1, 1, "CPC", "1.00", 1.0), cand(2, 2, "CPM", "40.00", 1.0)), 2);
        assertThat(r.get(0).getQaId()).isEqualTo(1);
        assertThat(r.get(0).getChargePrice()).isEqualByComparingTo("0.81");
        // CPM 没有下一名时取 CPM 底价
        assertThat(r.get(1).getChargePrice()).isEqualByComparingTo("5.00");
    }

    @Test
    void cpmPlanNeedsWhiteListAndFixedWiseRatio() {
        PlanRequest r = new PlanRequest();
        r.setName("CPM白名单测试");
        r.setMobileBidRatio(new BigDecimal("2.50"));
        r.setPlanType(PlanType.CPM);
        asAdvertiser(2);
        assertThatThrownBy(() -> planService.create(r)).hasMessageContaining("未开通CPM投放权限");
        asAdvertiser(1);
        Plan p = planService.create(r);
        assertThat(p.getMobileBidRatio()).isEqualByComparingTo("1.00");
    }

    @Test
    void cpmImpressionsAccrueAndSettleByCent() {
        QuestionAnswer qa = qaRepository.findAll().stream().filter(x -> x.getAccountId() == 1L).findFirst().orElseThrow();
        BigDecimal before = accountRepository.findById(1L).orElseThrow().getBalance();
        ImpressionLog imp = new ImpressionLog();
        imp.setAccountId(1L);
        imp.setPlanId(qa.getPlanId());
        imp.setQaId(qa.getId());
        imp.setDevice(Device.PC);
        imp.setChannel(Channel.ZHIDAO);
        imp.setChargePrice(new BigDecimal("6.00"));
        // 每次展现 0.006 元：第一次不足一分只累计，第二次累计 0.012 扣 0.01
        assertThat(billingService.chargeCpmImpression(imp, qa)).isEqualByComparingTo("0");
        assertThat(billingService.chargeCpmImpression(imp, qa)).isEqualByComparingTo("0.01");
        CpmAccrual acc = accrualRepository.findByQaId(qa.getId()).orElseThrow();
        assertThat(acc.getImpressions()).isEqualTo(2L);
        assertThat(acc.getPendingAmount()).isEqualByComparingTo("0.002");
        assertThat(acc.getSettledAmount()).isEqualByComparingTo("0.01");
        assertThat(accountRepository.findById(1L).orElseThrow().getBalance()).isEqualByComparingTo(before.subtract(new BigDecimal("0.01")));
    }
}
