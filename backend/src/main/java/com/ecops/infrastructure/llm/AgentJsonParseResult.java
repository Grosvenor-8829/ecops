package com.ecops.infrastructure.llm;

/**
 * LLM JSON 解析结果。
 * <p>解析失败时 {@code valid=false}，{@code output} 为兜底模板，
 * {@code rawText} 原样保留，供调用方写入 {@code agent_step.output_result}
 * 并将步骤状态记为 {@code DEGRADED}。</p>
 *
 * @param valid        是否解析并校验成功
 * @param output       解析成功时的动作，失败时为兜底动作
 * @param rawText      LLM 原始返回
 * @param errorMessage 失败原因，成功时为 {@code null}
 */
public record AgentJsonParseResult(boolean valid, AgentOutput output, String rawText, String errorMessage) {
}
