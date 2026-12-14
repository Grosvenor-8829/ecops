package com.ecops.service.agent;

import com.ecops.entity.AgentApproval;
import com.ecops.entity.AgentStep;
import com.ecops.entity.AgentTask;
import com.ecops.mapper.AgentStepMapper;
import com.ecops.mapper.AgentTaskMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Orchestrator 单元测试：模拟 E1 异常订单，验证并行执行、步骤落库与降级不中断。
 */
class OrchestratorTest {

    private Planner planner;
    private Reviewer reviewer;
    private ApprovalService approvalService;
    private AgentTaskMapper agentTaskMapper;
    private AgentStepMapper agentStepMapper;
    private AgentEventPublisher eventPublisher;
    private Orchestrator orchestrator;

    @BeforeEach
    void setUp() {
        planner = mock(Planner.class);
        reviewer = mock(Reviewer.class);
        approvalService = mock(ApprovalService.class);
        agentTaskMapper = mock(AgentTaskMapper.class);
        agentStepMapper = mock(AgentStepMapper.class);
        eventPublisher = mock(AgentEventPublisher.class);

        BaseAgent orderAgent = context -> new AgentResult("CHANGE_ADDRESS",
                Map.of("receiverAddress", "新地址"), "地址异常", 0.8, "raw-order");
        BaseAgent inventoryAgent = context -> new AgentResult("TRANSFER_STOCK",
                Map.of("skuId", 1001), "库存不足", 0.8, "raw-inventory");
        BaseAgent riskAgent = context -> AgentResult.fallback("LLM解析失败", "bad-llm-json");
        BaseAgent serviceAgent = context -> new AgentResult("ISSUE_COUPON",
                Map.of("amount", 10), "客服补偿", 0.8, "raw-service");

        List<PlannedAgent> plannedAgents = List.of(
                new PlannedAgent("OrderAgent", orderAgent),
                new PlannedAgent("InventoryAgent", inventoryAgent),
                new PlannedAgent("RiskAgent", riskAgent),
                new PlannedAgent("ServiceAgent", serviceAgent));

        when(planner.plan(any(AgentContext.class))).thenReturn(
                new PlannerResult("E1", plannedAgents, false, "匹配模板 E1"));
        when(reviewer.review(any(AgentContext.class), anyList(), eq(false))).thenReturn(
                ReviewResult.success("最终方案：TRANSFER_STOCK", "TRANSFER_STOCK",
                        Map.of("skuId", 1001), "库存准确优先"));

        when(agentTaskMapper.insert(any(AgentTask.class))).thenAnswer(invocation -> {
            AgentTask task = invocation.getArgument(0);
            task.setId(1L);
            return 1;
        });

        AtomicLong stepSequence = new AtomicLong(10);
        when(agentStepMapper.insert(any(AgentStep.class))).thenAnswer(invocation -> {
            AgentStep step = invocation.getArgument(0);
            step.setId(stepSequence.getAndIncrement());
            return 1;
        });

        orchestrator = new Orchestrator(planner, reviewer, approvalService,
                agentTaskMapper, agentStepMapper, new ObjectMapper(), eventPublisher);
    }

    @AfterEach
    void tearDown() {
        orchestrator.shutdown();
    }

    @Test
    void shouldRunE1AndPersistStepsAndPlanWithoutInterruption() {
        OrchestrationResult result = orchestrator.run(new AgentContext("EC-E1-001", "E1"));

        assertEquals(1L, result.taskId());
        assertEquals("SUCCESS", result.status());
        assertFalse(result.resultPlan().isBlank());
        assertEquals(4, result.executions().size());

        ArgumentCaptor<AgentStep> insertCaptor = ArgumentCaptor.forClass(AgentStep.class);
        verify(agentStepMapper, atLeast(4)).insert(insertCaptor.capture());
        List<AgentStep> insertedSteps = insertCaptor.getAllValues();
        assertTrue(insertedSteps.size() >= 4);
        assertTrue(insertedSteps.stream().anyMatch(step -> "Planner".equals(step.getAgentName())));
        assertTrue(insertedSteps.stream().anyMatch(step -> "OrderAgent".equals(step.getAgentName())));
        assertTrue(insertedSteps.stream().anyMatch(step -> "InventoryAgent".equals(step.getAgentName())));
        assertTrue(insertedSteps.stream().anyMatch(step -> "RiskAgent".equals(step.getAgentName())));
        assertTrue(insertedSteps.stream().anyMatch(step -> "ServiceAgent".equals(step.getAgentName())));
        assertTrue(insertedSteps.stream().anyMatch(step -> "Reviewer".equals(step.getAgentName())));

        AgentStep riskStep = insertedSteps.stream()
                .filter(step -> "RiskAgent".equals(step.getAgentName()))
                .findFirst()
                .orElseThrow();
        ArgumentCaptor<AgentStep> updateCaptor = ArgumentCaptor.forClass(AgentStep.class);
        verify(agentStepMapper, atLeast(4)).updateById(updateCaptor.capture());
        AgentStep riskUpdate = updateCaptor.getAllValues().stream()
                .filter(step -> riskStep.getId().equals(step.getId()))
                .findFirst()
                .orElseThrow();
        assertEquals(AgentStep.STATUS_DEGRADED, riskUpdate.getStatus());
        assertEquals("bad-llm-json", riskUpdate.getOutputResult());

        ArgumentCaptor<AgentTask> taskCaptor = ArgumentCaptor.forClass(AgentTask.class);
        verify(agentTaskMapper).updateById(taskCaptor.capture());
        AgentTask updatedTask = taskCaptor.getValue();
        assertEquals(AgentTask.STATUS_SUCCESS, updatedTask.getStatus());
        assertNotNull(updatedTask.getResultPlan());
        assertFalse(updatedTask.getResultPlan().isBlank());

        verify(reviewer).review(any(AgentContext.class), anyList(), eq(false));
        verify(eventPublisher, atLeast(4))
                .publishStep(eq(1L), any(), anyString(), anyString(), anyString());
        verify(eventPublisher).publishDone(eq(1L), eq("SUCCESS"), anyString());
    }

