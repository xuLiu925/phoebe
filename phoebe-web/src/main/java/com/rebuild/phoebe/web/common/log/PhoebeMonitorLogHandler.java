package com.rebuild.phoebe.web.common.log;

import com.rebuild.phoebe.common.BizException;
import com.rebuild.phoebe.common.UserContext;
import com.rebuild.phoebe.domain.common.utils.JsonUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * 业务端监控日志统一入口（对应原项目 PhoebeMonitorLogHandler）。
 * <p>
 * 每个 /api 请求结束后输出一行访问日志到 logger "PHOEBE_MONITOR"，字段：
 * url、method、handler、userId（实际操作人）、aderId（被操作的广告主，代登录时与操作人不同）、
 * status（SUCCESS / FAIL / SYSTEM_ERROR）、message、costMs。
 * 判定规则与原项目一致：业务异常、参数异常 → FAIL；未知异常 → SYSTEM_ERROR；文件下载 → SUCCESS。
 */
@Slf4j
public class PhoebeMonitorLogHandler implements HandlerInterceptor {
    /** GlobalExceptionHandler 把处理过的异常放到这个 request 属性里。 */
    public static final String ATTR_EXCEPTION = PhoebeMonitorLogHandler.class.getName() + ".EXCEPTION";
    private static final String ATTR_START = PhoebeMonitorLogHandler.class.getName() + ".START";
    private static final Logger MONITOR = LoggerFactory.getLogger("PHOEBE_MONITOR");

    public enum StatusCode { SUCCESS, FAIL, SYSTEM_ERROR }

    /** 按“失败（4xx）”处理的异常类型。 */
    private static final Set<String> STATUS_CODE_400 = new HashSet<>(Arrays.asList(
            BizException.class.getName(), // 业务异常
            IllegalArgumentException.class.getName(), // 字段检查异常
            "jakarta.validation.ConstraintViolationException", // 方法字段检查异常
            "org.springframework.web.bind.MethodArgumentNotValidException",
            "org.springframework.web.bind.MissingServletRequestParameterException", // 调用参数异常
            "org.springframework.dao.DuplicateKeyException", // 数据库唯一键冲突
            "org.springframework.security.access.AccessDeniedException"
    ));

    private String appName = "PHOEBE";

    @Data
    public static class AccessLogEntry {
        private String app;
        private String url;
        private String method;
        private String handler;
        private Long userId;
        private Long aderId;
        private StatusCode status;
        private Integer httpStatus;
        private String message;
        private long costMs;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        request.setAttribute(ATTR_START, System.currentTimeMillis());
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        try {
            AccessLogEntry entry = new AccessLogEntry();
            entry.setApp(appName);
            entry.setUrl(request.getRequestURI());
            entry.setMethod(request.getMethod());
            if (handler instanceof HandlerMethod hm) {
                entry.setHandler(hm.getBeanType().getSimpleName() + "." + hm.getMethod().getName());
            }
            // 设置当前操作用户ID、广告主ID
            UserContext.CurrentUser user = UserContext.get();
            if (user != null) {
                entry.setUserId(user.userId());
                entry.setAderId(user.accountId());
            }
            Object start = request.getAttribute(ATTR_START);
            entry.setCostMs(start instanceof Long s ? System.currentTimeMillis() - s : -1);
            entry.setHttpStatus(response.getStatus());
            Throwable throwable = ex != null ? ex : (Throwable) request.getAttribute(ATTR_EXCEPTION);
            handleWebAccess(entry, response, throwable);
            MONITOR.info(JsonUtils.toJson(entry));
        } catch (Exception e) {
            log.error("[WEB LOG MONITOR UNEXPECT ERROR]: Url {}", request.getRequestURL(), e);
        }
    }

    void handleWebAccess(AccessLogEntry entry, HttpServletResponse response, Throwable throwable) {
        // 服务端下载情况
        if (isServerDownload(response)) {
            entry.setStatus(StatusCode.SUCCESS);
            return;
        }
        if (throwable == null) {
            int status = response.getStatus();
            entry.setStatus(status >= 500 ? StatusCode.SYSTEM_ERROR : status >= 400 ? StatusCode.FAIL : StatusCode.SUCCESS);
            return;
        }
        // 失败时错误产出
        if (STATUS_CODE_400.contains(throwable.getClass().getName())) {
            entry.setStatus(StatusCode.FAIL);
            entry.setMessage(throwable.getMessage());
            return;
        }
        // 未知异常
        entry.setStatus(StatusCode.SYSTEM_ERROR);
        entry.setMessage(throwable.getClass().getSimpleName() + ": " + throwable.getMessage());
    }

    private boolean isServerDownload(HttpServletResponse response) {
        String contentType = response.getContentType();
        if (StringUtils.isBlank(contentType)) {
            return false;
        }
        return Arrays.stream(contentType.split(";")).map(String::trim)
                .anyMatch(t -> t.equals("application/octet-stream")
                        || t.startsWith("application/vnd.openxmlformats")
                        || t.startsWith("text/csv"));
    }

    public void setAppName(String appName) {
        this.appName = appName;
    }
}
