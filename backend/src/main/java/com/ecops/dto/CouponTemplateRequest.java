package com.ecops.dto;

import java.math.BigDecimal;

/**
 * 优惠券模板新增请求体。
 */
public class CouponTemplateRequest {

    /** 优惠券名称 */
    private String name;

    /** 优惠金额 */
    private BigDecimal amount;

    /** 使用门槛金额，空默认 0.00 */
    private BigDecimal threshold;

    /** 发行总量 */
    private Integer totalQty;

    /** 状态：1启用 0禁用，空默认启用 */
    private Integer status;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public BigDecimal getThreshold() {
        return threshold;
    }

    public void setThreshold(BigDecimal threshold) {
        this.threshold = threshold;
    }

    public Integer getTotalQty() {
        return totalQty;
    }

    public void setTotalQty(Integer totalQty) {
        this.totalQty = totalQty;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }
}
