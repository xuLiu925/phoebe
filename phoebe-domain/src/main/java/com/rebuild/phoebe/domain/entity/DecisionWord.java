package com.rebuild.phoebe.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.DynamicUpdate;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import com.rebuild.phoebe.domain.enums.DecisionWordType;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 决策词（华表关键词黑名单）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "pb_decision_word")
@DynamicInsert
@DynamicUpdate
@SQLDelete(sql = "UPDATE pb_decision_word SET deleted = 1 WHERE id = ? AND version = ?")
@SQLRestriction("deleted = 0")
public class DecisionWord extends BaseEntity {
    private String word;
    @Enumerated(EnumType.STRING)
    private DecisionWordType type;
    private String remark;
    /** 逻辑删除标记：0 正常，1 已删除（删除走 @SQLDelete，查询由 @SQLRestriction 过滤）。 */
    private Integer deleted = 0;
}
