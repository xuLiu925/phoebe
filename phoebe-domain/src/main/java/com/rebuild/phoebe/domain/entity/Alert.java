package com.rebuild.phoebe.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.DynamicUpdate;
import jakarta.persistence.Column;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 告警记录。 */
@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "pb_alert")
@DynamicInsert
@DynamicUpdate
public class Alert extends BaseEntity {
    private String alertType;
    @Column(name = "alert_level")
    private String level;
    private String content;
}
