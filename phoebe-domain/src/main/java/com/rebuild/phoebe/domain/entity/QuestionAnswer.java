package com.rebuild.phoebe.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.DynamicUpdate;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import com.rebuild.phoebe.domain.enums.AuditStatus;
import com.rebuild.phoebe.domain.enums.QaSource;
import com.rebuild.phoebe.domain.enums.RunStatus;
import java.math.BigDecimal;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 问答：问题标题是竞价对象，完整问答对参与竞价展现 [P:A]。 */
@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "pb_question_answer")
@DynamicInsert
@DynamicUpdate
@SQLDelete(sql = "UPDATE pb_question_answer SET deleted = 1 WHERE id = ? AND version = ?")
@SQLRestriction("deleted = 0")
public class QuestionAnswer extends BaseEntity {
    private Long accountId;
    private Long planId;
    private Long unitId;
    private String question;
    private String answer;
    /** 问答出价；null = 使用单元出价 [I]。 */
    private BigDecimal bid;
    @Enumerated(EnumType.STRING)
    private QaSource source;
    @Enumerated(EnumType.STRING)
    private AuditStatus auditStatus;
    @Enumerated(EnumType.STRING)
    private RunStatus status;
    private String rejectReason;
    private Integer auditVersion;
    /** 附加信息 JSON（质量分等），见 QaAttachInfo。 */
    private String attachInfo;
    /** 知识媒体（宝宝知道）上的问题 id，审核通过发布后回填。 */
    private Long qid;
    /** 对外展示的加密问题 id（问题页地址用）。 */
    private String encryptQid;
    /** 逻辑删除标记：0 正常，1 已删除（删除走 @SQLDelete，查询由 @SQLRestriction 过滤）。 */
    private Integer deleted = 0;
}
