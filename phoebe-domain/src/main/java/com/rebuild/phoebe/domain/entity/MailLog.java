package com.rebuild.phoebe.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.DynamicUpdate;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 邮件发件箱记录（重建版不连 SMTP）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "pb_mail_log")
@DynamicInsert
@DynamicUpdate
public class MailLog extends BaseEntity {
    private String mailFrom;
    private String mailTo;
    private String title;
    private String content;
}
