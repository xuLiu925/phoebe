package com.rebuild.phoebe.web.config;

import com.rebuild.phoebe.common.BizException;
import com.rebuild.phoebe.common.ErrorCode;
import com.rebuild.phoebe.common.Result;
import com.rebuild.phoebe.domain.service.hialert.HiAlertType;
import com.rebuild.phoebe.domain.service.hialert.PhoebeWarningAlertHelper;
import com.rebuild.phoebe.web.common.log.PhoebeMonitorLogHandler;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.stream.Collectors;

/**
 * 全局异常处理。task 模式不加载（对齐原项目 env!=task）。
 * 处理过的异常放进 request 属性，供监控日志判定 FAIL / SYSTEM_ERROR；未知异常额外发告警。
 */
@Slf4j
@RestControllerAdvice
@ConditionalOnExpression("'${phoebe.env:web}'!='task'")
public class GlobalExceptionHandler {
    private static final String SYSTEM_BUSY = "系统繁忙";

    @Autowired
    private PhoebeWarningAlertHelper alert;

    private static void mark(HttpServletRequest request, Exception e) {
        request.setAttribute(PhoebeMonitorLogHandler.ATTR_EXCEPTION, e);
    }

    @ExceptionHandler(BizException.class)
    public ResponseEntity<Result<Void>> biz(HttpServletRequest request, BizException e) {
        mark(request, e);
        log.warn("Biz Common Exception url:[{}], MSG [{}]", request.getRequestURI(), e.getMessage());
        HttpStatus status = switch (e.getCode()) {
            case ErrorCode.FORBIDDEN -> HttpStatus.FORBIDDEN;
            case ErrorCode.NOT_FOUND -> HttpStatus.NOT_FOUND;
            case ErrorCode.ILLEGAL_STATE -> HttpStatus.CONFLICT;
            case ErrorCode.LIMIT_EXCEEDED -> HttpStatus.UNPROCESSABLE_ENTITY;
            case ErrorCode.UNAUTHORIZED -> HttpStatus.UNAUTHORIZED;
            default -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status).body(Result.fail(e.getCode(), e.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Result<Void>> invalid(HttpServletRequest request, MethodArgumentNotValidException e) {
        mark(request, e);
        String msg = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + " " + f.getDefaultMessage()).collect(Collectors.joining("；"));
        return ResponseEntity.badRequest().body(Result.fail(ErrorCode.BAD_REQUEST, msg));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class})
    public ResponseEntity<Result<Void>> badRequest(HttpServletRequest request, Exception e) {
        mark(request, e);
        return ResponseEntity.badRequest().body(Result.fail(ErrorCode.BAD_REQUEST, "请求参数错误：" + e.getMessage()));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Result<Void>> denied(HttpServletRequest request, AccessDeniedException e) {
        mark(request, e);
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Result.fail(ErrorCode.FORBIDDEN, "无权限执行该操作"));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Result<Void>> other(HttpServletRequest request, Exception e) {
        mark(request, e);
        log.error("UnExpected Exception url:[{}]", request.getRequestURI(), e);
        alert.asyncSendByType(HiAlertType.WEB, String.format("接口异常 %s %s: %s",
                request.getMethod(), request.getRequestURI(), e));
        return ResponseEntity.internalServerError().body(Result.fail(ErrorCode.SERVER_ERROR, SYSTEM_BUSY + "：" + e.getMessage()));
    }
}
