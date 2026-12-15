package com.ecops.dto;

import java.time.LocalDateTime;

/**
 * 订单物流轨迹视图对象。
 */
public class OrderLogisticsVO {

    private Long id;
    private String status;
    private LocalDateTime lastTrackAt;
    private LocalDateTime createdAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public LocalDateTime getLastTrackAt() {
        return lastTrackAt;
    }

    public void setLastTrackAt(LocalDateTime lastTrackAt) {
        this.lastTrackAt = lastTrackAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
