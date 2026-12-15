package com.ecops.dto;

import java.time.LocalDateTime;

/**
 * Agent 任务视图对象。
 */
public class AgentTaskVO {

    private Long id;
    private String orderNo;
    private String anomalyType;
    /** RUNNING / SUCCESS / FAILED / PENDING_MANUAL */
    private String status;
    private String resultPlan;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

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

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getResultPlan() {
        return resultPlan;
    }

    public void setResultPlan(String resultPlan) {
        this.resultPlan = resultPlan;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
