package com.rebuild.phoebe.web;

import com.rebuild.phoebe.common.UserContext;
import com.rebuild.phoebe.domain.common.utils.JsonUtils;
import com.rebuild.phoebe.domain.dto.PlanRequest;
import com.rebuild.phoebe.domain.dto.QaAttachInfo;
import com.rebuild.phoebe.domain.dto.QaCopyResult;
import com.rebuild.phoebe.domain.dto.QaRequest;
import com.rebuild.phoebe.domain.dto.UnitRequest;
import com.rebuild.phoebe.domain.entity.CptAskOrder;
import com.rebuild.phoebe.domain.entity.CptOrder;
import com.rebuild.phoebe.domain.entity.Plan;
import com.rebuild.phoebe.domain.entity.QuestionAnswer;
import com.rebuild.phoebe.domain.enums.AuditStatus;
import com.rebuild.phoebe.domain.enums.PlanType;
import com.rebuild.phoebe.domain.event.listener.UpdateQaQualityListener;
import com.rebuild.phoebe.domain.repository.CptOrderRepository;
import com.rebuild.phoebe.domain.repository.QuestionAnswerRepository;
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

/** 复制 / 转移问答（copyIdea / moveCptIdea）与质量分更新加锁。 */
@SpringBootTest
@Transactional
class QaCopyMoveTest extends TestSupport {
    @Autowired QaService qaService;
    @Autowired PlanService planService;
    @Autowired UnitService unitService;
    @Autowired CptSalesService sales;
    @Autowired QuestionAnswerRepository qaRepository;
    @Autowired CptOrderRepository scheduleRepository;
    @Autowired UpdateQaQualityListener qualityListener;

    private Plan plan(String name, PlanType type, Long askOrderId) {
        PlanRequest r = new PlanRequest();
        r.setName(name);
        r.setMobileBidRatio(new BigDecimal("1.00"));
        r.setPlanType(type);
        r.setAskOrderId(askOrderId);
        return planService.create(r);
    }

    private Long unit(Long planId, String name) {
        UnitRequest ur = new UnitRequest();
        ur.setName(name);
        ur.setBid(new BigDecimal("1.00"));
        return unitService.create(planId, ur).getId();
    }

    private QuestionAnswer qa(Long unitId, String question) {
        QaRequest r = new QaRequest();
        r.setQuestion(question);
        r.setAnswer(QaServiceTest.ANSWER);
        return qaService.create(unitId, r);
    }

    private Long confirmedAskOrder(LocalDate effect) {
        UserContext.set(new UserContext.CurrentUser(1L, "admin", UserContext.Role.ADMIN, null));
        CptSalesService.AskOrderRequest r = new CptSalesService.AskOrderRequest();
        r.setAccountId(1L);
        r.setPackageCode("ZSYX_CPT_LITE");
        r.setPeriodDays(7);
        r.setCopies(2);
        r.setEffectDate(effect);
        CptAskOrder a = sales.createAskOrder(r);
        asAdvertiser(1);
        sales.confirmAskOrder(a.getId());
        return a.getId();
    }

