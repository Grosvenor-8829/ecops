package com.ecops.controller.admin;

import com.ecops.common.result.PageResult;
import com.ecops.common.result.Result;
import com.ecops.dto.SpuRequest;
import com.ecops.dto.SpuVO;
import com.ecops.dto.StatusUpdateRequest;
import com.ecops.service.SpuService;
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
 * 后台商品 SPU 管理接口。
 */
@RestController
@RequestMapping("/api/admin/spus")
public class SpuController {

    private final SpuService spuService;

    public SpuController(SpuService spuService) {
        this.spuService = spuService;
    }

    /**
     * 分页查询 SPU，支持关键词、分类、状态筛选。
     */
    @GetMapping
    public Result<PageResult<SpuVO>> page(
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "10") long pageSize,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Integer status) {
        return Result.success(spuService.pageSpus(pageNum, pageSize, keyword, categoryId, status));
    }

    /**
     * 新增 SPU。
     */
    @PostMapping
    public Result<Long> create(@RequestBody SpuRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        return Result.success(spuService.createSpu(request));
    }

    /**
     * 编辑 SPU。
     */
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @RequestBody SpuRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        spuService.updateSpu(id, request);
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
        spuService.updateStatus(id, request.getStatus());
        return Result.success();
    }

    /**
     * 软删除 SPU（同时软删除其下 SKU）。
     */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        spuService.deleteSpu(id);
        return Result.success();
    }
}
