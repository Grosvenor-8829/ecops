package com.ecops.service.agent;

/**
 * Planner 选出的待执行 Agent。
 *
 * @param name  Agent 名称，用于 {@code agent_step.agent_name}
 * @param agent Agent 实例
 */
public record PlannedAgent(String name, BaseAgent agent) {
}
