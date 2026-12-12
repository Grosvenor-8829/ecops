package com.ecops.service.agent;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ecops.entity.AgentStep;
import com.ecops.entity.AgentTask;
import com.ecops.mapper.AgentStepMapper;
import com.ecops.mapper.AgentTaskMapper;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter;

import java.util.List;

/**
 * Agent 任务服务：触发协同任务、订阅任务 SSE。
 */
@Service
public class AgentTaskService {

    private final Orchestrator orchestrator;
    private final AgentTaskMapper agentTaskMapper;
    private final AgentStepMapper agentStepMapper;
    private final AgentEventPublisher eventPublisher;

    public AgentTaskService(Orchestrator orchestrator,
                            AgentTaskMapper agentTaskMapper,
                            AgentStepMapper agentStepMapper,
                            AgentEventPublisher eventPublisher) {
        this.orchestrator = orchestrator;
        this.agentTaskMapper = agentTaskMapper;
        this.agentStepMapper = agentStepMapper;
        this.eventPublisher = eventPublisher;
    }

    /**
     * 创建任务并异步触发协同，立即返回 taskId。
     */
    public Long create(AgentContext context) {
        return orchestrator.start(context);
    }

    /**
     * 订阅任务事件；任务不存在时抛出参数异常。
     */
    public ResponseBodyEmitter stream(Long taskId) {
        AgentTask task = agentTaskMapper.selectById(taskId);
        if (task == null) {
            throw new IllegalArgumentException("任务不存在: " + taskId);
        }
        if (isTerminal(task.getStatus())) {
            String message = AgentTask.STATUS_FAILED.equals(task.getStatus())
                    && task.getResultPlan() != null
                    && !task.getResultPlan().isBlank()
                    ? task.getResultPlan() : doneMessage(task.getStatus());
            if (eventPublisher.hasChannel(taskId)) {
                return eventPublisher.subscribe(taskId, task.getStatus(), message);
            }
            List<AgentStep> steps = agentStepMapper.selectList(new LambdaQueryWrapper<AgentStep>()
                    .eq(AgentStep::getTaskId, taskId)
                    .orderByAsc(AgentStep::getId));
            return eventPublisher.subscribeTerminal(taskId, steps, task.getStatus(), message);
        }
        return eventPublisher.subscribe(taskId, null, null);
    }

    private boolean isTerminal(String status) {
        return AgentTask.STATUS_SUCCESS.equals(status)
                || AgentTask.STATUS_FAILED.equals(status)
                || AgentTask.STATUS_PENDING_MANUAL.equals(status);
    }

    private String doneMessage(String status) {
        if (AgentTask.STATUS_FAILED.equals(status)) {
            return "任务失败";
        }
        if (AgentTask.STATUS_PENDING_MANUAL.equals(status)) {
            return "任务完成，需人工介入";
        }
        return "任务完成";
    }
}
