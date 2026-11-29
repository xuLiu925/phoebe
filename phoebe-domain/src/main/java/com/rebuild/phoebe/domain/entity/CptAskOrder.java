package com.rebuild.phoebe.domain.entity;

import com.rebuild.phoebe.common.Evidence;
import com.rebuild.phoebe.common.EvidenceLevel;
import com.rebuild.phoebe.domain.enums.CptAskOrderStatus;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.DynamicUpdate;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * CPT 询价单：销售为广告主录入的售卖意向（套餐、周期、份数、投放日期、销售邮箱）。
 * 广告主确认付款后生成 {@link CptSalesOrder}。字段取自原项目 AskOrder 的用法，表结构为新建实现。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "pb_cpt_ask_order")
@DynamicInsert
@DynamicUpdate
@Evidence(level = EvidenceLevel.CONFIRMED, note = "询价单→订单、销售邮箱、全部订单下线后询价单标记退款为已确认；套餐价格为示例")
public class CptAskOrder extends BaseEntity {
    private Long accountId;
    /** 套餐编码（对应原项目子资源 subResource）。 */
    private String packageCode;
    private String packageName;
    /** 投放周期天数（对应原项目 subResourceOrder.period）。 */
    private Integer periodDays;
    /** 购买份数（copies）。 */
    private Integer copies;
    /** 每份可建问题数（套餐周期的 ideaLimitSize）。 */
    private Integer ideaLimitSize;
    private LocalDate effectDate;
    private LocalDate expireDate;
    /** 每份价格（优惠后）。 */
    private BigDecimal unitPrice;
    /** 套餐原价（每份）。 */
    private BigDecimal originalUnitPrice;
    /** 使用的限时优惠。 */
    private Long promotionId;
    private String promotionTitle;
    private BigDecimal totalPrice;
    /** 销售邮箱：华表冲突巡检邮件抄送。 */
    private String salesEmail;
    private String remark;
    @Enumerated(EnumType.STRING)
    private CptAskOrderStatus status;
}
