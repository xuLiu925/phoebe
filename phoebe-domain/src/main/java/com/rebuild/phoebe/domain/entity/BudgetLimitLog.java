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
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** 预算达限记录 [P:A 截图]：计划当日消费达到日预算时记录一条。 */
@Data
@Entity
@Table(name = "pb_budget_limit_log")
@DynamicInsert
@DynamicUpdate
@EntityListeners(EntityAuditListener.class)
public class BudgetLimitLog implements EntityAuditListener.CreatedAtAware {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long accountId;
    private Long planId;
    private String planName;
    private BigDecimal budget;
    private BigDecimal cost;
    private LocalDate limitDate;
    @Column(updatable = false)
    private LocalDateTime createdAt;
}
