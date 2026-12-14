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
import java.util.Set;

/**
 * 仲裁器：按纯 Java 代码规则检测冲突并选出最终动作。
 *
 * <p>冲突规则按以下显式顺序匹配，命中即停止（对应 docs/rules/arbitration-rules.md）：</p>
 * <ol>
 *   <li>FUND_SAFETY：BLOCK_ACTION 与调拨/退款/补发/取消/锁定/拦截冲突；</li>
 *   <li>STOCK_VS_REFUND：调拨优先于退款；</li>
 *   <li>STOCK_VS_LOGISTICS：调拨优先于改发；</li>
 *   <li>RESEND_VS_CANCEL：补发优先于取消订单；</li>
 *   <li>COUPON_FALLBACK：发券补偿不得覆盖前序阻断动作。</li>
 * </ol>
 *
 * <p>未命中冲突规则时，按动作优先级选出最终动作。库存/物流/资金相关写操作
 * 需要人工审批；地址修改、发券补偿、安抚回复直接结束，不进入审批。</p>
 */
@Service
public class Reviewer {

    private static final Logger log = LoggerFactory.getLogger(Reviewer.class);

    private static final Map<String, Integer> ACTION_PRIORITY = Map.ofEntries(
            Map.entry("BLOCK_ACTION", 100),
            Map.entry("TRANSFER_STOCK", 90),
            Map.entry("REPLENISH_STOCK", 85),
            Map.entry("LOCK_STOCK", 80),
            Map.entry("INTERCEPT", 70),
            Map.entry("RESEND", 60),
            Map.entry("REFUND_MONEY", 50),
            Map.entry("CHANGE_ADDRESS", 40),
            Map.entry("CANCEL_ORDER", 30),
            Map.entry("ISSUE_COUPON", 20),
            Map.entry("REPLY_USER", 10),
            Map.entry("SUGGEST_LISTING", 6),
            Map.entry("SUGGEST_PRICE", 5),
            Map.entry("SUGGEST_COUPON", 4),
            Map.entry("SUGGEST_CATEGORY", 3),
            Map.entry("GENERATE_COPY", 2));

    private static final Map<String, String> RULE_TEXT = Map.ofEntries(
            Map.entry("BLOCK_ACTION", "资金安全优先：BLOCK_ACTION 最高"),
            Map.entry("TRANSFER_STOCK", "库存准确优先：库存不足时调拨优先于退款与改发"),
            Map.entry("REPLENISH_STOCK", "库存准确优先：补货/调拨优先于退款与改发"),
            Map.entry("LOCK_STOCK", "库存准确优先：锁定库存"),
            Map.entry("INTERCEPT", "物流异常优先：先拦截再处理"),
            Map.entry("RESEND", "履约时效优先：补发优先于取消订单"),
            Map.entry("REFUND_MONEY", "资金安全优先：退款操作"),
            Map.entry("CHANGE_ADDRESS", "履约优先：优先修正收货地址"),
            Map.entry("CANCEL_ORDER", "履约时效优先：补发优先于取消订单"),
            Map.entry("ISSUE_COUPON", "资金/补偿类写操作：发券补偿需人工审批，不得覆盖前序动作"),
            Map.entry("REPLY_USER", "客服兜底：以安抚回复为主"),
            Map.entry("SUGGEST_LISTING", "运营建议：上下架建议（不进入审批）"),
            Map.entry("SUGGEST_PRICE", "运营建议：调价建议（不进入审批）"),
            Map.entry("SUGGEST_COUPON", "运营建议：优惠券投放建议（不进入审批）"),
            Map.entry("SUGGEST_CATEGORY", "运营建议：分类建议（不进入审批）"),
            Map.entry("GENERATE_COPY", "运营建议：文案草稿（不进入审批）"));

    /**
     * 需要人工审批的动作集合：库存、物流、资金/补偿类写操作。
     * <p>ISSUE_COUPON（发券）属于资金/补偿类写操作，进入人工审批；
     * ProductOpsAgent 的 SUGGEST_* / GENERATE_COPY 不进入审批。</p>
     */
    private static final Set<String> APPROVAL_ACTIONS = Set.of(
            "BLOCK_ACTION", "TRANSFER_STOCK", "REPLENISH_STOCK", "LOCK_STOCK",
            "INTERCEPT", "RESEND", "REFUND_MONEY", "CANCEL_ORDER", "ISSUE_COUPON");

