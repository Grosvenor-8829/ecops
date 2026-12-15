package com.ecops.dto;

import java.time.LocalDateTime;

/**
 * 订单异常摘要视图对象。
 */
public class OrderAnomalySummaryVO {

    private Long id;
    private String anomalyType;
    /** 0未处理 1处理中 2已解决 */
    private Integer status;
    private LocalDateTime detectTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getAnomalyType() {
        return anomalyType;
    }

    public void setAnomalyType(String anomalyType) {
        this.anomalyType = anomalyType;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public LocalDateTime getDetectTime() {
        return detectTime;
    }

    public void setDetectTime(LocalDateTime detectTime) {
        this.detectTime = detectTime;
    }
}
