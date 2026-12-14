package com.ecops.service.agent;

/**
 * 执行 Agent 统一接口。
 * <p>固定 6 个执行 Agent：OrderAgent、InventoryAgent、LogisticsAgent、RiskAgent、ServiceAgent、ProductOpsAgent。</p>
 */
public interface BaseAgent {

    /**
     * 执行 Agent 协同逻辑。
     *
     * @param context 异常单上下文
     * @return Agent 结果
     */
    AgentResult execute(AgentContext context);
}
