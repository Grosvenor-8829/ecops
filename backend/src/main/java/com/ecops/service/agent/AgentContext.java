package com.ecops.service.agent;

/**
 * Agent 执行上下文。
 *
 * @param taskId      任务 ID；Planner/Reviewer 可为 {@code null}
 * @param stepId      当前步骤 ID，用于 tool_call_log；Planner/Reviewer 可为 {@code null}
 * @param orderNo     订单号
 * @param anomalyType 异常类型 E1~E5
 */
public record AgentContext(Long taskId, Long stepId, String orderNo, String anomalyType) {

    /**
     * Planner/Reviewer 及单测使用的简化构造。
     */
    public AgentContext(String orderNo, String anomalyType) {
        this(null, null, orderNo, anomalyType);
    }

    public AgentContext {
        if (orderNo == null || orderNo.isBlank()) {
            throw new IllegalArgumentException("orderNo 不能为空");
        }
        if (anomalyType == null || anomalyType.isBlank()) {
            throw new IllegalArgumentException("anomalyType 不能为空");
        }
        orderNo = orderNo.trim();
        anomalyType = anomalyType.trim();
    }
}
