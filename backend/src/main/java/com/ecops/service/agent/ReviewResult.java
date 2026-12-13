package com.ecops.service.agent;

import java.util.Map;

/**
 * Reviewer 仲裁结果。
 *
 * @param status           SUCCESS / PENDING_MANUAL / FAILED
 * @param plan             最终方案，写入 {@code agent_task.result_plan}
 * @param selectedAction   选中的动作
 * @param selectedParams   选中动作的参数
 * @param rule             仲裁依据
 * @param approvalRequired 是否必须先经人工审批才能执行
 * @param conflictType     命中的冲突规则类型；未冲突为 NONE
 * @param conflictReason   冲突说明，供计划展示与审批记录使用
 */
public record ReviewResult(String status,
                           String plan,
                           String selectedAction,
                           Map<String, Object> selectedParams,
                           String rule,
                           boolean approvalRequired,
                           String conflictType,
                           String conflictReason) {

    public static final String STATUS_SUCCESS = "SUCCESS";
    public static final String STATUS_PENDING_MANUAL = "PENDING_MANUAL";
    public static final String STATUS_FAILED = "FAILED";

    /** 未命中冲突规则 */
    public static final String CONFLICT_NONE = "NONE";

    public static ReviewResult success(String plan,
                                       String action,
                                       Map<String, Object> params,
                                       String rule) {
        return success(plan, action, params, rule, false, CONFLICT_NONE, "");
    }

    public static ReviewResult success(String plan,
                                       String action,
                                       Map<String, Object> params,
                                       String rule,
                                       boolean approvalRequired,
                                       String conflictType,
                                       String conflictReason) {
        return new ReviewResult(STATUS_SUCCESS, plan, action,
                params == null ? Map.of() : params, rule,
                approvalRequired,
                conflictType == null ? CONFLICT_NONE : conflictType,
                conflictReason == null ? "" : conflictReason);
    }

    public static ReviewResult pending(String plan) {
        return new ReviewResult(STATUS_PENDING_MANUAL, plan, null, Map.of(), "需人工介入",
                false, CONFLICT_NONE, "需人工介入");
    }

    public static ReviewResult failed(String reason) {
        return new ReviewResult(STATUS_FAILED, reason, null, Map.of(), "Reviewer 异常",
                false, CONFLICT_NONE, reason);
    }
}
