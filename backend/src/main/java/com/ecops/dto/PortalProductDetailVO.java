package com.ecops.dto;

import java.util.List;

/**
 * 前台商品详情视图对象：上架 SPU + 其上架 SKU 列表。
 */
public class PortalProductDetailVO extends PortalProductVO {

    private List<PortalSkuVO> skus;

    public List<PortalSkuVO> getSkus() {
        return skus;
    }

    public void setSkus(List<PortalSkuVO> skus) {
        this.skus = skus;
    }
}
