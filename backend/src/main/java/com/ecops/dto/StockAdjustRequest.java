package com.ecops.dto;

/**
 * 库存调整请求体，示例：{@code {"skuId":1001,"delta":20,"reason":"采购补货"}}。
 */
public class StockAdjustRequest {

    /** 商品SKU ID */
    private Long skuId;

    /** 调整数量，正数增加、负数减少 */
    private Integer delta;

    /** 调整原因 */
    private String reason;

    public Long getSkuId() {
        return skuId;
    }

    public void setSkuId(Long skuId) {
        this.skuId = skuId;
    }

    public Integer getDelta() {
        return delta;
    }

    public void setDelta(Integer delta) {
        this.delta = delta;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
