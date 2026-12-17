package com.ecops.dto;

/**
 * 购物车加入/修改数量请求体。
 */
public class CartItemRequest {

    /** 加入购物车时使用 */
    private Long skuId;
    /** 数量：加入时未传默认 1；修改时必填 */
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
