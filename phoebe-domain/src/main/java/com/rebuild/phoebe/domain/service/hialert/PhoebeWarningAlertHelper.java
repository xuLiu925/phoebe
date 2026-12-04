package com.rebuild.phoebe.domain.service.hialert;

import com.rebuild.phoebe.domain.common.utils.JsonUtils;
import com.rebuild.phoebe.domain.entity.Alert;
import com.rebuild.phoebe.domain.repository.AlertRepository;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.Executor;

/**
 * 告警帮助类（对应原项目 PhoebeWarningAlertHelper）。
 * <p>
 * 告警统一落库（pb_alert）并打日志；配置了 phoebe.alert.webhook-url 时同时推送到 webhook
 * （消息体为通用的 {"msgtype":"text","text":{"content":...}}，可对接钉钉/飞书/企业微信等机器人）。
 * async* 方法异步发送，不阻塞业务；告警失败只打日志。
 */
@Slf4j
@Component
public class PhoebeWarningAlertHelper {
    /** 有界单线程池（见 ThreadPoolConfig.alertExecutor）；原来的 newSingleThreadExecutor 队列无界，告警风暴时会堆积到 OOM。 */
    @Autowired
    @Qualifier("alertExecutor")
    private Executor alertExecutor;

    @Autowired
    private AlertRepository alertRepository;
    @Value("${phoebe.alert.webhook-url:}")
    private String webhookUrl;
    @Value("${spring.profiles.active:}")
    private String env;

    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();

    public void asyncSendByType(HiAlertType type, String content) {
        alertExecutor.execute(() -> send(type, WarningLevel.NORMAL, content));
    }

    public void asyncSend(WarningLevel level, String content) {
        alertExecutor.execute(() -> send(HiAlertType.DEFAULT, level, content));
    }

    /** 同步发送（定时任务结束前调用，保证进程退出前告警已落库）。 */
    public void send(HiAlertType type, WarningLevel level, String content) {
        String msg = String.format("[phoebe][%s][%s] %s", StringUtils.defaultIfBlank(env, "default"), type, content);
        log.warn("ALERT {}", msg);
        try {
            Alert alert = new Alert();
            alert.setAlertType(type.name());
            alert.setLevel(level.name());
            alert.setContent(StringUtils.abbreviate(content, 2000));
            alertRepository.save(alert);
        } catch (Exception e) {
            log.error("save alert failed", e);
        }
        if (StringUtils.isNotBlank(webhookUrl)) {
            try {
                String body = JsonUtils.toJson(Map.of("msgtype", "text", "text", Map.of("content", msg)));
                HttpRequest request = HttpRequest.newBuilder(URI.create(webhookUrl))
                        .timeout(Duration.ofSeconds(5))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body))
                        .build();
                HttpResponse<String> resp = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                log.info("alert webhook status: {}", resp.statusCode());
            } catch (Exception e) {
                log.error("send alert webhook failed", e);
            }
        }
    }
}
