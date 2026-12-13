package com.ecops.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 快照事件实体，对应 {@code run_snapshot_event} 表。
 * <p>按自增主键顺序回放；{@code payload} 为 JSON 文本，保存当时的状态快照。</p>
 */
@TableName("run_snapshot_event")
public class RunSnapshotEvent {

    /** 审批单创建，等待人工审批 */
    public static final String EVENT_APPROVAL_PENDING = "APPROVAL_PENDING";
    /** 审批通过 */
    public static final String EVENT_APPROVAL_APPROVED = "APPROVAL_APPROVED";
    /** 审批拒绝 */
    public static final String EVENT_APPROVAL_REJECTED = "APPROVAL_REJECTED";
    /** 审批动作开始执行 */
    public static final String EVENT_APPROVAL_EXECUTING = "APPROVAL_EXECUTING";
    /** 审批动作执行成功 */
    public static final String EVENT_APPROVAL_SUCCESS = "APPROVAL_SUCCESS";
    /** 审批动作执行失败（已回滚） */
    public static final String EVENT_APPROVAL_FAILED = "APPROVAL_FAILED";
    /** 非法状态流转等异常事件 */
    public static final String EVENT_ERROR = "ERROR";

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long snapshotId;
    private Long taskId;
    private String eventType;
    private String payload;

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

    public Long getSnapshotId() {
        return snapshotId;
    }

    public void setSnapshotId(Long snapshotId) {
        this.snapshotId = snapshotId;
    }

    public Long getTaskId() {
        return taskId;
    }

    public void setTaskId(Long taskId) {
        this.taskId = taskId;
    }

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public String getPayload() {
        return payload;
    }

    public void setPayload(String payload) {
        this.payload = payload;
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
