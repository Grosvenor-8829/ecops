package com.ecops.controller.admin;

import com.ecops.common.result.PageResult;
import com.ecops.common.result.Result;
import com.ecops.dto.StockAdjustRequest;
import com.ecops.dto.StockFlowVO;
import com.ecops.dto.StockVO;
import com.ecops.service.StockService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 后台库存管理接口。
 */
@RestController
@RequestMapping("/api/admin/stocks")
public class StockController {

    private final StockService stockService;

    public StockController(StockService stockService) {
        this.stockService = stockService;
    }

    /**
     * 库存列表，支持 SKU 与低库存筛选，阈值默认 10。
     */
    @GetMapping
    public Result<PageResult<StockVO>> page(
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "10") long pageSize,
            @RequestParam(required = false) Long skuId,
            @RequestParam(required = false) Boolean lowStock,
            @RequestParam(required = false) Integer threshold) {
        return Result.success(stockService.pageStocks(pageNum, pageSize, skuId, lowStock, threshold));
    }

    /**
     * 指定 SKU 的库存流水。
     */
    @GetMapping("/{skuId}/flows")
    public Result<PageResult<StockFlowVO>> flows(
            @PathVariable Long skuId,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "10") long pageSize) {
        return Result.success(stockService.pageFlows(skuId, pageNum, pageSize));
    }

    /**
     * 人工调整库存。
     */
    @PostMapping("/adjust")
    public Result<StockVO> adjust(@RequestBody StockAdjustRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        return Result.success(stockService.adjustStock(request));
    }
}
