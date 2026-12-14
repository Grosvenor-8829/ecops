package com.ecops.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 库存流水实体，对应 {@code stock_flow} 表。
 */
@TableName("stock_flow")
public class StockFlow {

    /** 业务类型：下单预占 */
    public static final String BIZ_LOCK = "LOCK";
    /** 业务类型：支付成功真实扣减 */
    public static final String BIZ_DEDUCT = "DEDUCT";
    /** 业务类型：支付失败/超时释放预占 */
    public static final String BIZ_RELEASE = "RELEASE";
    /** 业务类型：后台人工调整库存 */
    public static final String BIZ_ADJUST = "ADJUST";
    /** 业务类型：单仓调拨/补入调整 */
    public static final String BIZ_TRANSFER_ADJUST = "TRANSFER_ADJUST";

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 商品SKU ID */
    private Long skuId;

    /** 订单号 */
    private String orderNo;

    /** 业务类型：LOCK / DEDUCT / RELEASE / ADJUST / TRANSFER_ADJUST */
    private String bizType;

    /** 本次变更数量（正数，方向由 bizType 表示） */
    private Integer changeQty;

    /** 变更前可用库存 */
    private Integer beforeQty;

    /** 变更后可用库存 */
    private Integer afterQty;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private Long createdBy;
    private Long updatedBy;
    private Integer isDeleted;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getSkuId() {
        return skuId;
    }

    public void setSkuId(Long skuId) {
        this.skuId = skuId;
    }

    public String getOrderNo() {
        return orderNo;
    }

    public void setOrderNo(String orderNo) {
        this.orderNo = orderNo;
    }

    public String getBizType() {
        return bizType;
    }

    public void setBizType(String bizType) {
        this.bizType = bizType;
    }

    public Integer getChangeQty() {
        return changeQty;
    }

    public void setChangeQty(Integer changeQty) {
        this.changeQty = changeQty;
    }

    public Integer getBeforeQty() {
        return beforeQty;
    }

    public void setBeforeQty(Integer beforeQty) {
        this.beforeQty = beforeQty;
    }

    public Integer getAfterQty() {
        return afterQty;
    }

    public void setAfterQty(Integer afterQty) {
        this.afterQty = afterQty;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public Long getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(Long createdBy) {
        this.createdBy = createdBy;
    }

    public Long getUpdatedBy() {
        return updatedBy;
    }

    public void setUpdatedBy(Long updatedBy) {
        this.updatedBy = updatedBy;
    }

    public Integer getIsDeleted() {
        return isDeleted;
    }

    public void setIsDeleted(Integer isDeleted) {
        this.isDeleted = isDeleted;
    }
}
