package com.rebuild.phoebe.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 中间页：每计划≤2套，同一时间启用1套 [P:A,B]。版本指针设计 [I]。 */
@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "pb_middle_page")
@DynamicInsert
@DynamicUpdate
@SQLDelete(sql = "UPDATE pb_middle_page SET deleted = 1 WHERE id = ? AND version = ?")
@SQLRestriction("deleted = 0")
public class MiddlePage extends BaseEntity {
    private Long accountId;
    private Long planId;
    private String name;
    private Boolean enabled;
    private Long onlineVersionId;
    private Long latestVersionId;
    /** 逻辑删除标记：0 正常，1 已删除（删除走 @SQLDelete，查询由 @SQLRestriction 过滤）。 */
    private Integer deleted = 0;
}
