package com.rebuild.phoebe.domain.enums;

/**
 * 审核结果回写方式。
 * SYNC：审核结果产出后立即回写物料（演示用，默认）；
 * TASK：与原项目一致，审核系统只产出结果，由定时任务 auditNotifyTask 批量回写并通知。
 */
public enum AuditWritebackMode {
    SYNC, TASK
}
