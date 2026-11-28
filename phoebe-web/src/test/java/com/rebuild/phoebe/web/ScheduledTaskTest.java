package com.rebuild.phoebe.web;

import org.springframework.data.domain.Sort;
import com.rebuild.phoebe.domain.common.utils.JsonUtils;
import com.rebuild.phoebe.domain.dto.QaAttachInfo;
import com.rebuild.phoebe.domain.entity.Alert;
import com.rebuild.phoebe.domain.entity.HuabiaoOccupation;
import com.rebuild.phoebe.domain.entity.MailLog;
import com.rebuild.phoebe.domain.entity.TaskLog;
import com.rebuild.phoebe.domain.enums.WhiteListType;
import com.rebuild.phoebe.domain.repository.AlertRepository;
import com.rebuild.phoebe.domain.repository.HuabiaoOccupationRepository;
import com.rebuild.phoebe.domain.repository.MailLogRepository;
import com.rebuild.phoebe.domain.repository.QuestionAnswerRepository;
import com.rebuild.phoebe.domain.repository.TaskLogRepository;
import com.rebuild.phoebe.domain.service.whitelist.WhiteListService;
import com.rebuild.phoebe.simulator.cpt.CptService;
import com.rebuild.phoebe.web.task.TaskRunService;
import com.rebuild.phoebe.web.task.cpt.CheckHuabiaoBlacklistForCptOrdersTask;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 定时任务：CPT 华表冲突巡检、问答质量分兜底、任务记录与失败告警。 */
@SpringBootTest
@Transactional
class ScheduledTaskTest extends TestSupport {
    @Autowired TaskRunService taskRunService;
    @Autowired CptService cpt;
    @Autowired HuabiaoOccupationRepository occupationRepository;
    @Autowired WhiteListService whiteListService;
    @Autowired MailLogRepository mailLogRepository;
    @Autowired TaskLogRepository taskLogRepository;
    @Autowired AlertRepository alertRepository;
    @Autowired QuestionAnswerRepository qaRepository;

    private final LocalDate today = LocalDate.now();

    @Test
    void tasksAreRegisteredByBeanName() {
        assertThat(taskRunService.listTasks()).containsKeys("checkHuabiaoBlacklistForCptOrdersTask", "updateQaQualityTask");
    }

    @Test
    void cptConflictCheckSendsMailGroupedByAccount() {
        asAdvertiser(1);
        cpt.create(1L, "眼霜", today, today.plusDays(1));
        asAdvertiser(2);
        cpt.create(6L, "面霜", today, today.plusDays(1));
        // 订单之后才出现的冲突：账户 2 被拉黑；眼霜在明天被品专华表买断
        whiteListService.add(WhiteListType.HUABIAO_USER_ID_BLACKLIST, "2", "测试");
        HuabiaoOccupation o = new HuabiaoOccupation();
        o.setWord("眼霜");
        o.setStartDate(today.plusDays(1));
        o.setEndDate(today.plusDays(1));
        o.setSource("品专");
        occupationRepository.save(o);

        long before = mailLogRepository.count();
        TaskLog log = taskRunService.run("checkHuabiaoBlacklistForCptOrdersTask", new String[0]);
        assertThat(log.getStatus()).isEqualTo("SUCCESS");
        List<MailLog> mails = mailLogRepository.findAll(Sort.by(Sort.Direction.DESC, "id"));
        assertThat(mails.size() - before).isEqualTo(2); // 两个账户各一封
        assertThat(mails).allMatch(m -> m.getTitle().equals(CheckHuabiaoBlacklistForCptOrdersTask.EMAIL_TITLE));
        String all = mails.get(0).getContent() + mails.get(1).getContent();
        assertThat(all).contains("华表黑名单").contains("与品专华表买词冲突").contains(today.plusDays(1) + "~" + today.plusDays(1));
    }

    @Test
    void updateQaQualityTaskFillsMissingQuality() {
        assertThat(qaRepository.findById(1L).orElseThrow().getAttachInfo()).isNull();
        taskRunService.run("updateQaQualityTask", new String[]{"{\"qaIds\":[1,2]}"});
        QaAttachInfo info = JsonUtils.fromJson(qaRepository.findById(1L).orElseThrow().getAttachInfo(), QaAttachInfo.class);
        assertThat(info.getQuality()).isBetween(1, 5);
        assertThat(info.getQualityReason()).isNotNull();
    }

    @Test
    void failedTaskIsLoggedAndAlerted() {
        assertThatThrownBy(() -> taskRunService.run("updateQaQualityTask", new String[]{"{bad json"}))
                .isInstanceOf(IllegalArgumentException.class);
        TaskLog last = taskLogRepository.findAll(Sort.by(Sort.Direction.DESC, "id")).get(0);
        assertThat(last.getStatus()).isEqualTo("FAIL");
        assertThat(last.getFinishedAt()).isNotNull();
        Alert alert = alertRepository.findAll(Sort.by(Sort.Direction.DESC, "id")).get(0);
        assertThat(alert.getAlertType()).isEqualTo("TASK");
        assertThat(alert.getContent()).contains("[crontab][updateQaQualityTask] fail");
        assertThatThrownBy(() -> taskRunService.run("noSuchTask", new String[0])).hasMessageContaining("不存在");
    }
}
