package com.ecops.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * SKU 新增/编辑请求体。
 */
public class SkuRequest {

    /** SPU ID */
    private Long spuId;

    /** SKU 编码（唯一） */
    private String skuCode;

    /** SKU 名称 */
    private String skuName;

    /** 规格名称，如 颜色/容量 */
    private String specName;

    /** 规格属性（新增/编辑时提交；编辑未传则保持原值） */
    private List<SkuSpecAttrVO> specAttrs;

    /** 商品单价 */
    private BigDecimal price;

    /** 状态：0下架 1上架 */
    private Integer status;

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

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }
}
