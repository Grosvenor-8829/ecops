package com.ecops.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * 前台商品 SKU 视图对象（仅上架 SKU）。
 */
public class PortalSkuVO {

    private Long id;
    private Long spuId;
    private String skuCode;
    private String skuName;
    private String specName;
    private List<SkuSpecAttrVO> specAttrs;
    private BigDecimal price;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getSpuId() {
        return spuId;
    }

    public void setSpuId(Long spuId) {
        this.spuId = spuId;
    }

    public String getSkuCode() {
        return skuCode;
    }

    public void setSkuCode(String skuCode) {
        this.skuCode = skuCode;
    }

    public String getSkuName() {
        return skuName;
    }

    public void setSkuName(String skuName) {
        this.skuName = skuName;
    }

    public String getSpecName() {
        return specName;
    }

    public void setSpecName(String specName) {
        this.specName = specName;
    }

    public List<SkuSpecAttrVO> getSpecAttrs() {
        return specAttrs;
    }

    public void setSpecAttrs(List<SkuSpecAttrVO> specAttrs) {
        this.specAttrs = specAttrs;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }
}
