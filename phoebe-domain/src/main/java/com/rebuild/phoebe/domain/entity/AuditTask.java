package com.rebuild.phoebe.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.DynamicUpdate;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import com.rebuild.phoebe.domain.enums.AuditStatus;
import com.rebuild.phoebe.domain.enums.AuditTargetType;
import java.time.LocalDateTime;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 审核任务（快照式）。审核存在 [P:B]，结构 [U]。 */
@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "pb_audit_task")
@DynamicInsert
@DynamicUpdate
public class AuditTask extends BaseEntity {
    private Long accountId;
    @Enumerated(EnumType.STRING)
    private AuditTargetType targetType;
    /** QA/创意 id；中间页为版本 id。 */
    private Long targetId;
    private Integer targetVersion;
    private String title;
    private String snapshot;
    @Enumerated(EnumType.STRING)
    private AuditStatus status;
    private String reason;
    private String preCheckResult;
    private Long auditorId;
    /** 审核渠道：增量 / 巡审。 */
    @Enumerated(EnumType.STRING)
    private com.rebuild.phoebe.domain.enums.AuditMode auditMode;
    private LocalDateTime auditedAt;
}
