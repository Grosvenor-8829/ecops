package com.ecops.dto;

/**
 * 触发 Agent 协同任务的请求体。
 */
public class AgentTaskRequest {

    private String orderNo;
    private String anomalyType;

    public String getOrderNo() {
        return orderNo;
    }

    public void setOrderNo(String orderNo) {
        this.orderNo = orderNo;
    }

    public String getAnomalyType() {
        return anomalyType;
    }

    public void setAnomalyType(String anomalyType) {
        this.anomalyType = anomalyType;
    }
}
