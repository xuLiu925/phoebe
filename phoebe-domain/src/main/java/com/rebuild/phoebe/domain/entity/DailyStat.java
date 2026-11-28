package com.rebuild.phoebe.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.DynamicUpdate;
import jakarta.persistence.Id;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import com.rebuild.phoebe.domain.enums.Device;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.Data;

/** 问答维度日报，可聚合至单元/计划/账户。指标 [P:B]。 */
@Data
@Entity
@Table(name = "pb_daily_stat")
@DynamicInsert
@DynamicUpdate
public class DailyStat {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private LocalDate statDate;
    private Long accountId;
    private Long planId;
    private Long unitId;
    private Long qaId;
    @Enumerated(EnumType.STRING)
    private Device device;
    @Enumerated(EnumType.STRING)
    private com.rebuild.phoebe.domain.enums.Channel channel;
    private String region;
    private Long impressions;
    private Long clicks;
    private BigDecimal cost;
}
