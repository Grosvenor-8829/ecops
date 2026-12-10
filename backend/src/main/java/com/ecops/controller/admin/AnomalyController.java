package com.ecops.controller.admin;

import com.ecops.common.result.PageResult;
import com.ecops.common.result.Result;
import com.ecops.dto.AnomalyVO;
import com.ecops.service.AnomalyService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 后台异常订单接口。
 */
@RestController
@RequestMapping("/api/admin/anomalies")
public class AnomalyController {

    private final AnomalyService anomalyService;

    public AnomalyController(AnomalyService anomalyService) {
        this.anomalyService = anomalyService;
    }

    /**
     * 分页查询异常记录。
     */
    @GetMapping
    public Result<PageResult<AnomalyVO>> page(
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "10") long pageSize,
            @RequestParam(required = false) Integer status) {
        return Result.success(anomalyService.pageAnomalies(pageNum, pageSize, status));
    }
}
