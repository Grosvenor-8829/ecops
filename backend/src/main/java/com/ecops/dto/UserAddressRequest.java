package com.ecops.dto;

/**
 * 收货地址新增/编辑请求体。
 */
public class UserAddressRequest {

    private String receiverName;
    private String receiverPhone;
    private String receiverAddress;
    /** 是否默认地址：1是 0否；新增不传时首条自动默认 */
    private Integer isDefault;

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

    public Integer getIsDefault() {
        return isDefault;
    }

    public void setIsDefault(Integer isDefault) {
        this.isDefault = isDefault;
    }
}
