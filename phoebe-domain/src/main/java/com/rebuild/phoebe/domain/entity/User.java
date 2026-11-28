package com.rebuild.phoebe.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.DynamicUpdate;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.rebuild.phoebe.common.UserContext;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 操作用户。 */
@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "pb_user")
@DynamicInsert
@DynamicUpdate
public class User extends BaseEntity {
    private Long accountId;
    private String username;
    @JsonIgnore
    private String passwordHash;
    private String displayName;
    @Enumerated(EnumType.STRING)
    private UserContext.Role role;
    private String status;
}
