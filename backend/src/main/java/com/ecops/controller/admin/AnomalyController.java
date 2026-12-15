package com.ecops.controller.admin;

import com.ecops.common.result.PageResult;
import com.ecops.common.result.Result;
import com.ecops.dto.AnomalyDetailVO;
import com.ecops.dto.AnomalyVO;
import com.ecops.service.AnomalyService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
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

    /**
     * 异常详情：异常信息、订单摘要、关联任务。
     */
    @GetMapping("/{id}")
    public Result<AnomalyDetailVO> detail(@PathVariable Long id) {
        return Result.success(anomalyService.getAnomalyDetail(id));
    }

    /**
     * 按异常类型发起 Agent 任务，异常状态 0→1，返回 taskId。
     */
    @PostMapping("/{id}/agent-task")
    public Result<Long> createAgentTask(@PathVariable Long id) {
        return Result.success(anomalyService.createAgentTask(id));
    }
}
