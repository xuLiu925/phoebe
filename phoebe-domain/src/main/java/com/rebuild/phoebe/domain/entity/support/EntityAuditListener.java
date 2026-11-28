package com.rebuild.phoebe.domain.entity.support;

import com.rebuild.phoebe.common.UserContext;
import com.rebuild.phoebe.domain.entity.BaseEntity;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;

import java.time.LocalDateTime;

/**
 * 实体审计字段填充：插入时填 createdAt（为空时）/ updatedAt / creator / updater，更新时刷新 updatedAt / updater。
 * 操作人取 {@link UserContext}，没有上下文（定时任务、启动初始化、模拟器后台流量）时记为 system。
 */
public class EntityAuditListener {

    public static final String SYSTEM = "system";

    /** 只有 createdAt 的日志类实体（展现、点击、操作记录等）。 */
    public interface CreatedAtAware {
        LocalDateTime getCreatedAt();

        void setCreatedAt(LocalDateTime createdAt);
    }

    @PrePersist
    public void prePersist(Object entity) {
        LocalDateTime now = LocalDateTime.now();
        if (entity instanceof CreatedAtAware c && c.getCreatedAt() == null) {
            c.setCreatedAt(now);
        }
        if (entity instanceof BaseEntity b) {
            if (b.getUpdatedAt() == null) {
                b.setUpdatedAt(now);
            }
            String operator = currentOperator();
            if (b.getCreator() == null) {
                b.setCreator(operator);
            }
            b.setUpdater(operator);
        }
    }

    @PreUpdate
    public void preUpdate(Object entity) {
        if (entity instanceof BaseEntity b) {
            b.setUpdatedAt(LocalDateTime.now());
            b.setUpdater(currentOperator());
        }
    }

    public static String currentOperator() {
        UserContext.CurrentUser u = UserContext.get();
        return u == null || u.username() == null ? SYSTEM : u.username();
    }
}
