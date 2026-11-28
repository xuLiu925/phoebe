package com.rebuild.phoebe.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.DynamicUpdate;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import com.rebuild.phoebe.domain.enums.WhiteListType;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 名单项：type + value（账户 id 或词）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "pb_white_list")
@DynamicInsert
@DynamicUpdate
@SQLDelete(sql = "UPDATE pb_white_list SET deleted = 1 WHERE id = ? AND version = ?")
@SQLRestriction("deleted = 0")
public class WhiteListItem extends BaseEntity {
    @Enumerated(EnumType.STRING)
    private WhiteListType type;
    private String itemValue;
    private String remark;
    /** 逻辑删除标记：0 正常，1 已删除（删除走 @SQLDelete，查询由 @SQLRestriction 过滤）。 */
    private Integer deleted = 0;
}
