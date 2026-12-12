package com.ecops.controller.agent;

import com.ecops.common.result.Result;
import com.ecops.dto.AgentTaskRequest;
import com.ecops.service.agent.AgentContext;
import com.ecops.service.agent.AgentTaskService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter;

/**
 * Agent 协同任务接口。
 */
@RestController
@RequestMapping("/api/agent/tasks")
public class AgentTaskController {

    private final AgentTaskService agentTaskService;

    public AgentTaskController(AgentTaskService agentTaskService) {
        this.agentTaskService = agentTaskService;
    }

    /**
     * 触发协同任务，立即返回 taskId。
     */
    @PostMapping
    public Result<Long> create(@RequestBody AgentTaskRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        AgentContext context = new AgentContext(request.getOrderNo(), request.getAnomalyType());
        return Result.success(agentTaskService.create(context));
    }

    /**
     * SSE 实时推送任务执行事件。
     */
    @GetMapping(value = "/{id}/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseBodyEmitter stream(@PathVariable Long id) {
        return agentTaskService.stream(id);
    }
}
