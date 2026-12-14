package com.ecops.service.agent;

import java.util.Locale;

/**
 * Agent 执行上下文。
 *
 * @param taskId      任务 ID；Planner/Reviewer 可为 {@code null}
 * @param stepId      当前步骤 ID，用于 tool_call_log；Planner/Reviewer 可为 {@code null}
 * @param orderNo     订单号；运营诊断时可使用占位值 {@code OPERATION}
 * @param anomalyType 异常类型 E1~E5；运营诊断时可使用占位值 {@code T5}
 * @param taskType    任务类型：ANOMALY / OPERATION_DIAGNOSIS
 * @param goal        运营诊断目标（仅 OPERATION_DIAGNOSIS 使用）
 * @param scope       运营诊断范围（仅 OPERATION_DIAGNOSIS 使用）
 */
public record AgentContext(Long taskId,
                           Long stepId,
                           String orderNo,
                           String anomalyType,
                           String taskType,
                           String goal,
                           String scope) {

    /** 任务类型：异常协同 */
    public static final String TASK_TYPE_ANOMALY = "ANOMALY";
    /** 任务类型：运营诊断（T5） */
    public static final String TASK_TYPE_OPERATION_DIAGNOSIS = "OPERATION_DIAGNOSIS";

    /** 运营诊断任务在 agent_task 中的约定占位订单号 */
    public static final String PLACEHOLDER_ORDER_NO = "OPERATION";
    /** 运营诊断任务在 agent_task 中的约定占位异常类型 */
    public static final String PLACEHOLDER_ANOMALY_TYPE = "T5";

    /**
     * Planner/Reviewer 及单测使用的简化构造（默认 ANOMALY 任务）。
     */
    public AgentContext(String orderNo, String anomalyType) {
        this(null, null, orderNo, anomalyType, TASK_TYPE_ANOMALY, null, null);
    }

    /**
     * 兼容原有 4 参数构造（默认 ANOMALY 任务）。
     */
    public AgentContext(Long taskId, Long stepId, String orderNo, String anomalyType) {
        this(taskId, stepId, orderNo, anomalyType, TASK_TYPE_ANOMALY, null, null);
    }

    /**
     * 创建 T5 运营诊断上下文：orderNo/anomalyType 使用占位值 OPERATION / T5。
     */
    public static AgentContext operationDiagnosis(String goal, String scope) {
        return new AgentContext(null, null, PLACEHOLDER_ORDER_NO, PLACEHOLDER_ANOMALY_TYPE,
                TASK_TYPE_OPERATION_DIAGNOSIS, goal, scope);
    }

    public AgentContext {
        String normalizedType = taskType == null || taskType.isBlank()
                ? TASK_TYPE_ANOMALY
                : taskType.trim().toUpperCase(Locale.ROOT);
        if (!TASK_TYPE_ANOMALY.equals(normalizedType)
                && !TASK_TYPE_OPERATION_DIAGNOSIS.equals(normalizedType)) {
            throw new IllegalArgumentException("非法 taskType: " + taskType);
        }
        taskType = normalizedType;

        if (TASK_TYPE_ANOMALY.equals(taskType)) {
            if (orderNo == null || orderNo.isBlank()) {
                throw new IllegalArgumentException("orderNo 不能为空");
            }
            if (anomalyType == null || anomalyType.isBlank()) {
                throw new IllegalArgumentException("anomalyType 不能为空");
            }
            orderNo = orderNo.trim();
            anomalyType = anomalyType.trim();
        } else {
            orderNo = orderNo == null || orderNo.isBlank()
                    ? PLACEHOLDER_ORDER_NO : orderNo.trim();
            anomalyType = anomalyType == null || anomalyType.isBlank()
                    ? PLACEHOLDER_ANOMALY_TYPE : anomalyType.trim();
        }
        goal = goal == null ? null : goal.trim();
        scope = scope == null ? null : scope.trim();
    }

    /**
     * 是否为 T5 运营诊断任务。
     */
    public boolean isOperationDiagnosis() {
        return TASK_TYPE_OPERATION_DIAGNOSIS.equals(taskType);
    }

    /**
     * 为单个 Agent 步骤派生上下文，保留 taskType/goal/scope。
     */
    public AgentContext withStep(Long newTaskId, Long newStepId) {
        return new AgentContext(newTaskId, newStepId, orderNo, anomalyType, taskType, goal, scope);
    }
}
