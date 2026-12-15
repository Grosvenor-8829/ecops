package com.ecops.dto;

/**
 * 前台下单请求体。
 * <p>新契约：skuId / quantity / receiverName / receiverPhone / receiverAddress；
 * 兼容旧字段 addressId（新收货字段均未传且 addressId 非空时使用演示收货信息）。</p>
 */
public class OrderCreateRequest {

    private Long skuId;
    private Integer quantity;
    private String receiverName;
    private String receiverPhone;
    private String receiverAddress;
    /** 旧契约兼容字段，新收货字段存在时忽略 */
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

    public String getReceiverName() {
        return receiverName;
    }

    public void setReceiverName(String receiverName) {
        this.receiverName = receiverName;
    }

    public String getReceiverPhone() {
        return receiverPhone;
    }

    public void setReceiverPhone(String receiverPhone) {
        this.receiverPhone = receiverPhone;
    }

    public String getReceiverAddress() {
        return receiverAddress;
    }

    public void setReceiverAddress(String receiverAddress) {
        this.receiverAddress = receiverAddress;
    }

    public Long getAddressId() {
        return addressId;
    }

    public void setAddressId(Long addressId) {
        this.addressId = addressId;
    }
}
