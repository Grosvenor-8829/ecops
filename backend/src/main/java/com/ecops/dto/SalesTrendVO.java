package com.ecops.dto;

import java.math.BigDecimal;

/**
 * 近 7 日销售额趋势项。
 */
public class SalesTrendVO {

    /** 日期，格式 yyyy-MM-dd */
    private String date;

    /** 当日销售额 */
    private BigDecimal amount;

    public String getDate() {
        return date;
    }

    public void setDate(String date) {
        this.date = date;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }
}
