package com.ecops.service.agent;

import java.util.Locale;

/**
 * 审批状态枚举，严格对应 {@code agent_approval.status} 字段。
 * <p>合法流转：{@code PENDING -> APPROVED / REJECTED -> EXECUTING -> SUCCESS / FAILED}。
 * 状态校验使用枚举与显式 if/switch，不引入状态机框架。</p>
 */
public enum ApprovalStatus {

    PENDING,
    APPROVED,
    REJECTED,
    EXECUTING,
    SUCCESS,
    FAILED;

    /**
     * 解析数据库中的状态字符串。
     *
     * @throws IllegalArgumentException 状态值非法
     */
    public static ApprovalStatus of(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("审批状态不能为空");
        }
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("非法审批状态: " + value);
        }
    }

    /**
     * 是否为终态。
     */
    public boolean terminal() {
        return this == SUCCESS || this == FAILED || this == REJECTED;
    }

    /**
     * 是否允许流转到目标状态（只覆盖主流程，失败补偿由服务层单独处理）。
     */
    public boolean canTransitionTo(ApprovalStatus target) {
        if (target == null) {
            return false;
        }
        return switch (this) {
            case PENDING -> target == APPROVED || target == REJECTED;
            case APPROVED -> target == EXECUTING;
            case EXECUTING -> target == SUCCESS || target == FAILED;
            case REJECTED, SUCCESS, FAILED -> false;
        };
    }
}
