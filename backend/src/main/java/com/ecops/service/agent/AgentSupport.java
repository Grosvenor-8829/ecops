package com.ecops.service.agent;

import com.ecops.infrastructure.llm.AgentJsonParseResult;
import com.ecops.infrastructure.llm.AgentJsonParser;
import com.ecops.infrastructure.llm.AgentOutput;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 执行 Agent 公共支撑：Prompt 拼装、状态文案与 LLM 结果转换。
 */
final class AgentSupport {

    /**
     * 合法 LLM 结果的默认置信度；LLM 契约本身不输出 confidence。
     */
    private static final double DEFAULT_CONFIDENCE = 0.8;

    private AgentSupport() {
    }

    /**
     * 拼装 System Prompt：角色说明 + 统一 JSON 契约 + 本 Agent 动作白名单。
     */
    static String systemPrompt(String roleDescription, List<String> allowedActions) {
        return roleDescription
                + "\n\n" + AgentJsonParser.JSON_OUTPUT_CONTRACT
                + "\n【本 Agent 只允许输出以下动作】" + String.join(", ", allowedActions)
                + "\n如果无法给出有效建议，请输出 action=MANUAL_CHECK。";
    }

    /**
     * 生成“在允许动作中选择”的业务指令，避免动作名在多个 Prompt 中重复硬编码。
     */
    static String chooseActionInstruction(String scene, List<String> allowedActions) {
        return "请结合" + scene + "，在 " + String.join(" 和 ", allowedActions)
                + " 中选择最合适的动作。";
    }

    /**
     * 拼装 User Prompt：异常单信息 + 业务数据 JSON。
     */
    static String userPrompt(String orderNo,
                             String anomalyType,
                             String instruction,
                             Object data,
                             ObjectMapper objectMapper) {
        try {
            String json = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(data);
            return "订单号：" + orderNo
                    + "\n异常类型：" + anomalyType
                    + "\n处理要求：" + instruction
                    + "\n业务数据（JSON）：\n" + json
                    + "\n请严格按系统提示的 JSON 格式输出。";
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("构建 Agent Prompt 失败", e);
        }
    }

    /**
     * 拼装 T5 运营诊断的 User Prompt：运营目标 + 范围 + 业务数据 JSON。
     */
    static String diagnosisUserPrompt(String goal,
                                      String scope,
                                      String instruction,
                                      Object data,
                                      ObjectMapper objectMapper) {
        try {
            String json = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(data);
            return "运营诊断任务"
                    + "\n运营目标：" + (goal == null || goal.isBlank() ? "未指定" : goal)
                    + "\n诊断范围：" + (scope == null || scope.isBlank() ? "全店" : scope)
                    + "\n处理要求：" + instruction
                    + "\n业务数据（JSON）：\n" + json
                    + "\n请严格按系统提示的 JSON 格式输出。";
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("构建 Agent Prompt 失败", e);
        }
    }

    /**
     * 将 LLM 解析结果转换为 AgentResult，并执行本 Agent 的动作白名单校验。
     */
    static AgentResult toResult(AgentJsonParseResult parseResult,
                                String rawOutput,
                                List<String> allowedActions) {
        AgentOutput output = parseResult.output();
        if (!parseResult.valid() || "MANUAL_CHECK".equals(output.action())) {
            return AgentResult.fallback(output.reason(), rawOutput);
        }
        if (!allowedActions.contains(output.action())) {
            return AgentResult.fallback("LLM 返回了不属于本 Agent 的动作: " + output.action(), rawOutput);
        }
        return new AgentResult(output.action(), output.params(), output.reason(),
                DEFAULT_CONFIDENCE, rawOutput);
    }

    /**
     * 订单状态数字转可读文案。
     */
    static String orderStatusText(Integer status) {
        if (status == null) {
            return "未知";
        }
        return switch (status) {
            case 10 -> "待支付";
            case 20 -> "已支付待发货";
            case 30 -> "已发货";
            case 40 -> "已完成";
            case 50 -> "已取消";
            case 60 -> "异常";
            default -> "未知(" + status + ")";
        };
    }

    /**
     * 异常记录状态数字转可读文案。
     */
    static String anomalyStatusText(Integer status) {
        if (status == null) {
            return "未知";
        }
        return switch (status) {
            case 0 -> "未处理";
            case 1 -> "处理中";
            case 2 -> "已解决";
            default -> "未知(" + status + ")";
        };
    }

    /**
     * 时间转字符串，避免 Prompt 序列化依赖 JavaTimeModule。
     */
    static String dateTimeText(LocalDateTime value) {
        return value == null ? null : value.toString();
    }
}
