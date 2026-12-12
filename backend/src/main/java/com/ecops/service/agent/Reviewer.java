package com.ecops.service.agent;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 仲裁器：按代码规则从所有 AgentResult 中选出最终动作。
 * <p>优先级依据宪法“库存不足时调拨优先于退款”与 README“调拨 &gt; 改发 &gt; 退款”：</p>
 * <ol>
 *   <li>BLOCK_ACTION：资金安全阻断最高；</li>
 *   <li>TRANSFER_STOCK：库存不足时调拨优先于退款与改发；</li>
 *   <li>LOCK_STOCK：锁定库存；</li>
 *   <li>INTERCEPT：物流拦截；</li>
 *   <li>RESEND：补发优先于取消订单；</li>
 *   <li>REFUND_MONEY：退款；</li>
 *   <li>CHANGE_ADDRESS：修正地址；</li>
 *   <li>CANCEL_ORDER：取消订单；</li>
 *   <li>ISSUE_COUPON：客服兜底补偿；</li>
 *   <li>REPLY_USER：安抚回复。</li>
 * </ol>
 * <p>无有效结果或 Planner 标记人工介入时输出 PENDING_MANUAL。</p>
 */
@Service
public class Reviewer {

    private static final Logger log = LoggerFactory.getLogger(Reviewer.class);

    private static final Map<String, Integer> ACTION_PRIORITY = Map.of(
            "BLOCK_ACTION", 100,
            "TRANSFER_STOCK", 90,
            "LOCK_STOCK", 80,
            "INTERCEPT", 70,
            "RESEND", 60,
            "REFUND_MONEY", 50,
            "CHANGE_ADDRESS", 40,
            "CANCEL_ORDER", 30,
            "ISSUE_COUPON", 20,
            "REPLY_USER", 10);

    private static final Map<String, String> RULE_TEXT = Map.of(
            "BLOCK_ACTION", "资金安全优先：BLOCK_ACTION 最高",
            "TRANSFER_STOCK", "库存准确优先：库存不足时调拨优先于退款与改发",
            "LOCK_STOCK", "库存准确优先：锁定库存",
            "INTERCEPT", "物流异常优先：先拦截再处理",
            "RESEND", "履约时效优先：补发优先于取消订单",
            "REFUND_MONEY", "资金安全优先：退款操作",
            "CHANGE_ADDRESS", "履约优先：优先修正收货地址",
            "CANCEL_ORDER", "履约时效优先：补发优先于取消订单",
            "ISSUE_COUPON", "客服兜底：发券补偿不得覆盖前序动作",
            "REPLY_USER", "客服兜底：以安抚回复为主");

    private final ObjectMapper objectMapper;

    public Reviewer(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * 对所有 Agent 结果进行代码规则仲裁。
     */
    public ReviewResult review(AgentContext context, List<AgentResult> results, boolean manualRequired) {
        List<AgentResult> safeResults = results == null
                ? List.of()
                : results.stream().filter(Objects::nonNull).toList();

        if (manualRequired) {
            return ReviewResult.pending(buildPendingPlan(context, safeResults,
                    "Planner 未识别异常类型，已回退全量 Agent，需人工介入"));
        }

        List<AgentResult> validResults = safeResults.stream()
                .filter(result -> !result.degraded())
                .toList();
        if (validResults.isEmpty()) {
            return ReviewResult.pending(buildPendingPlan(context, safeResults,
                    "所有 Agent 均降级或无有效建议，代码规则无法仲裁，需人工介入"));
        }

        AgentResult selected = validResults.stream()
                .max(Comparator.comparingInt(result ->
                        ACTION_PRIORITY.getOrDefault(result.action(), Integer.MIN_VALUE)))
                .orElse(null);
        if (selected == null || !ACTION_PRIORITY.containsKey(selected.action())) {
            return ReviewResult.pending(buildPendingPlan(context, safeResults,
                    "存在代码规则未覆盖的动作，需人工介入"));
        }

        String rule = RULE_TEXT.getOrDefault(selected.action(), "按既定动作优先级");
        String plan = buildPlan(context, safeResults, selected, rule);
        log.info("Reviewer 仲裁完成, orderNo={}, action={}, rule={}",
                context.orderNo(), selected.action(), rule);
        return ReviewResult.success(plan, selected.action(), selected.params(), rule);
    }

    private String buildPlan(AgentContext context,
                             List<AgentResult> results,
                             AgentResult selected,
                             String rule) {
        StringBuilder plan = new StringBuilder();
        plan.append("订单：").append(context.orderNo())
                .append("；异常：").append(context.anomalyType()).append("\n");
        plan.append("最终动作：").append(selected.action()).append("\n");
        plan.append("参数：").append(toJson(selected.params())).append("\n");
        plan.append("理由：").append(selected.reason()).append("\n");
        plan.append("仲裁依据：").append(rule).append("\n");
        plan.append("各 Agent 建议：\n");
        appendResults(plan, results);
        return plan.toString();
    }

    private String buildPendingPlan(AgentContext context, List<AgentResult> results, String reason) {
        StringBuilder plan = new StringBuilder();
        plan.append("订单：").append(context.orderNo())
                .append("；异常：").append(context.anomalyType()).append("\n");
        plan.append("仲裁结果：PENDING_MANUAL\n");
        plan.append("原因：").append(reason).append("\n");
        plan.append("各 Agent 建议：\n");
        appendResults(plan, results);
        return plan.toString();
    }

    private void appendResults(StringBuilder plan, List<AgentResult> results) {
        if (results.isEmpty()) {
            plan.append("- 无\n");
            return;
        }
        for (AgentResult result : results) {
            plan.append("- ").append(result.action())
                    .append("（").append(result.reason())
                    .append("；confidence=").append(result.confidence()).append("）");
            if (result.degraded()) {
                plan.append(" [DEGRADED]");
            }
            plan.append("\n");
        }
    }

    private String toJson(Map<String, Object> params) {
        try {
            return objectMapper.writeValueAsString(params);
        } catch (JsonProcessingException e) {
            return String.valueOf(params);
        }
    }
}
