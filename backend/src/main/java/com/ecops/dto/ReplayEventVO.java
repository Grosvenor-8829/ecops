package com.ecops.dto;

import java.time.LocalDateTime;

/**
 * 回放事件展示对象，对应 {@code run_snapshot_event} 的一行记录。
 * <p>{@code id} 自增顺序即回放顺序；{@code payload} 为 JSON 文本，前端按需解析。</p>
 */
public class ReplayEventVO {

    private Long id;
    private Long snapshotId;
    private Long taskId;
    private String eventType;
    private String payload;
    private LocalDateTime createdAt;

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
}
