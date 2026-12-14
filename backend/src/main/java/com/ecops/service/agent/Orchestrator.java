package com.ecops.service.agent;

import com.ecops.entity.AgentApproval;
import com.ecops.entity.AgentStep;
import com.ecops.entity.AgentTask;
import com.ecops.mapper.AgentStepMapper;
import com.ecops.mapper.AgentTaskMapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 并行调度器：Planner 选 Agent → {@link CompletableFuture#allOf} 并行执行 → Reviewer 仲裁。
 * <p>每个 Agent 独享一个 {@code agent_step}；单点失败或超时降级为 {@code DEGRADED}，
 * 不阻断其他 Agent。最终方案写入 {@code agent_task.result_plan}，并通过
 * {@link AgentEventPublisher} 实时推送 SSE 事件。</p>
 */
@Service
public class Orchestrator {

    private static final Logger log = LoggerFactory.getLogger(Orchestrator.class);

    /**
     * 单 Agent 最大执行时长（毫秒），略高于 DeepSeek 客户端默认读超时 30s。
     */
    private static final long AGENT_TIMEOUT_MS = 35_000L;

    private static final int AGENT_POOL_SIZE = 6;
    private static final AtomicInteger THREAD_SEQ = new AtomicInteger();

    private final Planner planner;
    private final Reviewer reviewer;
    private final ApprovalService approvalService;
    private final AgentTaskMapper agentTaskMapper;
    private final AgentStepMapper agentStepMapper;
    private final ObjectMapper objectMapper;
    private final AgentEventPublisher eventPublisher;
    private final ExecutorService agentExecutor;
    private final ExecutorService taskExecutor;

    public Orchestrator(Planner planner,
                        Reviewer reviewer,
                        ApprovalService approvalService,
                        AgentTaskMapper agentTaskMapper,
                        AgentStepMapper agentStepMapper,
                        ObjectMapper objectMapper,
                        AgentEventPublisher eventPublisher) {
        this.planner = planner;
        this.reviewer = reviewer;
        this.approvalService = approvalService;
        this.agentTaskMapper = agentTaskMapper;
        this.agentStepMapper = agentStepMapper;
        this.objectMapper = objectMapper;
        this.eventPublisher = eventPublisher;
        this.agentExecutor = Executors.newFixedThreadPool(
                AGENT_POOL_SIZE, daemonThreadFactory("agent-worker-"));
        this.taskExecutor = Executors.newCachedThreadPool(
                daemonThreadFactory("agent-task-"));
    }

    @PreDestroy
    public void shutdown() {
        agentExecutor.shutdownNow();
        taskExecutor.shutdownNow();
    }

    /**
     * 创建任务并异步执行，立即返回 taskId，供 SSE 订阅。
     */
    public Long start(AgentContext context) {
        AgentTask task = createTask(context);
        taskExecutor.execute(() -> {
            try {
                runTask(task.getId(), context);
            } catch (Exception e) {
                String reason = "任务执行失败: " + message(e);
                log.error("协同任务异常, taskId={}", task.getId(), e);
                updateTask(task.getId(), AgentTask.STATUS_FAILED, reason);
                eventPublisher.publishError(task.getId(), reason);
            }
        });
        return task.getId();
    }

    /**
     * 同步执行一次完整协同任务（供单测与内部复用）。
     */
    public OrchestrationResult run(AgentContext context) {
        AgentTask task = createTask(context);
        return runTask(task.getId(), context);
    }

    private OrchestrationResult runTask(Long taskId, AgentContext context) {
        String contextJson = contextJson(context);

        long plannerStart = System.currentTimeMillis();
        PlannerResult plan;
        try {
            plan = planner.plan(context);
        } catch (Exception e) {
            String reason = "Planner 执行失败: " + message(e);
            AgentStep plannerStep = insertStep(taskId, "Planner", AgentStep.STATUS_FAILED,
                    contextJson, reason, elapsed(plannerStart));
            eventPublisher.publishStep(taskId, plannerStep.getId(),
                    "Planner", reason, AgentStep.STATUS_FAILED);
            updateTask(taskId, ReviewResult.STATUS_FAILED, reason);
            eventPublisher.publishError(taskId, reason);
            log.error("Planner 执行失败, taskId={}", taskId, e);
            return new OrchestrationResult(taskId, ReviewResult.STATUS_FAILED, reason, List.of());
        }
        int plannerCost = elapsed(plannerStart);
        String plannerStatus = plan.manualRequired()
                ? AgentStep.STATUS_DEGRADED : AgentStep.STATUS_SUCCESS;
        AgentStep plannerStep = insertStep(taskId, "Planner", plannerStatus,
                contextJson, plan.summary(), plannerCost);
        eventPublisher.publishStep(taskId, plannerStep.getId(),
                "Planner", plan.summary(), plannerStatus);

        List<AgentInvocation> invocations = createAgentSteps(taskId, context, contextJson, plan.agents());
        List<AgentExecution> executions = executeInParallel(invocations);
        executions.forEach(execution -> updateAgentStep(taskId, execution));

        List<AgentResult> results = executions.stream().map(AgentExecution::result).toList();
        long reviewStart = System.currentTimeMillis();
        ReviewResult review;
        try {
            review = reviewer.review(context, results, plan.manualRequired());
        } catch (Exception e) {
            review = ReviewResult.failed("Reviewer 执行失败: " + message(e));
            log.error("Reviewer 执行失败, taskId={}", taskId, e);
        }
        if (review == null) {
            review = ReviewResult.failed("Reviewer 返回为空");
        }
        int reviewCost = elapsed(reviewStart);
        String reviewerStatus = ReviewResult.STATUS_FAILED.equals(review.status())
                ? AgentStep.STATUS_FAILED : AgentStep.STATUS_SUCCESS;
        AgentStep reviewerStep = insertStep(taskId, "Reviewer", reviewerStatus,
                contextJson, review.plan(), reviewCost);
        String reviewerContent = review.selectedAction() == null
                ? "仲裁结果：" + review.status()
                : "仲裁结果：" + review.selectedAction();
        eventPublisher.publishStep(taskId, reviewerStep.getId(),
                "Reviewer", reviewerContent, reviewerStatus);

        String finalStatus = review.status();
        String finalPlan = review.plan();
        AgentApproval approval = null;
        if (ReviewResult.STATUS_SUCCESS.equals(review.status())
                && review.approvalRequired()
                && !context.isOperationDiagnosis()) {
            try {
                approval = approvalService.createPending(taskId, context.orderNo(),
                        review.selectedAction(), review.selectedParams(),
                        review.conflictType(), review.conflictReason());
                finalStatus = AgentTask.STATUS_PENDING_MANUAL;
                finalPlan = finalPlan + "\n审批：待人工审批 actionId=" + approval.getActionId();
            } catch (Exception e) {
                finalStatus = ReviewResult.STATUS_FAILED;
                finalPlan = finalPlan + "\n创建审批记录失败: " + message(e);
                log.error("创建审批记录失败, taskId={}", taskId, e);
            }
        }

        updateTask(taskId, finalStatus, finalPlan);
        if (ReviewResult.STATUS_FAILED.equals(finalStatus)) {
            eventPublisher.publishError(taskId, finalPlan);
        } else {
            String message = AgentTask.STATUS_PENDING_MANUAL.equals(finalStatus)
                    ? (approval == null ? "任务完成，需人工介入" : "任务完成，待人工审批")
                    : "任务完成";
            eventPublisher.publishDone(taskId, finalStatus, message);
        }
        log.info("协同任务完成, taskId={}, orderNo={}, status={}",
                taskId, context.orderNo(), finalStatus);
        return new OrchestrationResult(taskId, finalStatus, finalPlan, executions);
    }

    private AgentTask createTask(AgentContext context) {
        AgentTask task = new AgentTask();
        task.setOrderNo(context.orderNo());
        task.setAnomalyType(context.anomalyType());
        task.setStatus(AgentTask.STATUS_RUNNING);
        int rows = agentTaskMapper.insert(task);
        if (rows <= 0 || task.getId() == null) {
            throw new IllegalStateException("创建 agent_task 失败");
        }
        return task;
    }

    private List<AgentInvocation> createAgentSteps(Long taskId,
                                                   AgentContext context,
                                                   String contextJson,
                                                   List<PlannedAgent> agents) {
        List<AgentInvocation> invocations = new ArrayList<>();
        for (PlannedAgent planned : agents) {
            AgentStep step = new AgentStep();
            step.setTaskId(taskId);
            step.setAgentName(planned.name());
            step.setStatus(AgentStep.STATUS_RUNNING);
            step.setInputContext(contextJson);
            step.setCostMs(0);
            agentStepMapper.insert(step);
            eventPublisher.publishStep(taskId, step.getId(),
                    planned.name(), "开始执行", AgentStep.STATUS_RUNNING);
            AgentContext agentContext = context.withStep(taskId, step.getId());
            invocations.add(new AgentInvocation(planned.name(), planned.agent(), step.getId(), agentContext));
        }
        return invocations;
    }

    private List<AgentExecution> executeInParallel(List<AgentInvocation> invocations) {
        List<CompletableFuture<AgentExecution>> futures = invocations.stream()
                .map(invocation -> CompletableFuture
                        .supplyAsync(() -> executeSafely(invocation), agentExecutor)
                        .orTimeout(AGENT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                        .handle((execution, throwable) -> throwable == null
                                ? execution
                                : failedExecution(invocation, throwable)))
                .toList();
        CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new)).join();
        return futures.stream().map(CompletableFuture::join).toList();
    }

    private AgentExecution executeSafely(AgentInvocation invocation) {
        long start = System.currentTimeMillis();
        try {
            AgentResult result = invocation.agent().execute(invocation.context());
            return new AgentExecution(invocation.stepId(), invocation.agentName(),
                    result, elapsed(start), null);
        } catch (Exception e) {
            String reason = "Agent 执行失败: " + message(e);
            return new AgentExecution(invocation.stepId(), invocation.agentName(),
                    AgentResult.fallback(reason, null), elapsed(start), reason);
        }
    }

    private AgentExecution failedExecution(AgentInvocation invocation, Throwable throwable) {
        boolean timeout = isTimeout(throwable);
        String reason = timeout ? "Agent 执行超时" : "Agent 执行失败: " + message(throwable);
        int costMs = timeout ? (int) AGENT_TIMEOUT_MS : 0;
        return new AgentExecution(invocation.stepId(), invocation.agentName(),
                AgentResult.fallback(reason, null), costMs, reason);
    }

    private void updateAgentStep(Long taskId, AgentExecution execution) {
        String status = execution.result().degraded()
                ? AgentStep.STATUS_DEGRADED : AgentStep.STATUS_SUCCESS;
        AgentStep update = new AgentStep();
        update.setId(execution.stepId());
        update.setStatus(status);
        String output = execution.result().rawOutput();
        if (output == null || output.isBlank()) {
            output = execution.errorMessage() != null
                    ? execution.errorMessage() : execution.result().reason();
        }
        update.setOutputResult(output);
        update.setCostMs(execution.costMs());
        agentStepMapper.updateById(update);

        String content = execution.result().degraded()
                ? "降级：" + execution.result().reason()
                : "建议动作 " + execution.result().action() + "：" + execution.result().reason();
        eventPublisher.publishStep(taskId, execution.stepId(),
                execution.agentName(), content, status);
    }

    private AgentStep insertStep(Long taskId,
                                 String agentName,
                                 String status,
                                 String inputContext,
                                 String outputResult,
                                 Integer costMs) {
        AgentStep step = new AgentStep();
        step.setTaskId(taskId);
        step.setAgentName(agentName);
        step.setStatus(status);
        step.setInputContext(inputContext);
        step.setOutputResult(outputResult);
        step.setCostMs(costMs);
        agentStepMapper.insert(step);
        return step;
    }

    private void updateTask(Long taskId, String status, String resultPlan) {
        AgentTask update = new AgentTask();
        update.setId(taskId);
        update.setStatus(status);
        update.setResultPlan(resultPlan);
        agentTaskMapper.updateById(update);
    }

    private String contextJson(AgentContext context) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("orderNo", context.orderNo());
        payload.put("anomalyType", context.anomalyType());
        payload.put("taskType", context.taskType());
        if (context.goal() != null) {
            payload.put("goal", context.goal());
        }
        if (context.scope() != null) {
            payload.put("scope", context.scope());
        }
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            return "{\"orderNo\":\"" + context.orderNo()
                    + "\",\"anomalyType\":\"" + context.anomalyType()
                    + "\",\"taskType\":\"" + context.taskType() + "\"}";
        }
    }

    private int elapsed(long start) {
        long cost = System.currentTimeMillis() - start;
        return cost > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) cost;
    }

    private boolean isTimeout(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof TimeoutException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private String message(Throwable throwable) {
        if (throwable == null) {
            return "未知异常";
        }
        Throwable current = throwable;
        while (current instanceof CompletionException && current.getCause() != null) {
            current = current.getCause();
        }
        String message = current.getMessage();
        return message == null || message.isBlank()
                ? current.getClass().getSimpleName() : message;
    }

    private static ThreadFactory daemonThreadFactory(String prefix) {
        return runnable -> {
            Thread thread = new Thread(runnable);
            thread.setName(prefix + THREAD_SEQ.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        };
    }

    /**
     * 内部调用信息：Agent + 已创建的 stepId。
     */
    private record AgentInvocation(String agentName, BaseAgent agent, Long stepId, AgentContext context) {
    }
}
