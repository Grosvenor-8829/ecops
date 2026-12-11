package com.ecops.service.agent;

import java.util.Map;

/**
 * Agent 执行结果。
 * <p>规格要求包含 {@code action}、{@code params}、{@code reason}、{@code confidence}；
 * 额外保留 {@code rawOutput}，供编排层写入 {@code agent_step.output_result}，
 * 尤其是 LLM 解析失败时保留原始返回文本。</p>
 *
 * @param action     Agent 建议动作
 * @param params     动作参数
 * @param reason     决策原因
 * @param confidence 置信度：0.0 表示降级
 * @param rawOutput  LLM 原始输出
 */
public record AgentResult(String action,
                          Map<String, Object> params,
                          String reason,
                          double confidence,
                          String rawOutput) {

    /**
     * 构造降级兜底结果。
     */
    public static AgentResult fallback(String reason, String rawOutput) {
        return new AgentResult("MANUAL_CHECK", Map.of(),
                reason == null || reason.isBlank() ? "LLM解析失败" : reason,
                0.0, rawOutput);
    }

    /**
     * 是否已降级。
     */
    public boolean degraded() {
        return "MANUAL_CHECK".equals(action) || confidence <= 0.0;
    }
}
