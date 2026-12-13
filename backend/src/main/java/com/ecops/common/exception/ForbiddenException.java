package com.ecops.common.exception;

/**
 * 无权限异常，由全局异常处理器转换为 HTTP 403。
 */
public class ForbiddenException extends RuntimeException {

    public ForbiddenException(String message) {
        super(message);
    }
}
