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

/** 点击日志：QA_ENTRY 计费；MIDDLE_PAGE_INNER 不计费 [P:B,C]。 */
@Data
@Entity
@Table(name = "pb_click_log")
@DynamicInsert
@DynamicUpdate
@EntityListeners(EntityAuditListener.class)
public class ClickLog implements EntityAuditListener.CreatedAtAware {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    public static final String QA_ENTRY = "QA_ENTRY";
    public static final String MIDDLE_PAGE_INNER = "MIDDLE_PAGE_INNER";
    private Long impressionId;
    private Long accountId;
    private Long planId;
    private Long unitId;
    private Long qaId;
    private Long middlePageId;
    @Enumerated(EnumType.STRING)
    private Device device;
    @Enumerated(EnumType.STRING)
    private Channel channel;
    private String clickType;
    private String target;
    private BigDecimal chargePrice;
    @Column(updatable = false)
    private LocalDateTime createdAt;
}
