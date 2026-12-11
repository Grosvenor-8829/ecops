package com.ecops.infrastructure.llm;

import java.util.Map;

/**
 * LLM 输出的结构化动作。
 *
 * @param action 动作名称
 * @param params 动作参数
 * @param reason 决策原因
 */
public record AgentOutput(String action, Map<String, Object> params, String reason) {
}
