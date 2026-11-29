package com.rebuild.phoebe.domain.validate.dto;

import com.rebuild.phoebe.domain.enums.PlanType;
import lombok.Data;

/** 计划校验对象（对应原项目 CpcPlanBizObject）。 */
@Data
public class PlanBizObject {
    private Long id;
    private Long accountId;
    private PlanType planType;
    private String name;
}
