package com.ecops.common.result;

import java.io.Serializable;

/**
 * 统一返回体。
 * <p>约定：成功时 {@code code = 0}，失败时使用对应错误码。</p>
 *
 * @param <T> 业务数据类型
 */
public class Result<T> implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 成功状态码 */
    public static final int SUCCESS_CODE = 0;
    /** 成功提示语 */
    public static final String SUCCESS_MESSAGE = "success";
    /** 默认失败状态码 */
    public static final int DEFAULT_ERROR_CODE = 500;

    private Integer code;
    private String message;
    private T data;

    public Result() {
    }

    public Result(Integer code, String message, T data) {
        this.code = code;
        this.message = message;
        this.data = data;
    }

    /**
     * 成功，无业务数据。
     */
    public static <T> Result<T> success() {
        return new Result<>(SUCCESS_CODE, SUCCESS_MESSAGE, null);
    }

    /**
     * 成功，携带业务数据。
     */
    public static <T> Result<T> success(T data) {
        return new Result<>(SUCCESS_CODE, SUCCESS_MESSAGE, data);
    }

    /**
     * 失败，指定错误码与提示。
     */
    public static <T> Result<T> error(Integer code, String message) {
        return new Result<>(code, message, null);
    }

    /**
     * 失败，使用默认错误码。
     */
    public static <T> Result<T> error(String message) {
        return error(DEFAULT_ERROR_CODE, message);
    }

    public Integer getCode() {
        return code;
    }

    public void setCode(Integer code) {
        this.code = code;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public T getData() {
        return data;
    }

    public void setData(T data) {
        this.data = data;
    }
}
