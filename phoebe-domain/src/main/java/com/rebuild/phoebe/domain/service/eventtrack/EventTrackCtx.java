package com.rebuild.phoebe.domain.service.eventtrack;

import lombok.Builder;
import lombok.Data;

/**
 * 埋点上下文（对应原项目各类 EventTrackCtx）。
 * productLine 固定为知识营销 ZSYX；eventType 区分物料（ZSYX_IDEA 问答 / ZSYX_CPT CPT）；
 * eventStage 区分环节（PREPROCESS 预处理 / LOCK_DATE_RANGES 锁定时段 等）；detail 为任意明细，存 JSON。
 */
@Data
@Builder
public class EventTrackCtx {
    public static final String PRODUCT_LINE_ZSYX = "ZSYX";
    public static final String TYPE_IDEA = "ZSYX_IDEA";
    public static final String TYPE_CPT = "ZSYX_CPT";
    public static final String STAGE_PREPROCESS = "PREPROCESS";
    public static final String STAGE_LOCK_DATE_RANGES = "LOCK_DATE_RANGES";

    @Builder.Default
    private String productLine = PRODUCT_LINE_ZSYX;
    private String eventType;
    private String eventStage;
    private Long aderId;
    private Long bizId;
    private Object detail;
}
