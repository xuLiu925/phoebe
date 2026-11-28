package com.rebuild.phoebe.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.DynamicUpdate;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 定时任务执行记录。 */
@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "pb_task_log")
@DynamicInsert
@DynamicUpdate
public class TaskLog extends BaseEntity {
    private String taskName;
    private String args;
    private String status;
    private String message;
    private java.time.LocalDateTime startedAt;
    private java.time.LocalDateTime finishedAt;
}
