package com.ecops.common.exception;

import com.ecops.common.result.Result;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 全局异常拦截：统一转换为 {@link Result}，避免异常堆栈直接暴露给前端。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * 参数不合法。
     */
    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> handleIllegalArgumentException(IllegalArgumentException e) {
        log.warn("请求参数不合法: {}", e.getMessage());
        String message = (e.getMessage() == null || e.getMessage().isBlank())
                ? "请求参数不合法" : e.getMessage();
        return Result.error(HttpStatus.BAD_REQUEST.value(), message);
    }

    /**
     * 审批状态非法流转：统一返回 HTTP 409 与 ILLEGAL_STATE_TRANSITION。
     */
    @ExceptionHandler(IllegalStateTransitionException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public Result<Void> handleIllegalStateTransition(IllegalStateTransitionException e) {
        log.warn("审批状态非法流转, taskId={}, actionId={}, {} -> {}",
                e.getTaskId(), e.getActionId(), e.getFromStatus(), e.getToStatus());
        return Result.error(HttpStatus.CONFLICT.value(), IllegalStateTransitionException.ERROR_CODE);
    }

    /**
     * 兜底异常。
     */
    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public Result<Void> handleException(Exception e) {
        log.error("系统异常", e);
        return Result.error(HttpStatus.INTERNAL_SERVER_ERROR.value(), "系统异常，请稍后重试");
    }
}
