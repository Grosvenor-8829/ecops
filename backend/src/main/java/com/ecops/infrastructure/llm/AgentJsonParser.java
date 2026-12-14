package com.ecops.infrastructure.llm;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * LLM 结构化 JSON 解析与校验工具。
 * <p>只解析 LLM 返回的纯文本：提取其中首个 JSON 对象，校验 action / params / reason，
 * 不使用 Function Calling。解析失败时返回兜底动作 {@code MANUAL_CHECK}，并保留原始文本，
 * 由调用方将步骤状态记为 {@code DEGRADED}。</p>
 */
@Component
public class AgentJsonParser {

    private static final Logger log = LoggerFactory.getLogger(AgentJsonParser.class);

    /**
     * 允许的动作全集：6 个执行 Agent 的动作 + 解析失败兜底动作。
     */
    public static final List<String> ALLOWED_ACTIONS = List.of(
            "CANCEL_ORDER", "CHANGE_ADDRESS",
            "LOCK_STOCK", "TRANSFER_STOCK", "REPLENISH_STOCK",
            "RESEND", "INTERCEPT",
            "REFUND_MONEY", "BLOCK_ACTION",
            "ISSUE_COUPON", "REPLY_USER",
            "SUGGEST_LISTING", "SUGGEST_PRICE", "SUGGEST_COUPON",
            "SUGGEST_CATEGORY", "GENERATE_COPY",
            "MANUAL_CHECK");

    private static final Set<String> ALLOWED_ACTION_SET = Set.copyOf(ALLOWED_ACTIONS);

    /**
     * 供各 Agent 拼接进 System Prompt 的统一输出约束。
     */
    public static final String JSON_OUTPUT_CONTRACT = """
            【输出格式】只输出纯文本，并在文本中包含一个 ```json 代码块。
            代码块内必须是单个 JSON 对象，且包含以下字段：
            - action：字符串，必须是以下之一：%s
            - params：JSON 对象（可为空对象 {}）
            - reason：非空字符串，说明决策原因
            示例：
            ```json
            {"action":"LOCK_STOCK","params":{"skuId":1001,"qty":1},"reason":"库存不足，建议调拨"}
            ```
            禁止使用 Function Calling，禁止输出 JSON 代码块以外的可执行指令。
            """.formatted(String.join(", ", ALLOWED_ACTIONS));

    /**
     * 解析失败兜底模板。
     */
    public static final AgentOutput FALLBACK_OUTPUT =
            new AgentOutput("MANUAL_CHECK", Map.of(), "LLM解析失败");

    private final ObjectMapper objectMapper;

    public AgentJsonParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * 解析并校验 LLM 返回文本。
     *
     * @param rawText LLM 原始返回
     * @return 解析结果；失败时 output 为兜底模板，rawText 原样保留
     */
    public AgentJsonParseResult parse(String rawText) {
        if (rawText == null || rawText.isBlank()) {
            return fail(rawText, "LLM 返回为空");
        }

        String json = extractFirstJsonObject(rawText);
        if (json == null) {
            return fail(rawText, "未找到 JSON 对象");
        }

        JsonNode root;
        try {
            root = objectMapper.readTree(json);
        } catch (JsonProcessingException e) {
            return fail(rawText, "JSON 解析失败: " + e.getOriginalMessage());
        }
        if (root == null || !root.isObject()) {
            return fail(rawText, "JSON 根节点必须是对象");
        }

        JsonNode actionNode = root.get("action");
        if (actionNode == null || !actionNode.isTextual() || actionNode.asText().isBlank()) {
            return fail(rawText, "action 缺失或不是非空字符串");
        }
        String action = actionNode.asText().trim();
        if (!ALLOWED_ACTION_SET.contains(action)) {
            return fail(rawText, "action 不在允许范围内: " + action);
        }

        JsonNode paramsNode = root.get("params");
        if (paramsNode == null || !paramsNode.isObject()) {
            return fail(rawText, "params 缺失或不是对象");
        }

        JsonNode reasonNode = root.get("reason");
        if (reasonNode == null || !reasonNode.isTextual() || reasonNode.asText().isBlank()) {
            return fail(rawText, "reason 缺失或不是非空字符串");
        }

        Map<String, Object> params = objectMapper.convertValue(
                paramsNode, new TypeReference<Map<String, Object>>() {
                });
        AgentOutput output = new AgentOutput(action, params, reasonNode.asText());
        return new AgentJsonParseResult(true, output, rawText, null);
    }

    /**
     * 提取文本中首个配对的 JSON 对象。
     * <p>扫描时跳过字符串内部的括号，支持 JSON 前后夹杂说明性文字或 Markdown 代码块。</p>
     */
    private String extractFirstJsonObject(String text) {
        int start = text.indexOf('{');
        if (start < 0) {
            return null;
        }

        int depth = 0;
        boolean inString = false;
        boolean escaped = false;
        for (int i = start; i < text.length(); i++) {
            char c = text.charAt(i);
            if (inString) {
                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if (c == '"') {
                    inString = false;
                }
                continue;
            }
            if (c == '"') {
                inString = true;
            } else if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0) {
                    return text.substring(start, i + 1);
                }
            }
        }
        return null;
    }

    private AgentJsonParseResult fail(String rawText, String errorMessage) {
        log.warn("LLM JSON 解析失败: {}", errorMessage);
        return new AgentJsonParseResult(false, FALLBACK_OUTPUT, rawText, errorMessage);
    }
}
