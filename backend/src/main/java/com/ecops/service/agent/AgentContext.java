package com.ecops.service.agent;

/**
 * Agent 执行上下文：异常单的订单号与异常类型。
 *
 * @param orderNo     订单号
 * @param anomalyType 异常类型 E1~E5
 */
public record AgentContext(String orderNo, String anomalyType) {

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
