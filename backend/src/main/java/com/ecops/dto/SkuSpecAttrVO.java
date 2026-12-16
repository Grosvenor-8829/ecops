package com.ecops.dto;

/**
 * SKU 规格属性（键值对），用于前台商品详情展示与后台 SKU 维护。
 */
public class SkuSpecAttrVO {

    /** 属性名，如 颜色/续航 */
    private String name;

    /** 属性值，如 曜石黑/28小时 */
    private String value;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getValue() {
        return value;
    }

    public void setValue(String value) {
        this.value = value;
    }
}
