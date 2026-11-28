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

/** 推广单元。字段 [P:A]：名称、出价、订阅词。 */
@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "pb_unit")
@DynamicInsert
@DynamicUpdate
@SQLDelete(sql = "UPDATE pb_unit SET deleted = 1 WHERE id = ? AND version = ?")
@SQLRestriction("deleted = 0")
public class Unit extends BaseEntity {
    private Long accountId;
    private Long planId;
    private String name;
    /** 单元出价，即问答默认出价 [P:A]。 */
    private BigDecimal bid;
    @Enumerated(EnumType.STRING)
    private RunStatus status;
    /** 逻辑删除标记：0 正常，1 已删除（删除走 @SQLDelete，查询由 @SQLRestriction 过滤）。 */
    private Integer deleted = 0;
}
