package com.rebuild.phoebe.domain.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 告警记录。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("pb_alert")
public class Alert extends BaseEntity {
    private String alertType;
    @TableField("alert_level")
    private String level;
    private String content;
}
