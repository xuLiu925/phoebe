package com.rebuild.phoebe.web.task;

import com.rebuild.phoebe.common.BizException;
import com.rebuild.phoebe.domain.entity.TaskLog;
import com.rebuild.phoebe.domain.repository.TaskLogRepository;
import com.rebuild.phoebe.domain.service.hialert.HiAlertType;
import com.rebuild.phoebe.domain.service.hialert.PhoebeWarningAlertHelper;
import com.rebuild.phoebe.domain.service.hialert.WarningLevel;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/** 执行定时任务并记录 pb_task_log；失败发告警。 */
@Slf4j
@Service
public class TaskRunService {
    @Autowired
    private Map<String, ScheduledTask> tasks;
    @Autowired
    private TaskLogRepository taskLogRepository;
    @Autowired
    private PhoebeWarningAlertHelper warningAlertHelper;

    public Map<String, String> listTasks() {
        Map<String, String> result = new LinkedHashMap<>();
        new TreeMap<>(tasks).forEach((name, task) -> result.put(name, task.description()));
        return result;
    }

    public TaskLog run(String taskName, String[] args) {
        ScheduledTask task = tasks.get(taskName);
        if (task == null) {
            throw BizException.notFound("定时任务 " + taskName);
        }
        TaskLog taskLog = new TaskLog();
        taskLog.setTaskName(taskName);
        taskLog.setArgs(StringUtils.abbreviate(String.join(" ", args), 1024));
        taskLog.setStatus("RUNNING");
        taskLog.setStartedAt(LocalDateTime.now());
        taskLogRepository.save(taskLog);
        log.info("start executing task: {}, args: {}", taskName, Arrays.toString(args));
        try {
            task.execute(args);
            taskLog.setStatus("SUCCESS");
            return taskLog;
        } catch (Exception e) {
            log.error("task {} failed", taskName, e);
            taskLog.setStatus("FAIL");
            taskLog.setMessage(StringUtils.abbreviate(String.valueOf(e.getMessage()), 2000));
            warningAlertHelper.send(HiAlertType.TASK, WarningLevel.SERIOUS,
                    String.format("[crontab][%s] fail: %s", taskName, e.getMessage()));
            throw e;
        } finally {
            taskLog.setFinishedAt(LocalDateTime.now());
            taskLogRepository.save(taskLog);
            log.info("task {} finished, status: {}", taskName, taskLog.getStatus());
        }
    }
}
