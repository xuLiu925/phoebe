package com.rebuild.phoebe.domain.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 邮件发件箱记录（重建版不连 SMTP）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("pb_mail_log")
public class MailLog extends BaseEntity {
    private String mailFrom;
    private String mailTo;
    private String title;
    private String content;
}
