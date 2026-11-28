package com.rebuild.phoebe.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.DynamicUpdate;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import com.rebuild.phoebe.domain.enums.AccountStatus;
import java.math.BigDecimal;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 广告账户。层级 [P:A]，字段 [I]。 */
@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "pb_account")
@DynamicInsert
@DynamicUpdate
public class Account extends BaseEntity {
    private String name;
    private String companyName;
    private String website;
    private String consultUrl;
    private String industry;
    private BigDecimal balance;
    @Enumerated(EnumType.STRING)
    private AccountStatus status;
}
