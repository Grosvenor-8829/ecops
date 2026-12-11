package com.ecops.infrastructure.llm;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * AgentJsonParser 单元测试：覆盖合法输出与约定的全部失败路径。
 */
class AgentJsonParserTest {

    private final AgentJsonParser parser = new AgentJsonParser(new ObjectMapper());

    @Test
    void shouldParseJsonInsideMarkdownFenceWithSurroundingText() {
        String raw = """
                分析结果如下：
                ```json
                {"action":"LOCK_STOCK","params":{"skuId":1001,"qty":1},"reason":"库存不足，建议调拨"}
                ```
                请执行。
                """;

        AgentJsonParseResult result = parser.parse(raw);

        assertTrue(result.valid());
        assertNull(result.errorMessage());
        assertEquals("LOCK_STOCK", result.output().action());
        assertEquals(1001, ((Number) result.output().params().get("skuId")).intValue());
        assertEquals(1, ((Number) result.output().params().get("qty")).intValue());
        assertEquals("库存不足，建议调拨", result.output().reason());
        assertEquals(raw, result.rawText());
    }

    @Test
    void shouldParsePlainJson() {
        String raw = "{\"action\":\"REPLY_USER\",\"params\":{\"message\":\"已为您处理\"},\"reason\":\"安抚用户\"}";

        AgentJsonParseResult result = parser.parse(raw);

        assertTrue(result.valid());
        assertEquals("REPLY_USER", result.output().action());
        assertEquals("已为您处理", result.output().params().get("message"));
    }

    @Test
    void shouldExtractFirstJsonObjectWhenMultipleExist() {
        String raw = "{\"action\":\"RESEND\",\"params\":{},\"reason\":\"第一个\"}"
                + "\n{\"action\":\"INTERCEPT\",\"params\":{},\"reason\":\"第二个\"}";

        AgentJsonParseResult result = parser.parse(raw);

        assertTrue(result.valid());
        assertEquals("RESEND", result.output().action());
        assertEquals("第一个", result.output().reason());
    }

    @Test
    void shouldHandleBracesAndEscapedQuotesInsideString() {
        String raw = "{\"action\":\"REPLY_USER\",\"params\":{\"message\":\"包含 { 和 } 以及 \\\"引号\\\"\"},\"reason\":\"测试\"}";

        AgentJsonParseResult result = parser.parse(raw);

        assertTrue(result.valid());
        assertEquals("REPLY_USER", result.output().action());
        assertEquals("包含 { 和 } 以及 \"引号\"", result.output().params().get("message"));
    }

    @Test
    void shouldReturnFallbackWhenActionMissing() {
        String raw = "{\"params\":{},\"reason\":\"缺少动作\"}";

        AgentJsonParseResult result = parser.parse(raw);

        assertFalse(result.valid());
        assertFallback(result);
        assertTrue(result.errorMessage().contains("action"));
        assertEquals(raw, result.rawText());
    }

    @Test
    void shouldReturnFallbackWhenParamsIsNotObject() {
        String raw = "{\"action\":\"RESEND\",\"params\":\"not-an-object\",\"reason\":\"参数错误\"}";

        AgentJsonParseResult result = parser.parse(raw);

        assertFalse(result.valid());
        assertFallback(result);
        assertTrue(result.errorMessage().contains("params"));
    }

    @Test
    void shouldReturnFallbackWhenReasonMissing() {
        String raw = "{\"action\":\"RESEND\",\"params\":{}}";

        AgentJsonParseResult result = parser.parse(raw);

        assertFalse(result.valid());
        assertFallback(result);
        assertTrue(result.errorMessage().contains("reason"));
    }

    @Test
    void shouldReturnFallbackWhenActionIsUnknown() {
        String raw = "{\"action\":\"DELETE_ALL\",\"params\":{},\"reason\":\"非法动作\"}";

        AgentJsonParseResult result = parser.parse(raw);

        assertFalse(result.valid());
        assertFallback(result);
        assertTrue(result.errorMessage().contains("action"));
    }

    @Test
    void shouldReturnFallbackWhenNoJsonObjectExists() {
        AgentJsonParseResult result = parser.parse("模型只返回了一段说明文字，没有 JSON。");

        assertFalse(result.valid());
        assertFallback(result);
        assertTrue(result.errorMessage().contains("JSON"));
    }

    @Test
    void shouldReturnFallbackWhenJsonIsMalformed() {
        AgentJsonParseResult result = parser.parse("{\"action\":\"RESEND\",\"params\":{},\"reason\":");

        assertFalse(result.valid());
        assertFallback(result);
    }

    @Test
    void shouldReturnFallbackWhenRawTextIsBlank() {
        AgentJsonParseResult result = parser.parse("   ");

        assertFalse(result.valid());
        assertFallback(result);
        assertTrue(result.errorMessage().contains("为空"));
    }

    private void assertFallback(AgentJsonParseResult result) {
        assertEquals("MANUAL_CHECK", result.output().action());
        assertEquals("LLM解析失败", result.output().reason());
        assertTrue(result.output().params().isEmpty());
    }
}
