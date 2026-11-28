package com.rebuild.phoebe.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.DynamicUpdate;
import jakarta.persistence.Id;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Column;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import jakarta.persistence.EntityListeners;
import com.rebuild.phoebe.domain.entity.support.EntityAuditListener;
import com.rebuild.phoebe.domain.enums.Channel;
import com.rebuild.phoebe.domain.enums.Device;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Data;

/** 模拟展现日志。 */
@Data
@Entity
@Table(name = "pb_impression_log")
@DynamicInsert
@DynamicUpdate
@EntityListeners(EntityAuditListener.class)
public class ImpressionLog implements EntityAuditListener.CreatedAtAware {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String requestId;
    private String query;
    @Enumerated(EnumType.STRING)
    private Channel channel;
    private String pageType;
    @Enumerated(EnumType.STRING)
    private Device device;
    private String region;
    private Long accountId;
    private Long planId;
    private Long unitId;
    private Long qaId;
    private Long middlePageId;
    private Integer rankPos;
    private BigDecimal effectiveBid;
    private BigDecimal chargePrice;
    private BigDecimal qualityScore;
    private String matchType;
    /** CPC / CPT [C]。 */
    private String billingType;
    private Long cptOrderId;
    private Boolean clicked;
    @Column(updatable = false)
    private LocalDateTime createdAt;
}
