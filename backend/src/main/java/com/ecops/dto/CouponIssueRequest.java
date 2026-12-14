package com.ecops.dto;

/**
 * 发券请求体，示例：{@code {"userId":1,"couponTemplateId":1,"source":"MANUAL"}}。
 */
public class CouponIssueRequest {

    /** 接收用户ID */
    private Long userId;

    /** 优惠券模板ID */
    private Long couponTemplateId;

    /** 来源：AGENT_COMPENSATION / MANUAL，空默认 MANUAL */
    private String source;

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public Long getCouponTemplateId() {
        return couponTemplateId;
    }

    public void setCouponTemplateId(Long couponTemplateId) {
        this.couponTemplateId = couponTemplateId;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }
}
