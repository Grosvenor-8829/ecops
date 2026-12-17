package com.ecops.dto;

/**
 * 用户未读消息数统计。
 */
public class MessageUnreadVO {

    private Long total;
    private Long orderCount;
    private Long couponCount;
    private Long systemCount;

    public Long getTotal() {
        return total;
    }

    public void setTotal(Long total) {
        this.total = total;
    }

    public Long getOrderCount() {
        return orderCount;
    }

    public void setOrderCount(Long orderCount) {
        this.orderCount = orderCount;
    }

    public Long getCouponCount() {
        return couponCount;
    }

    public void setCouponCount(Long couponCount) {
        this.couponCount = couponCount;
    }

    public Long getSystemCount() {
        return systemCount;
    }

    public void setSystemCount(Long systemCount) {
        this.systemCount = systemCount;
    }
}
