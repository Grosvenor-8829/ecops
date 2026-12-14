package com.ecops.controller.admin;

import com.ecops.common.result.PageResult;
import com.ecops.common.result.Result;
import com.ecops.dto.SkuRequest;
import com.ecops.dto.SkuVO;
import com.ecops.dto.StatusUpdateRequest;
import com.ecops.service.SkuService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 后台商品 SKU 管理接口。
 */
@RestController
@RequestMapping("/api/admin/skus")
public class SkuController {

    private final SkuService skuService;

    public SkuController(SkuService skuService) {
        this.skuService = skuService;
    }

    /**
     * 分页查询 SKU，可按 SPU 过滤。
     */
    @GetMapping
    public Result<PageResult<SkuVO>> page(
            @RequestParam(required = false) Long spuId,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "10") long pageSize) {
        return Result.success(skuService.pageSkus(pageNum, pageSize, spuId));
    }

    /**
     * 新增 SKU。
     */
    @PostMapping
    public Result<Long> create(@RequestBody SkuRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        return Result.success(skuService.createSku(request));
    }

    /**
     * 编辑 SKU。
     */
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @RequestBody SkuRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        skuService.updateSku(id, request);
        return Result.success();
    }

    /**
     * 上下架。
     */
    @PutMapping("/{id}/status")
    public Result<Void> updateStatus(@PathVariable Long id,
                                     @RequestBody StatusUpdateRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        skuService.updateStatus(id, request.getStatus());
        return Result.success();
    }

    /**
     * 软删除 SKU。
     */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        skuService.deleteSku(id);
        return Result.success();
    }
}
