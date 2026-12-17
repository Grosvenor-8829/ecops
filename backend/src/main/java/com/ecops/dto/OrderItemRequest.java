package com.ecops.dto;

/**
 * 多商品下单请求中的单项明细。
 */
public class OrderItemRequest {

    private Long skuId;
    private Integer quantity;

    public Long getSkuId() {
        return skuId;
    }

    public void setSkuId(Long skuId) {
        this.skuId = skuId;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public void setQuantity(Integer quantity) {
        this.quantity = quantity;
    }
}
