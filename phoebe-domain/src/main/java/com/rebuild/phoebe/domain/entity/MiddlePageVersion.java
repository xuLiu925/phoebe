package com.rebuild.phoebe.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.DynamicUpdate;
import jakarta.persistence.Convert;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import com.rebuild.phoebe.domain.entity.support.PageContentJsonConverter;
import com.rebuild.phoebe.domain.enums.AuditStatus;
import com.rebuild.phoebe.domain.enums.PcStyle;
import com.rebuild.phoebe.domain.middlepage.PageContent;
import java.time.LocalDateTime;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 中间页版本。修改已启用中间页时，新版审核通过前展示旧版 [P:A]。 */
@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "pb_middle_page_version")
@DynamicInsert
@DynamicUpdate
public class MiddlePageVersion extends BaseEntity {
    private Long pageId;
    private Integer versionNo;
    @Enumerated(EnumType.STRING)
    private PcStyle pcStyle;
    @Convert(converter = PageContentJsonConverter.class)
    private PageContent pcContent;
    @Convert(converter = PageContentJsonConverter.class)
    private PageContent mobileContent;
    @Enumerated(EnumType.STRING)
    private AuditStatus auditStatus;
    private String rejectReason;
    private LocalDateTime submittedAt;
    private LocalDateTime auditedAt;
}