    @Test
    void copyQasSkipsAlreadyCopiedAndReportsFailures() {
        asAdvertiser(1);
        Plan source = plan("复制来源计划", PlanType.CPC, null);
        Long su = unit(source.getId(), "复制来源单元");
        QuestionAnswer a = qa(su, "眼霜复制测试一怎么选？");
        QuestionAnswer b = qa(su, "眼霜复制测试二怎么选？");
        Plan target = plan("复制目标计划", PlanType.CPC, null);

        assertThatThrownBy(() -> qaService.copyQas(target.getId(), source.getId(), null, false)).hasMessageContaining("没有单元");
        Long tu = unit(target.getId(), "复制目标单元");
        // 目标单元已有同名问题：这一条失败，另一条成功
        qa(tu, "眼霜复制测试二怎么选？");

        QaCopyResult r = qaService.copyQas(target.getId(), source.getId(), null, false);
        assertThat(r.getUnitId()).isEqualTo(tu);
        assertThat(r.getSuccessNumber()).isEqualTo(1);
        assertThat(r.getFailNumber()).isEqualTo(1);
        assertThat(r.getFail().get(0).getCopyFromQaId()).isEqualTo(b.getId());
        QuestionAnswer copied = qaRepository.findById(r.getSuccessQaIds().get(a.getId())).orElseThrow();
        assertThat(copied.getUnitId()).isEqualTo(tu);
        assertThat(copied.getAuditStatus()).isEqualTo(AuditStatus.PENDING);
        assertThat(JsonUtils.fromJson(copied.getAttachInfo(), QaAttachInfo.class).getCopyFromQaId()).isEqualTo(a.getId());

        // 再复制一次：已经复制过的跳过
        QaCopyResult again = qaService.copyQas(target.getId(), source.getId(), List.of(a.getId()), false);
        assertThat(again.getSkippedNumber()).isEqualTo(1);
        assertThat(again.getSuccessNumber()).isZero();

        assertThatThrownBy(() -> qaService.copyQas(target.getId(), source.getId(), List.of(a.getId()), true)).hasMessageContaining("CPT");
    }

    @Test
    void moveCptQaKeepsDatesAndDeletesSource() {
        LocalDate effect = LocalDate.now().plusDays(1);
        Long ask1 = confirmedAskOrder(effect);
        Long ask2 = confirmedAskOrder(effect);
        Plan p1 = plan("CPT转移来源", PlanType.CPT, ask1);
        Plan p2 = plan("CPT转移目标", PlanType.CPT, ask2);
        Long u1 = unit(p1.getId(), "CPT转移来源单元");
        unit(p2.getId(), "CPT转移目标单元");
        QuestionAnswer src = qa(u1, "眼霜CPT转移测试怎么选？");
        assertThat(scheduleRepository.findByQaIdAndStatus(src.getId(), CptOrder.ACTIVE)).hasSize(1);

        // 复制：同一标题同一时段已被来源问题锁定，整段冲突
        QaCopyResult copy = qaService.copyQas(p2.getId(), p1.getId(), List.of(src.getId()), false);
        assertThat(copy.getFailNumber()).isEqualTo(1);
        assertThat(copy.getFail().get(0).getReason()).contains("已被包断");

        // 转移：来源问题的时段不算冲突，成功后删除来源问答并释放时段
        QaCopyResult move = qaService.copyQas(p2.getId(), p1.getId(), List.of(src.getId()), true);
        assertThat(move.getSuccessNumber()).isEqualTo(1);
        Long newId = move.getSuccessQaIds().get(src.getId());
        assertThat(qaRepository.findById(src.getId())).isEmpty();
        assertThat(scheduleRepository.findByQaIdAndStatus(src.getId(), CptOrder.ACTIVE)).isEmpty();
        List<CptOrder> locks = scheduleRepository.findByQaIdAndStatus(newId, CptOrder.ACTIVE);
        assertThat(locks).hasSize(1);
        assertThat(locks.get(0).getPlanId()).isEqualTo(p2.getId());
        assertThat(locks.get(0).getStartDate()).isEqualTo(effect);
    }

    @Test
    void qualityUpdateWaitsForLockAndRetries() throws Exception {
        String key = "1_999999";
        String token = qualityListener.lock(key);
        assertThat(qualityListener.isLocked(key)).isTrue();
        // 另一个线程要更新同一条问答：等锁释放后才能拿到锁（不写库，避免影响其他测试的数据）
        Thread t = new Thread(() -> {
            try {
                qualityListener.unlock(key, qualityListener.lock(key));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        t.start();
        Thread.sleep(300);
        assertThat(t.isAlive()).isTrue();
        qualityListener.unlock(key, token);
        t.join(5000);
        assertThat(t.isAlive()).isFalse();
        assertThat(qualityListener.isLocked(key)).isFalse();

        int[] calls = {0};
        UpdateQaQualityListener.runWithRetry(() -> {
            if (++calls[0] < 3) {
                throw new IllegalStateException("busy");
            }
        });
        assertThat(calls[0]).isEqualTo(3);
    }
}
