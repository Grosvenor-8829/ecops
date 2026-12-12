package com.ecops.service.agent;

/**
 * 单个 Agent 的执行结果。
 *
 * @param stepId       {@code agent_step} 主键
 * @param agentName    Agent 名称
 * @param result       Agent 结果
 * @param costMs       执行耗时（毫秒）
 * @param errorMessage 异常或超时信息，正常时为 {@code null}
 */
public record AgentExecution(Long stepId,
                             String agentName,
                             AgentResult result,
                             int costMs,
                             String errorMessage) {
}
