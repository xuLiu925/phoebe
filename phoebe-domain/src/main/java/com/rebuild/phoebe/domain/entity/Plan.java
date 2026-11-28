package com.rebuild.phoebe.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.DynamicUpdate;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import com.rebuild.phoebe.domain.enums.RunStatus;
import java.math.BigDecimal;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 推广计划。字段 [P:A]：名称、预算(可不限)、移动出价比例、推广地域、移动推广电话。 */
@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "pb_plan")
@DynamicInsert
@DynamicUpdate
@SQLDelete(sql = "UPDATE pb_plan SET deleted = 1 WHERE id = ? AND version = ?")
@SQLRestriction("deleted = 0")
public class Plan extends BaseEntity {
    private Long accountId;
    private String name;
    /** 日预算；null = 不限预算。 */
    private BigDecimal budget;
    private BigDecimal mobileBidRatio;
    /** 逗号分隔省份；空 = 全部地域。 */
    private String regions;
    private String mobilePhone;
    /** 投放时段：168 位 0/1（周一 0 点起每小时一位）；null = 不限时间 [P:A 截图]。 */
    private String schedule;
    /** IP 排除：逗号分隔，支持精确 IP 与 x.x.x.* 段；null = 不限 IP [P:A 截图]。 */
    private String excludedIps;
    @Enumerated(EnumType.STRING)
    private RunStatus status;
    /** 计划类型 CPC / CPM / CPT，创建后不能修改。 */
    @Enumerated(EnumType.STRING)
    private com.rebuild.phoebe.domain.enums.PlanType planType;
    /** 前链状态 VALID / INVALID（物料链路是否完整），由前链刷新事件异步写入。 */
    private String frontStatus;
    /** CPT 计划绑定的询价单与订单；上下线日期取订单投放日期（原项目手动创建 CPT 计划时填充）。 */
    private Long cptAskOrderId;
    private Long cptOrderId;
    private java.time.LocalDate onlineDate;
    private java.time.LocalDate offlineDate;
    private String frontReasons;
    private java.time.LocalDateTime frontRefreshTime;
    /** 逻辑删除标记：0 正常，1 已删除（删除走 @SQLDelete，查询由 @SQLRestriction 过滤）。 */
    private Integer deleted = 0;
}
