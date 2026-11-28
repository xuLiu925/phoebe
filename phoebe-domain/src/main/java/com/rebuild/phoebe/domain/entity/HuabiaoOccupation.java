package com.rebuild.phoebe.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.DynamicUpdate;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;

/**
 * 华表位已售排期（模拟外部资源系统中“品专在华表的买词”）。
 * 原项目通过资源系统接口查询，重建版用本地表代替，接口见 ResourceFacade。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "pb_huabiao_occupation")
@DynamicInsert
@DynamicUpdate
public class HuabiaoOccupation extends BaseEntity {
    /** 已售的词（小写）。 */
    private String word;
    private LocalDate startDate;
    private LocalDate endDate;
    /** 来源产品线，如“品专”。 */
    private String source;
}
