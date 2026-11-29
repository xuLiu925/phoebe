package com.rebuild.phoebe.domain.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 复制 / 转移问答的结果（对应原项目 BatchIdeaUploadResponse）。 */
@Data
public class QaCopyResult {
    /** 复制到的目标单元（目标计划下的第一个单元）。 */
    private Long unitId;
    private int successNumber;
    private int failNumber;
    /** 被跳过的问答（已经复制过的）。 */
    private int skippedNumber;
    private List<Failed> fail = new ArrayList<>();
    /** 原问答 id → 新问答 id。 */
    private Map<Long, Long> successQaIds = new LinkedHashMap<>();

    @Data
    @AllArgsConstructor
    public static class Failed {
        private Long copyFromQaId;
        private String question;
        private String reason;
    }
}
