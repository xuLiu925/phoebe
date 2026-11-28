package com.rebuild.phoebe.domain.entity;

import com.rebuild.phoebe.domain.enums.AuditMode;
import com.rebuild.phoebe.domain.enums.AuditStatus;
import com.rebuild.phoebe.domain.enums.AuditTargetType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.DynamicUpdate;

import java.time.LocalDateTime;

/**
 * 审核结果（模拟外部审核系统的产出）。
 * <p>
 * 审核员或机器审核每做出一次结论就产出一条记录；auditNotifyTask 扫描未完成（completed=0）的记录，
 * 按物料取最新一条回写到物料并通知业务，处理成功后把该物料的所有记录标记为已完成。
 * 理由分人审理由与机审理由（JSON 数组），回写时人审理由优先。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "pb_audit_result")
@DynamicInsert
@DynamicUpdate
public class AuditResult extends BaseEntity {
    private Long auditTaskId;
    private Long accountId;
    @Enumerated(EnumType.STRING)
    private AuditTargetType materialType;
    /** QA/创意 id；中间页为版本 id。 */
    private Long materialId;
    @Enumerated(EnumType.STRING)
    private AuditStatus status;
    @Enumerated(EnumType.STRING)
    private AuditMode auditMode;
    /** 人审理由 JSON 数组。 */
    private String manualReasons;
    /** 机审理由 JSON 数组。 */
    private String machineReasons;
    private Long auditorId;
    private Integer completed = 0;
    private LocalDateTime completedAt;
}
