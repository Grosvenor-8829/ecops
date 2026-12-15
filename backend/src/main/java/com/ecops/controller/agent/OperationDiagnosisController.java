package com.ecops.controller.agent;

import com.ecops.common.result.Result;
import com.ecops.dto.OperationDiagnosisRequest;
import com.ecops.service.agent.AgentTaskService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * T5 运营诊断接口：仅触发 ProductOpsAgent 建议诊断，不写入异常表，不执行任何业务写操作。
 */
@RestController
@RequestMapping("/api/agent/operation-diagnosis")
public class OperationDiagnosisController {

    private final AgentTaskService agentTaskService;

    public OperationDiagnosisController(AgentTaskService agentTaskService) {
        this.agentTaskService = agentTaskService;
    }

    /**
     * 提交运营诊断任务，立即返回 taskId，可复用 /api/agent/tasks/{id}/stream 订阅 SSE。
     */
    @PostMapping
    public Result<Long> create(@RequestBody OperationDiagnosisRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        return Result.success(agentTaskService.createOperationDiagnosis(
                request.getGoal(), request.getScope()));
    }
}
