package com.ecops.service.agent;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ecops.common.result.PageResult;
import com.ecops.dto.AgentTaskVO;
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

    private static final long MAX_PAGE_SIZE = 100L;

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
     * 创建 T5 运营诊断任务：使用占位订单号 OPERATION / 异常类型 T5，
     * 不写 order_anomaly，不生成审批，仅返回 ProductOpsAgent 建议/草稿。
     */
    public Long createOperationDiagnosis(String goal, String scope) {
        if (goal == null || goal.trim().isEmpty()) {
            throw new IllegalArgumentException("goal 不能为空");
        }
        String normalizedGoal = goal.trim();
        if (normalizedGoal.length() > 200) {
            throw new IllegalArgumentException("goal 长度不能超过 200");
        }
        String normalizedScope = null;
        if (scope != null && !scope.trim().isEmpty()) {
            normalizedScope = scope.trim();
            if (normalizedScope.length() > 100) {
                throw new IllegalArgumentException("scope 长度不能超过 100");
            }
        }
        return create(AgentContext.operationDiagnosis(normalizedGoal, normalizedScope));
    }

    /**
     * 分页查询 Agent 任务，支持状态与订单号（模糊）筛选，按创建时间倒序。
     */
    public PageResult<AgentTaskVO> pageTasks(long pageNum, long pageSize,
                                             String status, String orderNo) {
        long safePageNum = Math.max(pageNum, 1L);
        long safePageSize = Math.min(Math.max(pageSize, 1L), MAX_PAGE_SIZE);
        LambdaQueryWrapper<AgentTask> wrapper = new LambdaQueryWrapper<AgentTask>()
                .eq(AgentTask::getIsDeleted, 0);
        if (status != null && !status.trim().isEmpty()) {
            wrapper.eq(AgentTask::getStatus, status.trim());
        }
        if (orderNo != null && !orderNo.trim().isEmpty()) {
            wrapper.like(AgentTask::getOrderNo, orderNo.trim());
        }
        wrapper.orderByDesc(AgentTask::getCreatedAt).orderByDesc(AgentTask::getId);

        Page<AgentTask> page = agentTaskMapper.selectPage(
                new Page<>(safePageNum, safePageSize), wrapper);
        List<AgentTaskVO> records = page.getRecords().stream().map(this::toVO).toList();
        return new PageResult<>(records, page.getTotal(), page.getCurrent(), page.getSize());
    }

    /**
     * 查询某订单某异常类型的关联任务，按创建时间倒序。
     */
    public List<AgentTaskVO> listRelatedTasks(String orderNo, String anomalyType) {
        if (orderNo == null || orderNo.isBlank()) {
            return List.of();
        }
        LambdaQueryWrapper<AgentTask> wrapper = new LambdaQueryWrapper<AgentTask>()
                .eq(AgentTask::getIsDeleted, 0)
                .eq(AgentTask::getOrderNo, orderNo);
        if (anomalyType != null && !anomalyType.isBlank()) {
            wrapper.eq(AgentTask::getAnomalyType, anomalyType);
        }
        wrapper.orderByDesc(AgentTask::getCreatedAt).orderByDesc(AgentTask::getId);
        return agentTaskMapper.selectList(wrapper).stream().map(this::toVO).toList();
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

    private AgentTaskVO toVO(AgentTask task) {
        AgentTaskVO vo = new AgentTaskVO();
        vo.setId(task.getId());
        vo.setOrderNo(task.getOrderNo());
        vo.setAnomalyType(task.getAnomalyType());
        vo.setStatus(task.getStatus());
        vo.setResultPlan(task.getResultPlan());
        vo.setCreatedAt(task.getCreatedAt());
        vo.setUpdatedAt(task.getUpdatedAt());
        return vo;
    }
}
