package com.rebuild.phoebe.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.DynamicUpdate;
import jakarta.persistence.Id;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import lombok.Data;

/** 创意-问答关联（形式 [U]）。 */
@Data
@Entity
@Table(name = "pb_creative_qa_rel")
@DynamicInsert
@DynamicUpdate
public class CreativeQaRel {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long creativeId;
    private Long qaId;
}
