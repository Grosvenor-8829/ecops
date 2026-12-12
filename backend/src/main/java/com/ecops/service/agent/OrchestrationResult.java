package com.ecops.service.agent;

import java.util.List;

/**
 * 一次协同任务的最终结果。
 *
 * @param taskId     {@code agent_task} 主键
 * @param status     SUCCESS / FAILED / PENDING_MANUAL
 * @param resultPlan 最终仲裁方案
 * @param executions 各 Agent 执行结果
 */
public record OrchestrationResult(Long taskId,
                                  String status,
                                  String resultPlan,
                                  List<AgentExecution> executions) {
}
