package com.rebuild.phoebe.domain.entity;

import com.rebuild.phoebe.common.Evidence;
import com.rebuild.phoebe.common.EvidenceLevel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.DynamicUpdate;

import java.time.LocalDateTime;

/**
 * CPT 限时优惠（对应原项目 table_cpt_promotion）：按子资源（重建版为套餐）配置优惠提示与优惠规则，
 * 有生效 / 失效时间、开关、是否隐藏（不对外披露）、优先级。
 * 优惠配置 JSON 的结构原项目未见 [U]，重建版约定为 {"type":"RATE","value":0.9}（打折）
 * 或 {"type":"MINUS","value":200}（每份立减）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "pb_cpt_promotion")
@DynamicInsert
@DynamicUpdate
@Evidence(level = EvidenceLevel.CONFIRMED, note = "表字段与有效性判断取自原项目；优惠 JSON 结构与优先级方向为推测")
public class CptPromotion extends BaseEntity {
    /** 套餐编码（原项目 sub_resource_id）。 */
    private String packageCode;
    /** 优惠提示信息。 */
    private String title;
    /** 优惠具体配置 JSON。 */
    private String discount;
    private LocalDateTime effectTime;
    private LocalDateTime expireTime;
    /** 是否生效。 */
    private Boolean status;
    /** 隐藏（不对外披露）。 */
    private Boolean hidden;
    /** 优惠优先级（原项目字段名 order），数值越大越优先 [I]。 */
    @Column(name = "promo_order")
    private Integer promoOrder;

    /** 检查有效期、状态：开关打开，生效时间早于失效时间，且当前时间在两者之间。 */
    public boolean isValid(LocalDateTime now) {
        return Boolean.TRUE.equals(status)
                && effectTime != null && expireTime != null
                && effectTime.isBefore(expireTime)
                && effectTime.isBefore(now)
                && expireTime.isAfter(now);
    }
}
