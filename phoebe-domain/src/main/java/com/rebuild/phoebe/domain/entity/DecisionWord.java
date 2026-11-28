package com.rebuild.phoebe.domain.entity;

import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.rebuild.phoebe.domain.enums.DecisionWordType;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 决策词（华表关键词黑名单）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("pb_decision_word")
public class DecisionWord extends BaseEntity {
    private String word;
    private DecisionWordType type;
    private String remark;
    @TableLogic
    private Integer deleted;
}
