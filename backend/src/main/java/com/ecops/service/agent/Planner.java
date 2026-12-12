package com.ecops.service.agent;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 规划器：按异常类型选择需要调用的执行 Agent。
 * <p>固定 5 个执行 Agent，模板如下：</p>
 * <ul>
 *   <li>E1：OrderAgent、InventoryAgent、RiskAgent、ServiceAgent</li>
 *   <li>E2：OrderAgent、LogisticsAgent、ServiceAgent</li>
 *   <li>E3：OrderAgent、LogisticsAgent、ServiceAgent</li>
 *   <li>E4：OrderAgent、LogisticsAgent、ServiceAgent</li>
 *   <li>E5：OrderAgent、InventoryAgent、RiskAgent、ServiceAgent</li>
 *   <li>未知：全量 5 个 Agent，并标记人工介入</li>
 * </ul>
 */
@Service
public class Planner {

    private static final Logger log = LoggerFactory.getLogger(Planner.class);

    private final List<PlannedAgent> allAgents;
    private final Map<String, List<PlannedAgent>> templates;

    public Planner(OrderAgent orderAgent,
                   InventoryAgent inventoryAgent,
                   LogisticsAgent logisticsAgent,
                   RiskAgent riskAgent,
                   ServiceAgent serviceAgent) {
        PlannedAgent order = new PlannedAgent("OrderAgent", orderAgent);
        PlannedAgent inventory = new PlannedAgent("InventoryAgent", inventoryAgent);
        PlannedAgent logistics = new PlannedAgent("LogisticsAgent", logisticsAgent);
        PlannedAgent risk = new PlannedAgent("RiskAgent", riskAgent);
        PlannedAgent service = new PlannedAgent("ServiceAgent", serviceAgent);

        this.allAgents = List.of(order, inventory, logistics, risk, service);
        this.templates = Map.of(
                "E1", List.of(order, inventory, risk, service),
                "E2", List.of(order, logistics, service),
                "E3", List.of(order, logistics, service),
                "E4", List.of(order, logistics, service),
                "E5", List.of(order, inventory, risk, service));
    }

    /**
     * 按异常类型选择 Agent；无法识别时回退全量 5 个并标记人工介入。
     */
    public PlannerResult plan(AgentContext context) {
        String anomalyType = context.anomalyType().trim().toUpperCase(Locale.ROOT);
        List<PlannedAgent> agents = templates.get(anomalyType);
        if (agents == null) {
            String summary = "未识别异常类型 " + anomalyType + "，回退全量 5 个 Agent 并标记人工介入";
            log.warn("Planner 未识别异常类型, orderNo={}, anomalyType={}", context.orderNo(), anomalyType);
            return new PlannerResult("UNKNOWN", allAgents, true, summary);
        }
        String names = String.join(", ", agents.stream().map(PlannedAgent::name).toList());
        String summary = "匹配模板 " + anomalyType + "，调用 Agent: " + names;
        log.info("Planner 匹配模板, orderNo={}, template={}", context.orderNo(), anomalyType);
        return new PlannerResult(anomalyType, agents, false, summary);
    }
}
