package com.rebuild.phoebe.domain.enums;

/**
 * 名单类型。与原项目一致，黑名单也放在“白名单表”里，用类型区分。
 */
public enum WhiteListType {
    /** 华表账户黑名单：账户不能购买 CPT。 */
    HUABIAO_USER_ID_BLACKLIST,
    /** CPT 短词白名单：长度不足的词，在名单内仍可售卖。 */
    CPT_SHORT_KEYWORD_WHITE,
    /** 冲突通知需要额外抄送的重点账户。 */
    CPT_NOTIFY_ACCOUNT_IDS,
    /** CPM 投放白名单：账户在名单内才能新建 CPM 计划（原项目 CPM_WHITE_ACCOUNT）。 */
    CPM_WHITE_ACCOUNT
}
