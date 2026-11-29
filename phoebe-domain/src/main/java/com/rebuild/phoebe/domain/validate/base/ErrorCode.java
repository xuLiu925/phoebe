package com.rebuild.phoebe.domain.validate.base;

import lombok.Getter;

/**
 * 物料校验错误码。
 * <p>
 * 编排方式对齐原项目 validate 模块：每个错误码带一个面向广告主的提示文案，
 * 过滤器只返回错误码，不直接抛异常。错误码数值为重建版自定义 [U]。
 */
@Getter
public enum ErrorCode {
    PARAM_ERROR(4000, "参数错误"),

    // ---------------- 计划 ----------------
    PLAN_TOO_MANY(4001, "计划数量已达上限"),

    // ---------------- 问答（创意） ----------------
    IDEA_TITLE_LENGTH_ERROR(4101, "问题长度不符合要求"),
    IDEA_ANSWER_LENGTH_ERROR(4102, "答案长度不符合要求"),
    IDEA_TITLE_EXCLAM_ERROR(4103, "问题中感叹号不能超过2个"),
    IDEA_ANSWER_DOUBLE_EXCLAM_ERROR(4104, "不能包含2个及以上连续标点符号"),
    IDEA_ANSWER_URL_ERROR(4105, "答案中包含不允许的HTML标签或链接"),
    IDEA_TITLE_DUPLICAT_ERROR(4106, "该单元下已存在相同问题"),
    IDEA_TOO_MANY(4107, "单元下问答数量已达上限"),
    IDEA_WISE_BID_CHECK_FAIL(4108, "出价乘以移动出价比例后超出出价范围"),
    IDEA_BID_RANGE_ERROR(4109, "出价超出范围"),

    // ---------------- CPT ----------------
    CPT_IDEA_TITLE_LENGTH(4201, "包断词长度不足"),
    CPT_IDEA_TITLE_DUPLICATE(4202, "所选日期内该词已被包断（同一个词同一天只卖给一家）"),
    CPT_IDEA_TITLE_DUPLICATE_PARTIAL(4203, "所选日期内部分日期该词已被包断"),
    CPT_IDEA_CANNOT_UPDATE_AFTER_COMPLETED(4204, "投放已结束，不能再修改"),
    CPT_IDEA_COUNT_EXCEED(4205, "CPT 问题数已达订单上限"),
    CPT_ORDER_OFFLINE(4206, "CPT 订单已下线"),
    CPT_IDEA_ILLEGAL_CHAR(4207, "包断词包含无法识别的字符"),
    CPT_QUESTION_HUABIAO_USER_ID_BLOCKED(4211, "账户在华表黑名单中，不能购买 CPT"),
    CPT_QUESTION_CONFLICT_HUABIAO_BLACK_LIST(4212, "包断词命中华表关键词黑名单"),
    CPT_QUESTION_CONFLICT_HUABIAO_BLACK_LIST_LIKE(4213, "包断词命中华表关键词黑名单（模糊匹配）"),
    CPT_QUESTION_CONFLICT_HUABIAO(4214, "所选日期内该词已被品专华表买断"),
    CPT_QUESTION_CONFLICT_HUABIAO_PARTIAL(4215, "包断词与品专华表买词部分时段冲突");

    private final int code;
    private final String msg;

    ErrorCode(int code, String msg) {
        this.code = code;
        this.msg = msg;
    }
}