    /** ProductOpsAgent 建议类动作（仅输出建议/草稿，不得覆盖前四类结论，不进入审批） */
    private static final Set<String> PRODUCT_OPS_ACTIONS = Set.of(
            "SUGGEST_LISTING", "SUGGEST_PRICE", "REPLENISH_STOCK",
            "SUGGEST_COUPON", "SUGGEST_CATEGORY", "GENERATE_COPY");

    private final ObjectMapper objectMapper;

    public Reviewer(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * 对所有 Agent 结果进行代码规则冲突检测与仲裁。
     */
    public ReviewResult review(AgentContext context, List<AgentResult> results, boolean manualRequired) {
        List<AgentResult> safeResults = results == null
                ? List.of()
                : results.stream().filter(Objects::nonNull).toList();

        if (context.isOperationDiagnosis()) {
            return reviewOperationDiagnosis(context, safeResults);
        }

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

        Conflict conflict = detectConflict(validResults);
        AgentResult selected;
        String rule;
        String conflictType;
        String conflictReason;

        if (conflict != null) {
            selected = findByAction(validResults, conflict.winnerAction());
            if (selected == null) {
                return ReviewResult.pending(buildPendingPlan(context, safeResults,
                        "冲突规则命中的动作无有效结果，需人工介入"));
            }
            rule = conflict.rule();
            conflictType = conflict.type();
            conflictReason = conflict.reason();
        } else {
            selected = validResults.stream()
                    .max(Comparator.comparingInt(result ->
                            ACTION_PRIORITY.getOrDefault(result.action(), Integer.MIN_VALUE)))
                    .orElse(null);
            if (selected == null || !ACTION_PRIORITY.containsKey(selected.action())) {
                return ReviewResult.pending(buildPendingPlan(context, safeResults,
                        "存在代码规则未覆盖的动作，需人工介入"));
            }
            rule = RULE_TEXT.getOrDefault(selected.action(), "按既定动作优先级");
            conflictType = ReviewResult.CONFLICT_NONE;
            conflictReason = "";
        }

        boolean approvalRequired = APPROVAL_ACTIONS.contains(selected.action());
        String plan = buildPlan(context, safeResults, selected, rule,
                conflictType, conflictReason, approvalRequired);
        log.info("Reviewer 仲裁完成, orderNo={}, action={}, conflict={}, approvalRequired={}",
                context.orderNo(), selected.action(), conflictType, approvalRequired);
        return ReviewResult.success(plan, selected.action(), selected.params(), rule,
                approvalRequired, conflictType, conflictReason);
    }

    /**
     * 按显式顺序检测冲突规则，多个规则命中时以先匹配者为准。
     */
    private Conflict detectConflict(List<AgentResult> validResults) {
        boolean hasBlockAction = has(validResults, "BLOCK_ACTION");
        if (hasBlockAction && hasAny(validResults,
                "TRANSFER_STOCK", "REFUND_MONEY", "RESEND",
                "CANCEL_ORDER", "LOCK_STOCK", "INTERCEPT")) {
            return new Conflict("FUND_SAFETY", "BLOCK_ACTION",
                    "资金安全优先：BLOCK_ACTION 优先于调拨/退款/补发/取消");
        }
        if (has(validResults, "TRANSFER_STOCK") && has(validResults, "REFUND_MONEY")) {
            return new Conflict("STOCK_VS_REFUND", "TRANSFER_STOCK",
                    "库存准确优先：调拨优先于退款");
        }
        if (has(validResults, "TRANSFER_STOCK") && has(validResults, "RESEND")) {
            return new Conflict("STOCK_VS_LOGISTICS", "TRANSFER_STOCK",
                    "库存准确优先：调拨优先于改发");
        }
        if (has(validResults, "RESEND") && has(validResults, "CANCEL_ORDER")) {
            return new Conflict("RESEND_VS_CANCEL", "RESEND",
                    "履约时效优先：补发优先于取消订单");
        }
        if (has(validResults, "ISSUE_COUPON") && hasOtherApprovalAction(validResults)) {
            AgentResult winner = validResults.stream()
                    .filter(result -> !"ISSUE_COUPON".equals(result.action()))
                    .max(Comparator.comparingInt(result ->
                            ACTION_PRIORITY.getOrDefault(result.action(), Integer.MIN_VALUE)))
                    .orElse(null);
            if (winner != null) {
                return new Conflict("COUPON_FALLBACK", winner.action(),
                        "客服兜底：发券补偿不得覆盖前序动作");
            }
        }
        return null;
    }

    private boolean has(List<AgentResult> results, String action) {
        return results.stream().anyMatch(result -> action.equals(result.action()));
    }

    private boolean hasAny(List<AgentResult> results, String... actions) {
        for (String action : actions) {
            if (has(results, action)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasOtherApprovalAction(List<AgentResult> results) {
        return results.stream()
                .map(AgentResult::action)
                .anyMatch(action -> APPROVAL_ACTIONS.contains(action) && !"ISSUE_COUPON".equals(action));
    }

    /**
     * T5 运营诊断：仅采纳 ProductOpsAgent 建议/草稿，不进入审批、不执行写操作。
     */
    private ReviewResult reviewOperationDiagnosis(AgentContext context, List<AgentResult> results) {
        List<AgentResult> validResults = results.stream()
                .filter(result -> !result.degraded())
                .toList();
        List<AgentResult> suggestionResults = validResults.stream()
                .filter(result -> PRODUCT_OPS_ACTIONS.contains(result.action()))
                .toList();
        if (suggestionResults.isEmpty()) {
            return ReviewResult.pending(buildPendingPlan(context, results,
                    "未获得 ProductOpsAgent 有效运营建议，需人工介入"));
        }
        AgentResult selected = suggestionResults.stream()
                .max(Comparator.comparingInt(result ->
                        ACTION_PRIORITY.getOrDefault(result.action(), Integer.MIN_VALUE)))
                .orElseThrow();
        String rule = "运营建议：ProductOps 建议优先级最低，仅输出建议/草稿，不覆盖资金/库存/履约/客户体验结论，不进入审批";
        String plan = buildPlan(context, results, selected, rule,
                ReviewResult.CONFLICT_NONE, "", false);
        log.info("ProductOps 运营诊断仲裁完成, goal={}, action={}", context.goal(), selected.action());
        return ReviewResult.success(plan, selected.action(), selected.params(), rule,
                false, ReviewResult.CONFLICT_NONE, "");
    }

    private AgentResult findByAction(List<AgentResult> results, String action) {
        return results.stream()
                .filter(result -> action.equals(result.action()))
                .findFirst()
                .orElse(null);
    }

    private String buildPlan(AgentContext context,
                             List<AgentResult> results,
                             AgentResult selected,
                             String rule,
                             String conflictType,
                             String conflictReason,
                             boolean approvalRequired) {
        StringBuilder plan = new StringBuilder();
        plan.append("订单：").append(context.orderNo())
                .append("；异常：").append(context.anomalyType()).append("\n");
        appendDiagnosisHeader(plan, context);
        plan.append("最终动作：").append(selected.action()).append("\n");
        plan.append("参数：").append(toJson(selected.params())).append("\n");
        plan.append("理由：").append(selected.reason()).append("\n");
        plan.append("仲裁依据：").append(rule).append("\n");
        plan.append("冲突检测：").append(conflictType);
        if (conflictReason != null && !conflictReason.isBlank()) {
            plan.append("（").append(conflictReason).append("）");
        }
        plan.append("\n");
        plan.append(approvalRequired
                ? "审批：需要人工审批（库存/物流/资金/补偿类写操作）"
                : "审批：无需审批").append("\n");
        plan.append("各 Agent 建议：\n");
        appendResults(plan, results);
        return plan.toString();
    }

    private String buildPendingPlan(AgentContext context, List<AgentResult> results, String reason) {
        StringBuilder plan = new StringBuilder();
        plan.append("订单：").append(context.orderNo())
                .append("；异常：").append(context.anomalyType()).append("\n");
        appendDiagnosisHeader(plan, context);
        plan.append("仲裁结果：PENDING_MANUAL\n");
        plan.append("原因：").append(reason).append("\n");
        plan.append("各 Agent 建议：\n");
        appendResults(plan, results);
        return plan.toString();
    }

    private void appendDiagnosisHeader(StringBuilder plan, AgentContext context) {
        if (!context.isOperationDiagnosis()) {
            return;
        }
        plan.append("运营诊断：")
                .append(context.goal() == null || context.goal().isBlank() ? "未指定" : context.goal())
                .append("；范围：")
                .append(context.scope() == null || context.scope().isBlank() ? "全店" : context.scope())
                .append("\n");
    }

    private void appendResults(StringBuilder plan, List<AgentResult> results) {        if (results.isEmpty()) {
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

    /**
     * 冲突检测结果：类型、获胜动作与规则说明。
     */
    private record Conflict(String type, String winnerAction, String rule, String reason) {
        private Conflict(String type, String winnerAction, String reason) {
            this(type, winnerAction, reason, reason);
        }
    }
}
