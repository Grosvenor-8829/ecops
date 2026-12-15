package com.ecops.common.exception;

/**
 * 未认证异常，由全局异常处理器转换为 HTTP 401。
 */
public class UnauthorizedException extends RuntimeException {

    public UnauthorizedException(String message) {
        super(message);
    }
}
