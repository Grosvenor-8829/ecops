package com.ecops.controller.agent;

import com.ecops.common.result.PageResult;
import com.ecops.common.result.Result;
import com.ecops.dto.AgentTaskRequest;
import com.ecops.dto.AgentTaskVO;
import com.ecops.service.agent.AgentContext;
import com.ecops.service.agent.AgentTaskService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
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
     * 分页查询 Agent 任务，支持状态与订单号筛选。
     */
    @GetMapping
    public Result<PageResult<AgentTaskVO>> page(
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "10") long pageSize,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String orderNo) {
        return Result.success(agentTaskService.pageTasks(pageNum, pageSize, status, orderNo));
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
     * <p>显式设置 {@code text/event-stream}：{@link ResponseBodyEmitter} 在终态任务中
     * 于 controller 内同步完成，Spring 异步响应头可能缺失 Content-Type，
     * 导致浏览器 {@code EventSource} 因 MIME 校验失败而无法连接。</p>
     */
    @GetMapping(value = "/{id}/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseBodyEmitter stream(@PathVariable Long id, HttpServletResponse response) {
        response.setContentType(MediaType.TEXT_EVENT_STREAM_VALUE);
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-cache");
        return agentTaskService.stream(id);
    }
}
