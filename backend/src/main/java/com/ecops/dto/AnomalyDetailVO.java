package com.ecops.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 异常详情视图对象：异常信息 + 订单摘要 + 关联 Agent 任务。
 */
public class AnomalyDetailVO {

    private Long anomalyId;
    private String orderNo;
    private String anomalyType;
    private LocalDateTime detectTime;
    /** 0未处理 1处理中 2已解决 */
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    /** 订单摘要，订单不存在时为 null */
    private OrderVO order;
    /** 关联 Agent 任务列表（按订单号与异常类型匹配） */
    private List<AgentTaskVO> relatedTasks;

    public Long getAnomalyId() {
        return anomalyId;
    }

    public void setAnomalyId(Long anomalyId) {
        this.anomalyId = anomalyId;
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

    public LocalDateTime getDetectTime() {
        return detectTime;
    }

    public void setDetectTime(LocalDateTime detectTime) {
        this.detectTime = detectTime;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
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

    public OrderVO getOrder() {
        return order;
    }

    public void setOrder(OrderVO order) {
        this.order = order;
    }

    public List<AgentTaskVO> getRelatedTasks() {
        return relatedTasks;
    }

    public void setRelatedTasks(List<AgentTaskVO> relatedTasks) {
        this.relatedTasks = relatedTasks;
    }
}
