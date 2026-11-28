package com.rebuild.phoebe.web.config;

import com.rebuild.phoebe.web.common.log.PhoebeMonitorLogHandler;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 监控日志配置：非线上环境 appName 加 _OFF_LINE 后缀，便于日志平台区分（对齐原项目）。
 */
@Configuration
@ConditionalOnExpression("'${phoebe.env:web}'!='task'")
public class LogMonitorConfig implements WebMvcConfigurer {
    @Value("${phoebe.monitor.app-name:PHOEBE}")
    private String appName;
    @Value("${phoebe.monitor.online:false}")
    private boolean online;

    @Bean
    public PhoebeMonitorLogHandler phoebeMonitorLogHandler() {
        PhoebeMonitorLogHandler handler = new PhoebeMonitorLogHandler();
        handler.setAppName(online ? appName : appName + "_OFF_LINE");
        return handler;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(phoebeMonitorLogHandler()).addPathPatterns("/api/**");
    }
}
