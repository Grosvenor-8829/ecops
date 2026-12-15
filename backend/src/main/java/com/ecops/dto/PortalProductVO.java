package com.ecops.dto;

import java.math.BigDecimal;

/**
 * 前台商品列表视图对象（仅上架 SPU）。
 */
public class PortalProductVO {

    private Long id;
    private Long categoryId;
    private String categoryName;
    private String spuName;
    private String subtitle;
    private String description;
    private String coverPlaceholder;
    /** 上架 SKU 中的最低价，无上架 SKU 时为 null */
    private BigDecimal minPrice;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getCategoryId() {
        return categoryId;
    }

    public void setCategoryId(Long categoryId) {
        this.categoryId = categoryId;
    }

    public String getCategoryName() {
        return categoryName;
    }

    public void setCategoryName(String categoryName) {
        this.categoryName = categoryName;
    }

    public String getSpuName() {
        return spuName;
    }

    public void setSpuName(String spuName) {
        this.spuName = spuName;
    }

    public String getSubtitle() {
        return subtitle;
    }

    public void setSubtitle(String subtitle) {
        this.subtitle = subtitle;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getCoverPlaceholder() {
        return coverPlaceholder;
    }

    public void setCoverPlaceholder(String coverPlaceholder) {
        this.coverPlaceholder = coverPlaceholder;
    }

    public BigDecimal getMinPrice() {
        return minPrice;
    }

    public void setMinPrice(BigDecimal minPrice) {
        this.minPrice = minPrice;
    }
}
