package com.rebuild.phoebe.web;

import com.rebuild.phoebe.domain.dto.PlanRequest;
import com.rebuild.phoebe.domain.dto.QaRequest;
import com.rebuild.phoebe.domain.dto.UnitRequest;
import com.rebuild.phoebe.domain.entity.Plan;
import com.rebuild.phoebe.domain.enums.Channel;
import com.rebuild.phoebe.domain.enums.Device;
import com.rebuild.phoebe.domain.enums.PlanType;
import com.rebuild.phoebe.domain.enums.RunStatus;
import com.rebuild.phoebe.domain.event.RefreshPlanFrontChainEvent;
import com.rebuild.phoebe.domain.repository.PlanRepository;
import com.rebuild.phoebe.domain.service.PlanService;
import com.rebuild.phoebe.domain.service.QaService;
import com.rebuild.phoebe.domain.service.UnitService;
import com.rebuild.phoebe.domain.service.frontchain.PlanFrontChainRefreshProcessor;
import com.rebuild.phoebe.simulator.search.SearchSimulator;
import com.rebuild.phoebe.web.task.TaskRunService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 计划类型 CPC/CPM/CPT 与计划前链刷新。演示数据：计划 1 物料完整；计划 2 没有有效中间页。 */
@SpringBootTest
@Transactional
@RecordApplicationEvents
class PlanTypeFrontChainTest extends TestSupport {
    @Autowired PlanService planService;
    @Autowired UnitService unitService;
    @Autowired QaService qaService;
    @Autowired PlanRepository planRepository;
    @Autowired PlanFrontChainRefreshProcessor processor;
    @Autowired SearchSimulator search;
    @Autowired TaskRunService taskRunService;
    @Autowired ApplicationEvents events;

    private PlanRequest planReq(String name, PlanType type) {
        PlanRequest r = new PlanRequest();
        r.setName(name);
        r.setMobileBidRatio(new BigDecimal("1.00"));
        r.setPlanType(type);
        return r;
    }

    private UnitRequest unitReq(String bid) {
        UnitRequest u = new UnitRequest();
        u.setName("类型单元" + System.nanoTime());
        u.setBid(new BigDecimal(bid));
        return u;
    }

    @Test
    void cpmPlanHasHigherMinBidAndTypeIsImmutable() {
        asAdvertiser(1);
        Plan cpm = planService.create(planReq("CPM测试计划", PlanType.CPM));
        assertThat(cpm.getPlanType()).isEqualTo(PlanType.CPM);
        assertThat(planService.create(planReq("默认类型计划", null)).getPlanType()).isEqualTo(PlanType.CPC);

        assertThatThrownBy(() -> unitService.create(cpm.getId(), unitReq("1.00"))).hasMessageContaining("5.00");
        Long unitId = unitService.create(cpm.getId(), unitReq("6.00")).getId();
        QaRequest q = new QaRequest();
        q.setQuestion("眼霜CPM出价测试怎么选？");
        q.setAnswer(QaServiceTest.ANSWER);
        q.setBid(new BigDecimal("2.00"));
        assertThatThrownBy(() -> qaService.create(unitId, q)).hasMessageContaining("5.00");

        assertThatThrownBy(() -> planService.update(cpm.getId(), planReq("CPM测试计划", PlanType.CPT)))
                .hasMessageContaining("不能修改");
    }

    @Test
    void cptAndCpmPlansDoNotJoinCpcAuction() {
        Plan plan = planRepository.findById(1L).orElseThrow();
        plan.setPlanType(PlanType.CPT);
        planRepository.save(plan);
        SearchSimulator.SearchRequest r = new SearchSimulator.SearchRequest();
        r.setQuery("眼霜什么牌子好");
        r.setDevice(Device.PC);
        r.setChannel(Channel.ZHIDAO);
        assertThat(search.search(r).getExcluded())
                .anyMatch(e -> e.getQaId() == 1L && e.getReasons().stream().anyMatch(x -> x.contains("CPT 计划不参与 CPC 竞价")));
    }

    @Test
    void frontChainProcessorWritesStatus() {
        assertThat(processor.process(1L, 1L)).isEqualTo(PlanFrontChainRefreshProcessor.VALID);
        assertThat(processor.process(2L, 1L)).isEqualTo(PlanFrontChainRefreshProcessor.INVALID);
        Plan p2 = planRepository.findById(2L).orElseThrow();
        assertThat(p2.getFrontReasons()).contains("无启用且审核通过的中间页");
        assertThat(p2.getFrontRefreshTime()).isNotNull();
        assertThat(processor.process(2L, 99L)).isNull(); // 账户不匹配不处理
    }

    @Test
    void materialChangePublishesRefreshEvent() {
        asAdvertiser(1);
        qaService.setStatus(1L, RunStatus.PAUSED);
        assertThat(events.stream(RefreshPlanFrontChainEvent.class))
                .anyMatch(e -> e.getUserIdToPlanIds().getOrDefault(1L, java.util.Set.of()).contains(1L));
        planService.setStatus(1L, RunStatus.PAUSED);
        processor.process(1L, 1L);
        assertThat(planRepository.findById(1L).orElseThrow().getFrontReasons()).contains("计划已暂停");
    }

    @Test
    void refreshTaskRefreshesAllPlans() {
        taskRunService.run("refreshPlanFrontChainTask", new String[0]);
        assertThat(planRepository.findAll()).allMatch(p -> p.getFrontStatus() != null);
        assertThat(planRepository.findById(1L).orElseThrow().getFrontStatus()).isEqualTo("VALID");
    }
}
