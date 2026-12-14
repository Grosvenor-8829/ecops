package com.ecops.dto;

/**
 * 上下架状态更新请求体，示例：{@code {"status":1}}。
 */
public class StatusUpdateRequest {

    /** 状态：SPU/SKU 为 0下架 1上架 */
    private Integer status;

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }
}
