package com.ecops.service.agent;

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
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 并行调度器：Planner 选 Agent → {@link CompletableFuture#allOf} 并行执行 → Reviewer 仲裁。
 * <p>每个 Agent 独享一个 {@code agent_step}；单点失败或超时降级为 {@code DEGRADED}，
 * 不阻断其他 Agent。最终方案写入 {@code agent_task.result_plan}。</p>
 */
@Service
public class Orchestrator {

    private static final Logger log = LoggerFactory.getLogger(Orchestrator.class);

    /**
     * 单 Agent 最大执行时长（毫秒），略高于 DeepSeek 客户端默认读超时 30s。
     */
    private static final long AGENT_TIMEOUT_MS = 35_000L;

    private static final int AGENT_POOL_SIZE = 5;
    private static final AtomicInteger THREAD_SEQ = new AtomicInteger();

    private final Planner planner;
    private final Reviewer reviewer;
    private final AgentTaskMapper agentTaskMapper;
    private final AgentStepMapper agentStepMapper;
    private final ObjectMapper objectMapper;
    private final ExecutorService agentExecutor;

    public Orchestrator(Planner planner,
                        Reviewer reviewer,
                        AgentTaskMapper agentTaskMapper,
                        AgentStepMapper agentStepMapper,
                        ObjectMapper objectMapper) {
        this.planner = planner;
        this.reviewer = reviewer;
        this.agentTaskMapper = agentTaskMapper;
        this.agentStepMapper = agentStepMapper;
        this.objectMapper = objectMapper;
        this.agentExecutor = Executors.newFixedThreadPool(AGENT_POOL_SIZE, runnable -> {
            Thread thread = new Thread(runnable);
            thread.setName("agent-worker-" + THREAD_SEQ.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
    }

    @PreDestroy
    public void shutdown() {
        agentExecutor.shutdownNow();
    }

    /**
     * 执行一次完整协同任务。
     */
    public OrchestrationResult run(AgentContext context) {
        AgentTask task = createTask(context);
        String contextJson = contextJson(context);

        long plannerStart = System.currentTimeMillis();
        PlannerResult plan;
        try {
            plan = planner.plan(context);
        } catch (Exception e) {
            String reason = "Planner 执行失败: " + message(e);
            insertStep(task.getId(), "Planner", AgentStep.STATUS_FAILED,
                    contextJson, reason, elapsed(plannerStart));
            updateTask(task.getId(), ReviewResult.STATUS_FAILED, reason);
            log.error("Planner 执行失败, taskId={}", task.getId(), e);
            return new OrchestrationResult(task.getId(), ReviewResult.STATUS_FAILED, reason, List.of());
        }
        int plannerCost = elapsed(plannerStart);
        insertStep(task.getId(), "Planner",
                plan.manualRequired() ? AgentStep.STATUS_DEGRADED : AgentStep.STATUS_SUCCESS,
                contextJson, plan.summary(), plannerCost);

        List<AgentInvocation> invocations = createAgentSteps(task.getId(), contextJson, plan.agents());
        List<AgentExecution> executions = executeInParallel(invocations, context);
        executions.forEach(this::updateAgentStep);

        List<AgentResult> results = executions.stream().map(AgentExecution::result).toList();
        long reviewStart = System.currentTimeMillis();
        ReviewResult review;
        try {
            review = reviewer.review(context, results, plan.manualRequired());
        } catch (Exception e) {
            review = ReviewResult.failed("Reviewer 执行失败: " + message(e));
            log.error("Reviewer 执行失败, taskId={}", task.getId(), e);
        }
        if (review == null) {
            review = ReviewResult.failed("Reviewer 返回为空");
        }
        int reviewCost = elapsed(reviewStart);
        insertStep(task.getId(), "Reviewer",
                ReviewResult.STATUS_FAILED.equals(review.status())
                        ? AgentStep.STATUS_FAILED : AgentStep.STATUS_SUCCESS,
                contextJson, review.plan(), reviewCost);

        updateTask(task.getId(), review.status(), review.plan());
        log.info("协同任务完成, taskId={}, orderNo={}, status={}",
                task.getId(), context.orderNo(), review.status());
        return new OrchestrationResult(task.getId(), review.status(), review.plan(), executions);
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
            invocations.add(new AgentInvocation(planned.name(), planned.agent(), step.getId()));
        }
        return invocations;
    }

    private List<AgentExecution> executeInParallel(List<AgentInvocation> invocations,
                                                   AgentContext context) {
        List<CompletableFuture<AgentExecution>> futures = invocations.stream()
                .map(invocation -> CompletableFuture
                        .supplyAsync(() -> executeSafely(invocation, context), agentExecutor)
                        .orTimeout(AGENT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                        .handle((execution, throwable) -> throwable == null
                                ? execution
                                : failedExecution(invocation, throwable)))
                .toList();
        CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new)).join();
        return futures.stream().map(CompletableFuture::join).toList();
    }

    private AgentExecution executeSafely(AgentInvocation invocation, AgentContext context) {
        long start = System.currentTimeMillis();
        try {
            AgentResult result = invocation.agent().execute(context);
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

    private void updateAgentStep(AgentExecution execution) {
        AgentStep update = new AgentStep();
        update.setId(execution.stepId());
        update.setStatus(execution.result().degraded()
                ? AgentStep.STATUS_DEGRADED : AgentStep.STATUS_SUCCESS);
        String output = execution.result().rawOutput();
        if (output == null || output.isBlank()) {
            output = execution.errorMessage() != null
                    ? execution.errorMessage() : execution.result().reason();
        }
        update.setOutputResult(output);
        update.setCostMs(execution.costMs());
        agentStepMapper.updateById(update);
    }

    private void insertStep(Long taskId,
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
    }

    private void updateTask(Long taskId, String status, String resultPlan) {
        AgentTask update = new AgentTask();
        update.setId(taskId);
        update.setStatus(status);
        update.setResultPlan(resultPlan);
        agentTaskMapper.updateById(update);
    }

    private String contextJson(AgentContext context) {
        try {
            return objectMapper.writeValueAsString(Map.of(
                    "orderNo", context.orderNo(),
                    "anomalyType", context.anomalyType()));
        } catch (JsonProcessingException e) {
            return "{\"orderNo\":\"" + context.orderNo()
                    + "\",\"anomalyType\":\"" + context.anomalyType() + "\"}";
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

    /**
     * 内部调用信息：Agent + 已创建的 stepId。
     */
    private record AgentInvocation(String agentName, BaseAgent agent, Long stepId) {
    }
}
