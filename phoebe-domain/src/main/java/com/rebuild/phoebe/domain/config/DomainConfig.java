package com.rebuild.phoebe.domain.config;

import com.rebuild.phoebe.domain.entity.support.EntityChangeLogInterceptor;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.autoconfigure.orm.jpa.HibernatePropertiesCustomizer;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * 领域层配置：JPA 实体与仓储扫描、Hibernate 实体变更日志拦截器、异步。
 * 审计字段（createdAt/updatedAt/creator/updater）由 EntityAuditListener 填写，见 BaseEntity。
 */
@Configuration
@EnableAsync
@EntityScan("com.rebuild.phoebe.domain.entity")
@EnableJpaRepositories("com.rebuild.phoebe.domain.repository")
@EnableConfigurationProperties({PhoebeRules.class, AuditProperties.class, CptSalesProperties.class})
public class DomainConfig {

    /** 注册 Hibernate 会话工厂级拦截器：实体增删改时输出变更日志（logger: phoebe.entity-change）。 */
    @Bean
    public HibernatePropertiesCustomizer entityChangeLogCustomizer() {
        return props -> props.put("hibernate.session_factory.interceptor", new EntityChangeLogInterceptor());
    }
}
