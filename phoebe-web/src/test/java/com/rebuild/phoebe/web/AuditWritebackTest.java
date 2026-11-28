package com.rebuild.phoebe.web;

import com.rebuild.phoebe.domain.common.utils.JsonUtils;
import com.rebuild.phoebe.domain.config.AuditProperties;
import com.rebuild.phoebe.domain.dto.QaRequest;
import com.rebuild.phoebe.domain.dto.UnitRequest;
import com.rebuild.phoebe.domain.entity.AuditResult;
import com.rebuild.phoebe.domain.entity.AuditTask;
import com.rebuild.phoebe.domain.entity.QuestionAnswer;
import com.rebuild.phoebe.domain.enums.AuditMode;
import com.rebuild.phoebe.domain.enums.AuditStatus;
import com.rebuild.phoebe.domain.enums.AuditTargetType;
import com.rebuild.phoebe.domain.enums.AuditWritebackMode;
import com.rebuild.phoebe.domain.repository.AuditResultRepository;
import com.rebuild.phoebe.domain.repository.AuditTaskRepository;
import com.rebuild.phoebe.domain.service.AuditService;
import com.rebuild.phoebe.domain.service.QaService;
import com.rebuild.phoebe.domain.service.UnitService;
import com.rebuild.phoebe.domain.service.audit.AuditResultNotifyService;
import com.rebuild.phoebe.web.task.TaskRunService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 审核结果回写（TASK 模式，对齐原项目）：审核只产出结果，auditNotifyTask 按物料取最新结果回写；
 * 人审理由优先于机审理由；巡审结果只在 PATROL 模式下处理。
 */
@SpringBootTest
@Transactional
class AuditWritebackTest extends TestSupport {
    static final String ANSWER = QaServiceTest.ANSWER;

    @Autowired AuditProperties auditProperties;
    @Autowired AuditService auditService;
    @Autowired AuditTaskRepository auditTaskRepository;
    @Autowired AuditResultRepository auditResultRepository;
    @Autowired QaService qaService;
    @Autowired UnitService unitService;
    @Autowired TaskRunService taskRunService;

    @BeforeEach
    void taskMode() {
        auditProperties.setWritebackMode(AuditWritebackMode.TASK);
    }

    @AfterEach
    void syncMode() {
        auditProperties.setWritebackMode(AuditWritebackMode.SYNC);
    }

    private QuestionAnswer newQa(String question, String answer) {
        asAdvertiser(1);
        UnitRequest ur = new UnitRequest();
        ur.setName("回写单元" + System.nanoTime());
        ur.setBid(new BigDecimal("1.00"));
        Long unitId = unitService.create(1L, ur).getId();
        QaRequest r = new QaRequest();
        r.setQuestion(question);
        r.setAnswer(answer);
        return qaService.create(unitId, r);
    }

    private AuditTask pendingTaskOf(Long qaId) {
        return auditTaskRepository.findByTargetTypeAndTargetIdAndStatus(AuditTargetType.QA, qaId, AuditStatus.PENDING).get(0);
    }

    private List<AuditResult> resultsOf(Long qaId) {
        return auditResultRepository.findAll().stream()
                .filter(r -> r.getMaterialType() == AuditTargetType.QA && r.getMaterialId().equals(qaId)).toList();
    }

    @Test
    void approvalIsWrittenBackOnlyByTask() {
        QuestionAnswer qa = newQa("眼霜回写测试应该怎么选？", ANSWER);
        asAuditor();
        auditService.approve(pendingTaskOf(qa.getId()).getId(), null);
        assertThat(qaService.get(qa.getId()).getAuditStatus()).isEqualTo(AuditStatus.PENDING); // 还没回写
        assertThat(resultsOf(qa.getId())).singleElement().satisfies(r -> {
            assertThat(r.getStatus()).isEqualTo(AuditStatus.APPROVED);
            assertThat(r.getCompleted()).isZero();
        });

        taskRunService.run("auditNotifyTask", new String[0]);
        assertThat(qaService.get(qa.getId()).getAuditStatus()).isEqualTo(AuditStatus.APPROVED);
        assertThat(resultsOf(qa.getId())).allMatch(r -> r.getCompleted() == 1 && r.getCompletedAt() != null);
    }

