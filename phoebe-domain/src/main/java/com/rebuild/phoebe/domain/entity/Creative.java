package com.rebuild.phoebe.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.DynamicUpdate;
import jakarta.persistence.Transient;
import jakarta.persistence.Convert;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import com.rebuild.phoebe.domain.entity.support.StringListJsonConverter;
import com.rebuild.phoebe.domain.enums.AuditStatus;
import com.rebuild.phoebe.domain.enums.RunStatus;
import java.util.List;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 高级创意：企业产品图片 + 企业产品描述，适用于华表位 [P:A]。与 Phoebe“创意模块”对应关系 [I]；与问答为可选多对多关联。 */
@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "pb_creative")
@DynamicInsert
@DynamicUpdate
@SQLDelete(sql = "UPDATE pb_creative SET deleted = 1 WHERE id = ? AND version = ?")
@SQLRestriction("deleted = 0")
public class Creative extends BaseEntity {
    private Long accountId;
    private Long planId;
    private Long unitId;
    private String title;
    private String description;
    @Convert(converter = StringListJsonConverter.class)
    private List<String> imageUrls;
    private String targetUrl;
    @Enumerated(EnumType.STRING)
    private AuditStatus auditStatus;
    @Enumerated(EnumType.STRING)
    private RunStatus status;
    private String rejectReason;
    private Integer auditVersion;
    /** 逻辑删除标记：0 正常，1 已删除（删除走 @SQLDelete，查询由 @SQLRestriction 过滤）。 */
    private Integer deleted = 0;
    /** 关联问答 id（非表字段）。 */
    @Transient
    private List<Long> qaIds;
}
