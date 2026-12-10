package com.ecops.dto;

/**
 * 前台下单请求体，契约固定为 skuId / quantity / addressId。
 */
public class OrderCreateRequest {

    private Long skuId;
    private Integer quantity;
    private Long addressId;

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

    public Long getAddressId() {
        return addressId;
    }

    public void setAddressId(Long addressId) {
        this.addressId = addressId;
    }
}
