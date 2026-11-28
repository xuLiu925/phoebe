package com.rebuild.phoebe.domain.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 问答附加信息（存 pb_question_answer.attach_info，对应原项目 CpcIdeaAttachInfo）。
 */
@Data
public class QaAttachInfo {
    /** 质量分 1~5；为空表示还没算过。 */
    private Integer quality;
    private String qualityReason;
    private LocalDateTime qualityTime;
}
