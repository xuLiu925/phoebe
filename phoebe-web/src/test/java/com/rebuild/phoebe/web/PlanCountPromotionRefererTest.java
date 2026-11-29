package com.rebuild.phoebe.web;

import com.rebuild.phoebe.common.UserContext;
import com.rebuild.phoebe.domain.config.PhoebeRules;
import com.rebuild.phoebe.domain.dto.PlanRequest;
import com.rebuild.phoebe.domain.entity.CptAskOrder;
import com.rebuild.phoebe.domain.entity.CptPromotion;
import com.rebuild.phoebe.domain.enums.PlanType;
import com.rebuild.phoebe.domain.repository.PlanRepository;
import com.rebuild.phoebe.domain.service.PlanService;
import com.rebuild.phoebe.domain.service.cpt.CptPromotionService;
import com.rebuild.phoebe.domain.service.cpt.CptSalesService;
import com.rebuild.phoebe.domain.validate.dto.CheckResult;
import com.rebuild.phoebe.domain.validate.dto.PlanBizObject;
import com.rebuild.phoebe.domain.validate.filter.plan.PlanCountFilter;
import com.rebuild.phoebe.web.config.RefererInterceptor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 计划数量按类型限制、内部账户豁免；CPT 限时优惠；接口来源检查。 */
@SpringBootTest
@Transactional
class PlanCountPromotionRefererTest extends TestSupport {
    @Autowired PlanService planService;
    @Autowired PlanRepository planRepository;
    @Autowired PlanCountFilter planCountFilter;
    @Autowired PhoebeRules rules;
    @Autowired CptSalesService sales;
    @Autowired CptPromotionService promotionService;

    private PlanRequest req(String name, PlanType type) {
        PlanRequest r = new PlanRequest();
        r.setName(name);
        r.setMobileBidRatio(new BigDecimal("1.00"));
        r.setPlanType(type);
        return r;
    }

    private static PlanBizObject biz(long accountId, PlanType type) {
        PlanBizObject b = new PlanBizObject();
        b.setAccountId(accountId);
        b.setPlanType(type);
        return b;
    }

    @Test
    void planCountIsLimitedPerPlanTypeAndInnerAccountIsExempt() {
        int oldMax = rules.getMaxPlansPerAccount();
        List<Long> oldInner = rules.getInnerAccountIds();
        try {
            int cpcCount = (int) planRepository.countByAccountIdAndPlanType(1L, PlanType.CPC);
            rules.setMaxPlansPerAccount(cpcCount);
            asAdvertiser(1);
            assertThatThrownBy(() -> planService.create(req("超限CPC计划", PlanType.CPC))).hasMessageContaining("计划数量已达上限");
            // 其他计划类型单独计数
            assertThat(planService.create(req("CPM计划不受CPC数量影响", PlanType.CPM)).getPlanType()).isEqualTo(PlanType.CPM);

            // 批量：本批新增累加后超限，本批同类型全部失败
            rules.setMaxPlansPerAccount(cpcCount + 1);
            Map<Long, PlanBizObject> batch = new LinkedHashMap<>();
            batch.put(1L, biz(1, PlanType.CPC));
            batch.put(2L, biz(1, PlanType.CPC));
            batch.put(3L, biz(2, PlanType.CPC));
            Map<Long, CheckResult<PlanBizObject>> r = planCountFilter.check(1L, null, batch);
            assertThat(r.get(1L).isPassed()).isFalse();
            assertThat(r.get(2L).isPassed()).isFalse();
            assertThat(r.get(3L).isPassed()).isTrue();

            // 内部账户不受限制
            rules.setMaxPlansPerAccount(cpcCount);
            rules.setInnerAccountIds(List.of(1L));
            assertThat(planService.create(req("内部账户CPC计划", PlanType.CPC)).getId()).isNotNull();
        } finally {
            rules.setMaxPlansPerAccount(oldMax);
            rules.setInnerAccountIds(oldInner);
        }
    }

    @Test
    void promotionAppliedToAskOrder() {
        UserContext.set(new UserContext.CurrentUser(1L, "admin", UserContext.Role.ADMIN, null));
        CptSalesService.AskOrderRequest r = new CptSalesService.AskOrderRequest();
        r.setAccountId(1L);
        r.setPackageCode("ZSYX_CPT_STANDARD");
        r.setPeriodDays(7);
        r.setCopies(1);
        r.setEffectDate(LocalDate.now().plusDays(1));
        // 未指定：自动使用公开的“限时九折”
        CptAskOrder a = sales.createAskOrder(r);
        assertThat(a.getPromotionTitle()).isEqualTo("限时九折");
        assertThat(a.getOriginalUnitPrice()).isEqualByComparingTo("2000");
        assertThat(a.getTotalPrice()).isEqualByComparingTo("1800");

        // 轻量包只有隐藏优惠：不自动使用，销售指定后才生效
        r.setPackageCode("ZSYX_CPT_LITE");
        r.setCopies(2);
        assertThat(sales.createAskOrder(r).getTotalPrice()).isEqualByComparingTo("1600");
        CptPromotion hidden = promotionService.validPromotions("ZSYX_CPT_LITE", true).get(0);
        assertThat(hidden.getHidden()).isTrue();
        assertThat(promotionService.validPromotions("ZSYX_CPT_LITE", false)).isEmpty();
        r.setPromotionId(hidden.getId());
        assertThat(sales.createAskOrder(r).getTotalPrice()).isEqualByComparingTo("1400");

        // 关闭的优惠、套餐不符的优惠不能使用
        promotionService.setStatus(hidden.getId(), false);
        assertThatThrownBy(() -> sales.createAskOrder(r)).hasMessageContaining("未生效或已过期");
        r.setPackageCode("ZSYX_CPT_STANDARD");
        assertThatThrownBy(() -> sales.createAskOrder(r)).hasMessageContaining("不适用");

        CptPromotion p = new CptPromotion();
        p.setStatus(true);
        p.setEffectTime(LocalDateTime.now().plusDays(1));
        p.setExpireTime(LocalDateTime.now().plusDays(2));
        assertThat(p.isValid(LocalDateTime.now())).isFalse();
        p.setDiscount("{\"type\":\"RATE\",\"value\":0.85}");
        assertThat(CptPromotionService.apply(new BigDecimal("800"), p)).isEqualByComparingTo("680.00");
        p.setDiscount("{\"type\":\"MINUS\",\"value\":900}");
        assertThat(CptPromotionService.apply(new BigDecimal("800"), p)).isEqualByComparingTo("0");
    }

    @Test
    void refererInterceptorRejectsOtherOrigins() throws Exception {
        RefererInterceptor interceptor = new RefererInterceptor(List.of("https://phoebe.example.com/"));
        MockHttpServletRequest ok = new MockHttpServletRequest("GET", "/api/plans");
        ok.addHeader("Referer", "https://phoebe.example.com/#/home");
        assertThat(interceptor.preHandle(ok, new MockHttpServletResponse(), null)).isTrue();

        MockHttpServletRequest bad = new MockHttpServletRequest("GET", "/api/plans");
        bad.addHeader("Referer", "https://evil.example.com/");
        MockHttpServletResponse resp = new MockHttpServletResponse();
        assertThat(interceptor.preHandle(bad, resp, null)).isFalse();
        assertThat(resp.getStatus()).isEqualTo(403);
        assertThat(resp.getContentAsString(java.nio.charset.StandardCharsets.UTF_8)).contains("非法的请求来源");
        assertThat(interceptor.preHandle(new MockHttpServletRequest("GET", "/api/plans"), new MockHttpServletResponse(), null)).isFalse();
    }
}
