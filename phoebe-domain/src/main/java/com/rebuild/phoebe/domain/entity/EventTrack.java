package com.rebuild.phoebe.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.DynamicUpdate;

/** 埋点事件（原项目发送到统一埋点平台，重建版落库）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "pb_event_track")
@DynamicInsert
@DynamicUpdate
public class EventTrack extends BaseEntity {
    private String productLine;
    private String eventType;
    private String eventStage;
    private Long aderId;
    private Long bizId;
    private String detail;
}