    @Test
    void shouldCreateApprovalAndMarkTaskPendingManualWhenApprovalRequired() {
        when(reviewer.review(any(AgentContext.class), anyList(), eq(false))).thenReturn(
                ReviewResult.success("最终方案：TRANSFER_STOCK", "TRANSFER_STOCK",
                        Map.of("skuId", 1001), "库存准确优先",
                        true, "STOCK_VS_REFUND", "调拨与退款冲突"));

        AgentApproval approval = new AgentApproval();
        approval.setActionId("AP-1");
        approval.setTaskId(1L);
        approval.setActionType("TRANSFER_STOCK");
        approval.setStatus(AgentApproval.STATUS_PENDING);
        when(approvalService.createPending(eq(1L), eq("EC-E1-001"), eq("TRANSFER_STOCK"),
                any(), eq("STOCK_VS_REFUND"), anyString())).thenReturn(approval);

        OrchestrationResult result = orchestrator.run(new AgentContext("EC-E1-001", "E1"));

        assertEquals("PENDING_MANUAL", result.status());
        assertTrue(result.resultPlan().contains("AP-1"));

        ArgumentCaptor<AgentTask> taskCaptor = ArgumentCaptor.forClass(AgentTask.class);
        verify(agentTaskMapper).updateById(taskCaptor.capture());
        assertEquals(AgentTask.STATUS_PENDING_MANUAL, taskCaptor.getValue().getStatus());
        verify(approvalService).createPending(eq(1L), eq("EC-E1-001"), eq("TRANSFER_STOCK"),
                any(), eq("STOCK_VS_REFUND"), anyString());
        verify(eventPublisher).publishDone(eq(1L), eq("PENDING_MANUAL"), eq("任务完成，待人工审批"));
    }

    @Test
    void shouldNotCreateApprovalForOperationDiagnosis() {
        AtomicReference<AgentContext> capturedContext = new AtomicReference<>();
        BaseAgent productOpsAgent = context -> {
            capturedContext.set(context);
            return new AgentResult("SUGGEST_PRICE",
                    Map.of("skuId", 1001, "suggestedPrice", 89.0), "建议调价", 0.8, "raw-ops");
        };
        BaseAgent inventoryAgent = context -> new AgentResult("REPLENISH_STOCK",
                Map.of("skuId", 1001, "qty", 10), "建议补货", 0.8, "raw-inventory");

        when(planner.plan(any(AgentContext.class))).thenReturn(
                new PlannerResult("T5", List.of(
                        new PlannedAgent("ProductOpsAgent", productOpsAgent),
                        new PlannedAgent("InventoryAgent", inventoryAgent)),
                        false, "匹配模板 T5（运营诊断）"));
        // 即使 Reviewer 返回 approvalRequired=true，T5 路径也不得创建待审批写操作
        when(reviewer.review(any(AgentContext.class), anyList(), eq(false))).thenReturn(
                ReviewResult.success("最终方案：SUGGEST_PRICE", "SUGGEST_PRICE",
                        Map.of("skuId", 1001), "运营建议", true,
                        ReviewResult.CONFLICT_NONE, ""));

        OrchestrationResult result = orchestrator.run(
                AgentContext.operationDiagnosis("提升数码影音销量", "数码影音"));

        assertEquals("SUCCESS", result.status());
        verifyNoInteractions(approvalService);

        AgentContext stepContext = capturedContext.get();
        assertNotNull(stepContext);
        assertEquals(AgentContext.TASK_TYPE_OPERATION_DIAGNOSIS, stepContext.taskType());
        assertEquals("OPERATION", stepContext.orderNo());
        assertEquals("T5", stepContext.anomalyType());
        assertEquals("提升数码影音销量", stepContext.goal());
        assertEquals("数码影音", stepContext.scope());
        assertEquals(1L, stepContext.taskId());
        assertNotNull(stepContext.stepId());

        ArgumentCaptor<AgentTask> insertCaptor = ArgumentCaptor.forClass(AgentTask.class);
        verify(agentTaskMapper).insert(insertCaptor.capture());
        assertEquals("OPERATION", insertCaptor.getValue().getOrderNo());
        assertEquals("T5", insertCaptor.getValue().getAnomalyType());

        ArgumentCaptor<AgentTask> updateCaptor = ArgumentCaptor.forClass(AgentTask.class);
        verify(agentTaskMapper).updateById(updateCaptor.capture());
        assertEquals(AgentTask.STATUS_SUCCESS, updateCaptor.getValue().getStatus());

        ArgumentCaptor<AgentStep> stepCaptor = ArgumentCaptor.forClass(AgentStep.class);
        verify(agentStepMapper, atLeast(4)).insert(stepCaptor.capture());
        assertTrue(stepCaptor.getAllValues().stream()
                .anyMatch(step -> "ProductOpsAgent".equals(step.getAgentName())));
    }
}
