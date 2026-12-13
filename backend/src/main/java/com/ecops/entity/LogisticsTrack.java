package com.ecops.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 物流轨迹实体，对应 {@code logistics_track} 表（E3 判定数据来源）。
 */
@TableName("logistics_track")
public class LogisticsTrack {

    /** 物流状态：运输中 */
    public static final String STATUS_IN_TRANSIT = "运输中";
    /** 物流状态：已拦截（审批通过后写入） */
    public static final String STATUS_INTERCEPTED = "已拦截";
    /** 物流状态：已补发（审批通过后写入） */
    public static final String STATUS_RESENT = "已补发";

    @TableId(type = IdType.AUTO)
    private Long id;

    private String orderNo;
    private String status;
    private LocalDateTime lastTrackAt;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private Long createdBy;
    private Long updatedBy;
    private Integer isDeleted;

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

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public Long getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(Long createdBy) {
        this.createdBy = createdBy;
    }

    public Long getUpdatedBy() {
        return updatedBy;
    }

    public void setUpdatedBy(Long updatedBy) {
        this.updatedBy = updatedBy;
    }

    public Integer getIsDeleted() {
        return isDeleted;
    }

    public void setIsDeleted(Integer isDeleted) {
        this.isDeleted = isDeleted;
    }
}
