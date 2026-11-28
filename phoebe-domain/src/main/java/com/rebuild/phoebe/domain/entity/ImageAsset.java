package com.rebuild.phoebe.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 图片素材 [P:A]。 */
@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "pb_image_asset")
@DynamicInsert
@DynamicUpdate
@SQLDelete(sql = "UPDATE pb_image_asset SET deleted = 1 WHERE id = ? AND version = ?")
@SQLRestriction("deleted = 0")
public class ImageAsset extends BaseEntity {
    private Long accountId;
    private String name;
    private String url;
    private Integer width;
    private Integer height;
    private String source;
    private String cropRatio;
    /** 逻辑删除标记：0 正常，1 已删除（删除走 @SQLDelete，查询由 @SQLRestriction 过滤）。 */
    private Integer deleted = 0;
}
