package com.rebuild.phoebe.domain.entity;

import com.rebuild.phoebe.common.Evidence;
import com.rebuild.phoebe.common.EvidenceLevel;
import com.rebuild.phoebe.domain.enums.CptOrderStatus;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.DynamicUpdate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * CPT 订单（对应原项目 CptOrder）：询价单确认后生成，决定 CPT 计划的上下线日期和可建问题数。
 * 重建版里 {@link CptOrder} 表示“问题 + 包断词 + 日期段”的排期（对应原项目投放排期与锁定时段），
 * 两者通过 {@code CptOrder.salesOrderId} 关联。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "pb_cpt_sales_order")
@DynamicInsert
@DynamicUpdate
@Evidence(level = EvidenceLevel.CONFIRMED, note = "订单状态 WAIT_ONLINE/ONLINE/OFFLINE、投放日期、问题数上限=每份问题数×份数为已确认；退款金额计算为推测")
public class CptSalesOrder extends BaseEntity {
    private Long accountId;
    private Long askOrderId;
    private LocalDate effectDate;
    private LocalDate expireDate;
    private Integer copies;
    /** 可建问题数上限 = 每份问题数 × 份数。 */
    private Integer ideaLimit;
    private BigDecimal amount;
    private BigDecimal refundAmount;
    @Enumerated(EnumType.STRING)
    private CptOrderStatus status;
    private LocalDateTime offlineAt;

    /** 绑定的 CPT 计划（非表字段）。 */
    @Transient
    private Long planId;
    @Transient
    private String planName;
    /** 已建问题数（非表字段）。 */
    @Transient
    private Long ideaCount;
    @Transient
    private String packageName;
}
