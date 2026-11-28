package com.rebuild.phoebe.domain.validate.dto;

import com.rebuild.phoebe.domain.enums.QaSource;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 问答校验对象（对应原项目 IdeaBizObject / CpcIdeaBizObject）。
 * 新建时 id 为空；编辑时带 id，过滤器据此排除自身（如重复校验）。
 */
@Data
public class QaBizObject {
    private Long id;
    private Long accountId;
    private Long planId;
    private Long unitId;
    private String question;
    private String answer;
    private BigDecimal bid;
    private QaSource source = QaSource.MANUAL;
    /** 编辑时的原问题，用于判断问题是否变更。 */
    private String oldQuestion;
}