    @Test
    void newestResultWinsAndAllAreCompleted() {
        QuestionAnswer qa = newQa("眼霜多结果测试怎么选？", ANSWER);
        asAuditor();
        auditService.reject(pendingTaskOf(qa.getId()).getId(), "人审：答案与问题无关");
        // 客户修改后重新送审，再次审核通过
        asAdvertiser(1);
        QaRequest r = new QaRequest();
        r.setQuestion(qa.getQuestion());
        r.setAnswer(ANSWER + "补充说明。");
        qaService.update(qa.getId(), r);
        asAuditor();
        auditService.approve(pendingTaskOf(qa.getId()).getId(), null);
        assertThat(resultsOf(qa.getId())).hasSize(2);

        taskRunService.run("auditNotifyTask", new String[0]);
        assertThat(qaService.get(qa.getId()).getAuditStatus()).isEqualTo(AuditStatus.APPROVED);
        assertThat(resultsOf(qa.getId())).allMatch(x -> x.getCompleted() == 1);
    }

    @Test
    void machineRejectionUsesMachineReason() {
        QuestionAnswer qa = newQa("眼霜机审测试怎么选？", ANSWER + "这是最好的选择。");
        AuditResult result = resultsOf(qa.getId()).get(0);
        assertThat(result.getManualReasons()).isNull();
        assertThat(result.getMachineReasons()).contains("最好的");
        taskRunService.run("auditNotifyTask", new String[0]);
        QuestionAnswer after = qaService.get(qa.getId());
        assertThat(after.getAuditStatus()).isEqualTo(AuditStatus.REJECTED);
        assertThat(after.getRejectReason()).isEqualTo("含违禁词：最好的");
    }

    @Test
    void manualReasonHasPriority() {
        AuditResult r = new AuditResult();
        r.setManualReasons(JsonUtils.toJson(List.of("人审：图片与产品不符")));
        r.setMachineReasons(JsonUtils.toJson(List.of("机审：疑似夸大", "机审：含联系方式")));
        assertThat(AuditResultNotifyService.buildReason(r)).isEqualTo("人审：图片与产品不符");
        r.setManualReasons(null);
        assertThat(AuditResultNotifyService.buildReason(r)).isEqualTo("机审：疑似夸大；机审：含联系方式");
    }

    @Test
    void patrolResultsOnlyProcessedInPatrolMode() {
        QuestionAnswer qa = newQa("眼霜巡审测试怎么选？", ANSWER);
        asAuditor();
        AuditTask approved = auditService.approve(pendingTaskOf(qa.getId()).getId(), null);
        taskRunService.run("auditNotifyTask", new String[0]);
        assertThat(qaService.get(qa.getId()).getAuditStatus()).isEqualTo(AuditStatus.APPROVED);

        AuditTask patrol = auditService.patrolReject(approved.getId(), "巡审：落地页夸大宣传");
        assertThat(patrol.getAuditMode()).isEqualTo(AuditMode.PATROL);
        taskRunService.run("auditNotifyTask", new String[0]); // 增量模式不处理巡审
        assertThat(qaService.get(qa.getId()).getAuditStatus()).isEqualTo(AuditStatus.APPROVED);

        taskRunService.run("auditNotifyTask", new String[]{"PATROL"});
        QuestionAnswer after = qaService.get(qa.getId());
        assertThat(after.getAuditStatus()).isEqualTo(AuditStatus.REJECTED);
        assertThat(after.getRejectReason()).isEqualTo("巡审：落地页夸大宣传");
    }
}
