package com.rebuild.phoebe.web.config;

import com.rebuild.phoebe.common.ErrorCode;
import com.rebuild.phoebe.common.Result;
import com.rebuild.phoebe.domain.common.utils.JsonUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 接口来源检查（对应原项目 RefererInterceptor）：请求的 Referer 必须以允许的地址开头，否则拒绝。
 * 未配置允许地址、或 ut 环境时使用不检查的实现（原项目 NoRefererInterceptor）。
 * 缺少 Referer 时也拒绝 [I]。
 */
@Slf4j
public class RefererInterceptor implements HandlerInterceptor {
    private final List<String> accessReferers;

    public RefererInterceptor(List<String> accessReferers) {
        this.accessReferers = accessReferers;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        String referer = request.getHeader("Referer");
        if (referer != null && accessReferers.stream().anyMatch(referer::startsWith)) {
            return true;
        }
        log.warn("illegal referer: {}, uri: {}", referer, request.getRequestURI());
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType("application/json;charset=UTF-8");
        response.getOutputStream().write(JsonUtils.toJson(Result.fail(ErrorCode.FORBIDDEN, "非法的请求来源"))
                .getBytes(StandardCharsets.UTF_8));
        return false;
    }

    /** 不检查来源（原项目 NoRefererInterceptor）。 */
    public static class NoRefererInterceptor implements HandlerInterceptor {
    }
}
