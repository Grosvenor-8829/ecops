package com.ecops.service.agent;

import com.ecops.entity.LogisticsTrack;
import com.ecops.entity.Order;
import com.ecops.infrastructure.llm.AgentJsonParser;
import com.ecops.infrastructure.llm.DeepSeekClient;
import com.ecops.mapper.LogisticsTrackMapper;
import com.ecops.mapper.OrderMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * LogisticsAgent 单元测试。
 */
class LogisticsAgentTest {

    /**
     * 合法 LLM 结果的预期置信度。
     */
    private static final double EXPECTED_CONFIDENCE = 0.8;

    private OrderMapper orderMapper;
    private LogisticsTrackMapper logisticsTrackMapper;
    private DeepSeekClient deepSeekClient;
    private ToolCallLogger toolCallLogger;
    private LogisticsAgent agent;

    @BeforeEach
    void setUp() {
        orderMapper = mock(OrderMapper.class);
        logisticsTrackMapper = mock(LogisticsTrackMapper.class);
        deepSeekClient = mock(DeepSeekClient.class);
        toolCallLogger = mock(ToolCallLogger.class);
        AgentJsonParser parser = new AgentJsonParser(new ObjectMapper());
        agent = new LogisticsAgent(orderMapper, logisticsTrackMapper,
                deepSeekClient, parser, new ObjectMapper(), toolCallLogger);
    }

    @Test
    void shouldReturnInterceptWhenLlmReturnsAllowedAction() {
        when(orderMapper.selectOne(any())).thenReturn(order(100L, "EC003", 30));
        when(logisticsTrackMapper.selectOne(any())).thenReturn(track("EC003"));
        when(deepSeekClient.chat(anyString(), anyString())).thenReturn(
                "{\"action\":\"INTERCEPT\",\"params\":{\"orderNo\":\"EC003\"},\"reason\":\"物流停滞\"}");

        AgentResult result = agent.execute(new AgentContext(1L, 10L, "EC003", "E3"));

        assertEquals("INTERCEPT", result.action());
        assertEquals("EC003", result.params().get("orderNo"));
        assertEquals(EXPECTED_CONFIDENCE, result.confidence(), 0.0001);
        assertFalse(result.degraded());
        verify(deepSeekClient).chat(contains("物流执行 Agent"), contains("EC003"));
        verify(toolCallLogger).record(eq(10L), eq("查订单状态"), any(), any());
        verify(toolCallLogger).record(eq(10L), eq("查物流轨迹"), any(), any());
        verify(toolCallLogger).record(eq(10L), eq("查时效"), any(), any());
    }

    @Test
    void shouldReturnFallbackWhenLlmOutputIsMalformed() {
        when(orderMapper.selectOne(any())).thenReturn(order(100L, "EC003", 30));
        when(logisticsTrackMapper.selectOne(any())).thenReturn(track("EC003"));
        when(deepSeekClient.chat(anyString(), anyString())).thenReturn("not-json");

        AgentResult result = agent.execute(new AgentContext("EC003", "E3"));

        assertEquals("MANUAL_CHECK", result.action());
        assertEquals("LLM解析失败", result.reason());
        assertEquals(0.0, result.confidence(), 0.0001);
        assertTrue(result.degraded());
        assertEquals("not-json", result.rawOutput());
    }

    @Test
    void shouldReturnFallbackWhenOrderNotFound() {
        when(orderMapper.selectOne(any())).thenReturn(null);

        AgentResult result = agent.execute(new AgentContext("EC404", "E3"));

        assertEquals("MANUAL_CHECK", result.action());
        assertTrue(result.reason().contains("订单不存在"));
        verifyNoInteractions(deepSeekClient, logisticsTrackMapper);
    }

    private Order order(Long id, String orderNo, int status) {
        Order order = new Order();
        order.setId(id);
        order.setOrderNo(orderNo);
        order.setStatus(status);
        order.setTotalAmount(new BigDecimal("198.00"));
        order.setPaidAt(LocalDateTime.of(2026, 12, 1, 10, 0));
        return order;
    }

    private LogisticsTrack track(String orderNo) {
        LogisticsTrack track = new LogisticsTrack();
        track.setOrderNo(orderNo);
        track.setStatus(LogisticsTrack.STATUS_IN_TRANSIT);
        track.setLastTrackAt(LocalDateTime.of(2026, 12, 5, 10, 0));
        return track;
    }
}
