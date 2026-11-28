package com.rebuild.phoebe.domain.enums;

/**
 * 计划类型（对齐原项目 CPC / CPM / CPT 三种计划）。
 * CPC 参与按点击竞价；CPM 按千次展现计费，最低出价不同；CPT 只通过 CPT 订单展现，不参与 CPC 竞价。
 */
public enum PlanType {
    CPC, CPM, CPT
}
