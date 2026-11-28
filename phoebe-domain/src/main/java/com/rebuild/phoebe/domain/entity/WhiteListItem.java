package com.rebuild.phoebe.domain.entity;

import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.rebuild.phoebe.domain.enums.WhiteListType;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 名单项：type + value（账户 id 或词）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("pb_white_list")
public class WhiteListItem extends BaseEntity {
    private WhiteListType type;
    private String itemValue;
    private String remark;
    @TableLogic
    private Integer deleted;
}
