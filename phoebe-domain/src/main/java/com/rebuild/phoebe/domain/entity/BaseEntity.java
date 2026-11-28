package com.rebuild.phoebe.domain.entity;

import com.rebuild.phoebe.domain.entity.support.EntityAuditListener;
import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Version;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 业务实体基类（JPA）。
 * <ul>
 *   <li>主键：数据库自增（IDENTITY）</li>
 *   <li>createdAt / updatedAt：由 {@link EntityAuditListener} 在插入、更新前自动填写</li>
 *   <li>version：乐观锁，每次更新 +1，更新时版本不一致抛 OptimisticLockException</li>
 *   <li>creator / updater：取当前请求的 UserContext 用户名，无上下文时为 system</li>
 * </ul>
 * 子类统一加 {@code @DynamicInsert}：插入时跳过 null 字段，由数据库默认值兜底（与 schema.sql 的 DEFAULT 一致）；
 * {@code @DynamicUpdate}：只更新变化的列。
 */
@Data
@MappedSuperclass
@EntityListeners(EntityAuditListener.class)
public abstract class BaseEntity implements EntityAuditListener.CreatedAtAware {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(updatable = false)
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @Version
    private int version;
    @Column(updatable = false)
    private String creator;
    private String updater;
}
