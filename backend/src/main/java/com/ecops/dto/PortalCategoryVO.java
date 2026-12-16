package com.ecops.dto;

/**
 * 前台分类视图对象（仅启用分类，附带已上架商品数）。
 */
public class PortalCategoryVO {

    private Long id;
    private String name;
    private Long productCount;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Long getProductCount() {
        return productCount;
    }

    public void setProductCount(Long productCount) {
        this.productCount = productCount;
    }
}
