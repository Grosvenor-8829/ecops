package com.ecops.controller.portal;

import com.ecops.common.result.PageResult;
import com.ecops.common.result.Result;
import com.ecops.dto.PortalProductDetailVO;
import com.ecops.dto.PortalProductVO;
import com.ecops.service.PortalProductService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 前台商品接口（游客可访问，已加入 Sa-Token 白名单）。
 */
@RestController
@RequestMapping("/api/portal/products")
public class PortalProductController {

    private final PortalProductService portalProductService;

    public PortalProductController(PortalProductService portalProductService) {
        this.portalProductService = portalProductService;
    }

    /**
     * 商品列表：仅返回上架 SPU。
     */
    @GetMapping
    public Result<PageResult<PortalProductVO>> page(
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "10") long pageSize,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String keyword) {
        return Result.success(portalProductService.pageProducts(
                pageNum, pageSize, categoryId, keyword));
    }

    /**
     * 商品详情：上架 SPU + 上架 SKU。
     */
    @GetMapping("/{spuId}")
    public Result<PortalProductDetailVO> detail(@PathVariable Long spuId) {
        return Result.success(portalProductService.getProductDetail(spuId));
    }
}
