package com.ecops.dto;

/**
 * 订单状态分布项。
 */
public class OrderStatusDistributionVO {

    /** 订单状态码：10/20/30/40/50/60 */
    private Integer status;

    /** 状态名称 */
    private String statusName;

    /** 该状态订单数 */
    private Long count;

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public String getStatusName() {
        return statusName;
    }

    public void setStatusName(String statusName) {
        this.statusName = statusName;
    }

    public Long getCount() {
        return count;
    }

    public void setCount(Long count) {
        this.count = count;
    }
}
