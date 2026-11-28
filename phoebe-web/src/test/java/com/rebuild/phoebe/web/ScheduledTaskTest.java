package com.rebuild.phoebe.web;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rebuild.phoebe.domain.common.utils.JsonUtils;
import com.rebuild.phoebe.domain.dto.QaAttachInfo;
import com.rebuild.phoebe.domain.entity.Alert;
import com.rebuild.phoebe.domain.entity.HuabiaoOccupation;
import com.rebuild.phoebe.domain.entity.MailLog;
import com.rebuild.phoebe.domain.entity.TaskLog;
import com.rebuild.phoebe.domain.enums.WhiteListType;
import com.rebuild.phoebe.domain.mapper.AlertMapper;
import com.rebuild.phoebe.domain.mapper.HuabiaoOccupationMapper;
import com.rebuild.phoebe.domain.mapper.MailLogMapper;
import com.rebuild.phoebe.domain.mapper.QuestionAnswerMapper;
import com.rebuild.phoebe.domain.mapper.TaskLogMapper;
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
    @Autowired HuabiaoOccupationMapper occupationMapper;
    @Autowired WhiteListService whiteListService;
    @Autowired MailLogMapper mailLogMapper;
    @Autowired TaskLogMapper taskLogMapper;
    @Autowired AlertMapper alertMapper;
    @Autowired QuestionAnswerMapper qaMapper;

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
        occupationMapper.insert(o);

        long before = mailLogMapper.selectCount(null);
        TaskLog log = taskRunService.run("checkHuabiaoBlacklistForCptOrdersTask", new String[0]);
        assertThat(log.getStatus()).isEqualTo("SUCCESS");
        List<MailLog> mails = mailLogMapper.selectList(new LambdaQueryWrapper<MailLog>().orderByDesc(MailLog::getId));
        assertThat(mails.size() - before).isEqualTo(2); // 两个账户各一封
        assertThat(mails).allMatch(m -> m.getTitle().equals(CheckHuabiaoBlacklistForCptOrdersTask.EMAIL_TITLE));
        String all = mails.get(0).getContent() + mails.get(1).getContent();
        assertThat(all).contains("华表黑名单").contains("与品专华表买词冲突").contains(today.plusDays(1) + "~" + today.plusDays(1));
    }

    @Test
    void updateQaQualityTaskFillsMissingQuality() {
        assertThat(qaMapper.selectById(1L).getAttachInfo()).isNull();
        taskRunService.run("updateQaQualityTask", new String[]{"{\"qaIds\":[1,2]}"});
        QaAttachInfo info = JsonUtils.fromJson(qaMapper.selectById(1L).getAttachInfo(), QaAttachInfo.class);
        assertThat(info.getQuality()).isBetween(1, 5);
        assertThat(info.getQualityReason()).isNotNull();
    }

    @Test
    void failedTaskIsLoggedAndAlerted() {
        assertThatThrownBy(() -> taskRunService.run("updateQaQualityTask", new String[]{"{bad json"}))
                .isInstanceOf(IllegalArgumentException.class);
        TaskLog last = taskLogMapper.selectList(new LambdaQueryWrapper<TaskLog>().orderByDesc(TaskLog::getId)).get(0);
        assertThat(last.getStatus()).isEqualTo("FAIL");
        assertThat(last.getFinishedAt()).isNotNull();
        Alert alert = alertMapper.selectList(new LambdaQueryWrapper<Alert>().orderByDesc(Alert::getId)).get(0);
        assertThat(alert.getAlertType()).isEqualTo("TASK");
        assertThat(alert.getContent()).contains("[crontab][updateQaQualityTask] fail");
        assertThatThrownBy(() -> taskRunService.run("noSuchTask", new String[0])).hasMessageContaining("不存在");
    }
}
