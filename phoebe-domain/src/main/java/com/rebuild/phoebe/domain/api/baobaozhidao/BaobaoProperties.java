package com.rebuild.phoebe.domain.api.baobaozhidao;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * 宝宝知道对接配置（phoebe.baobao.*）。mock=true 时不发 HTTP 请求，直接返回模拟的问题 id（默认）。
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "phoebe.baobao")
public class BaobaoProperties {
    private boolean mock = true;
    /** 例如 http://baobao.example.com */
    private String host = "";
    /** 例如 /api/question/submit */
    private String path = "";
    /** 渠道号（cm）。 */
    private Integer cm = 0;
    /** 发布方名称。 */
    private String name = "知识营销";
    /** 发布账号 uid。 */
    private String uid = "";
    private int timeoutMillis = 30000;
}
