package com.rebuild.phoebe.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.DynamicUpdate;
import jakarta.persistence.Id;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import com.rebuild.phoebe.domain.entity.support.EntityAuditListener;
import java.time.LocalDateTime;
import lombok.Data;

/** 历史操作记录 [P:A]。 */
@Data
@Entity
@Table(name = "pb_operation_log")
@DynamicInsert
@DynamicUpdate
@EntityListeners(EntityAuditListener.class)
public class OperationLog implements EntityAuditListener.CreatedAtAware {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long accountId;
    private Long userId;
    private String username;
    private String targetType;
    private Long targetId;
    private String action;
    private String detail;
    @Column(updatable = false)
    private LocalDateTime createdAt;
}
