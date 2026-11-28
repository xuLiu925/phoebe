package com.rebuild.phoebe.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 企业知识 [P:A]。 */
@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "pb_enterprise_knowledge")
@DynamicInsert
@DynamicUpdate
@SQLDelete(sql = "UPDATE pb_enterprise_knowledge SET deleted = 1 WHERE id = ? AND version = ?")
@SQLRestriction("deleted = 0")
public class EnterpriseKnowledge extends BaseEntity {
    private Long accountId;
    private String title;
    private String content;
    /** 逻辑删除标记：0 正常，1 已删除（删除走 @SQLDelete，查询由 @SQLRestriction 过滤）。 */
    private Integer deleted = 0;
}
