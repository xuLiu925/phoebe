package com.rebuild.phoebe.domain.entity;

import com.rebuild.phoebe.common.Evidence;
import com.rebuild.phoebe.common.EvidenceLevel;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.DynamicUpdate;

import java.math.BigDecimal;

/**
 * CPM 计费累计（每个问答一行）：每次展现计费 = 千次展现价 / 1000，不足 0.01 元的部分先累计，
 * 满 0.01 元再从余额扣除并计入日报消费 [I]。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "pb_cpm_accrual")
@DynamicInsert
@DynamicUpdate
@Evidence(level = EvidenceLevel.INFERRED, note = "原项目 CPM 扣费方式未见代码，按千次展现计费的通用做法实现")
public class CpmAccrual extends BaseEntity {
    private Long accountId;
    private Long planId;
    private Long qaId;
    /** 累计计费展现数。 */
    private Long impressions;
    /** 未结算金额（不足 0.01 元）。 */
    private BigDecimal pendingAmount;
    /** 已扣费金额。 */
    private BigDecimal settledAmount;
}
