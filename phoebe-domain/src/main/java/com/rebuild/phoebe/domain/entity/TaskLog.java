package com.rebuild.phoebe.domain.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 定时任务执行记录。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("pb_task_log")
public class TaskLog extends BaseEntity {
    private String taskName;
    private String args;
    private String status;
    private String message;
    private java.time.LocalDateTime startedAt;
    private java.time.LocalDateTime finishedAt;
}
