package com.ecops.common.exception;

/**
 * 审批状态非法流转异常。
 * <p>由全局异常处理器转换为 HTTP 409，响应体 message 固定为
 * {@code ILLEGAL_STATE_TRANSITION}。</p>
 */
public class IllegalStateTransitionException extends RuntimeException {

    /** 统一错误码文案 */
    public static final String ERROR_CODE = "ILLEGAL_STATE_TRANSITION";

    private final Long taskId;
    private final String actionId;
    private final String fromStatus;
    private final String toStatus;

    public IllegalStateTransitionException(Long taskId,
                                           String actionId,
                                           String fromStatus,
                                           String toStatus) {
        super(ERROR_CODE + ": " + fromStatus + " -> " + toStatus);
        this.taskId = taskId;
        this.actionId = actionId;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
    }

    public Long getTaskId() {
        return taskId;
    }

    public String getActionId() {
        return actionId;
    }

    public String getFromStatus() {
        return fromStatus;
    }

    public String getToStatus() {
        return toStatus;
    }
}
