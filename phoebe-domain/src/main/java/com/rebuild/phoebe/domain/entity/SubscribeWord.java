package com.rebuild.phoebe.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.DynamicUpdate;
import jakarta.persistence.Id;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import com.rebuild.phoebe.domain.entity.support.EntityAuditListener;
import java.time.LocalDateTime;
import lombok.Data;

/** 订阅词 [P:A,B]。 */
@Data
@Entity
@Table(name = "pb_subscribe_word")
@DynamicInsert
@DynamicUpdate
@EntityListeners(EntityAuditListener.class)
public class SubscribeWord implements EntityAuditListener.CreatedAtAware {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long accountId;
    private Long unitId;
    private String word;
    @Column(updatable = false)
    private LocalDateTime createdAt;
}
