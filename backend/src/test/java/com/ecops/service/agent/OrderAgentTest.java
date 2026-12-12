package com.ecops.service.agent;

import com.ecops.entity.Order;
import com.ecops.entity.OrderItem;
import com.ecops.infrastructure.llm.AgentJsonParser;
import com.ecops.infrastructure.llm.DeepSeekClient;
import com.ecops.mapper.OrderItemMapper;
import com.ecops.mapper.OrderMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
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
 * OrderAgent 单元测试。
 */
class OrderAgentTest {

    /**
     * 合法 LLM 结果的预期置信度。
     */
    private static final double EXPECTED_CONFIDENCE = 0.8;

    private OrderMapper orderMapper;
    private OrderItemMapper orderItemMapper;
    private DeepSeekClient deepSeekClient;
    private ToolCallLogger toolCallLogger;
    private OrderAgent agent;

    @BeforeEach
    void setUp() {
        orderMapper = mock(OrderMapper.class);
        orderItemMapper = mock(OrderItemMapper.class);
        deepSeekClient = mock(DeepSeekClient.class);
        toolCallLogger = mock(ToolCallLogger.class);
        AgentJsonParser parser = new AgentJsonParser(new ObjectMapper());
        agent = new OrderAgent(orderMapper, orderItemMapper, deepSeekClient, parser,
                new ObjectMapper(), toolCallLogger);
    }

    @Test
    void shouldReturnChangeAddressWhenLlmReturnsAllowedAction() {
        when(orderMapper.selectOne(any())).thenReturn(order(100L, "EC001", 20));
        when(orderItemMapper.selectList(any())).thenReturn(List.of(item(100L, 1001L, 2)));
        when(deepSeekClient.chat(anyString(), anyString())).thenReturn(
                "```json\n{\"action\":\"CHANGE_ADDRESS\",\"params\":{\"receiverAddress\":\"新地址\"},\"reason\":\"地址为空\"}\n```");

        AgentResult result = agent.execute(new AgentContext(1L, 10L, "EC001", "E4"));

        assertEquals("CHANGE_ADDRESS", result.action());
        assertEquals("新地址", result.params().get("receiverAddress"));
        assertEquals("地址为空", result.reason());
        assertEquals(EXPECTED_CONFIDENCE, result.confidence(), 0.0001);
        assertFalse(result.degraded());
        assertTrue(result.rawOutput().contains("CHANGE_ADDRESS"));
        verify(deepSeekClient).chat(contains("订单执行 Agent"), contains("EC001"));
        verify(toolCallLogger).record(eq(10L), eq("查订单状态"), any(), any());
        verify(toolCallLogger).record(eq(10L), eq("查订单明细"), any(), any());
    }

    @Test
    void shouldReturnFallbackWhenLlmOutputIsMalformed() {
        when(orderMapper.selectOne(any())).thenReturn(order(100L, "EC001", 20));
        when(orderItemMapper.selectList(any())).thenReturn(List.of(item(100L, 1001L, 2)));
        when(deepSeekClient.chat(anyString(), anyString())).thenReturn("这不是 JSON");

        AgentResult result = agent.execute(new AgentContext("EC001", "E4"));

        assertEquals("MANUAL_CHECK", result.action());
        assertEquals("LLM解析失败", result.reason());
        assertEquals(0.0, result.confidence(), 0.0001);
        assertTrue(result.degraded());
        assertEquals("这不是 JSON", result.rawOutput());
    }

    @Test
    void shouldReturnFallbackWhenLlmReturnsAnotherAgentsAction() {
        when(orderMapper.selectOne(any())).thenReturn(order(100L, "EC001", 20));
        when(orderItemMapper.selectList(any())).thenReturn(List.of());
        when(deepSeekClient.chat(anyString(), anyString())).thenReturn(
                "{\"action\":\"LOCK_STOCK\",\"params\":{},\"reason\":\"越界动作\"}");

        AgentResult result = agent.execute(new AgentContext("EC001", "E4"));

        assertEquals("MANUAL_CHECK", result.action());
        assertTrue(result.reason().contains("不属于本 Agent"));
        assertEquals(0.0, result.confidence(), 0.0001);
        assertTrue(result.degraded());
    }

    @Test
    void shouldReturnFallbackWhenOrderNotFound() {
        when(orderMapper.selectOne(any())).thenReturn(null);

        AgentResult result = agent.execute(new AgentContext("EC404", "E4"));

        assertEquals("MANUAL_CHECK", result.action());
        assertTrue(result.reason().contains("订单不存在"));
        assertNull(result.rawOutput());
        verifyNoInteractions(deepSeekClient);
    }

    private Order order(Long id, String orderNo, int status) {
        Order order = new Order();
        order.setId(id);
        order.setOrderNo(orderNo);
        order.setStatus(status);
        order.setTotalAmount(new BigDecimal("198.00"));
        order.setPaidAt(LocalDateTime.of(2026, 12, 1, 10, 0));
        order.setReceiverName("张三");
        order.setReceiverPhone("13800138000");
        order.setReceiverAddress(null);
        return order;
    }

    private OrderItem item(Long orderId, Long skuId, int quantity) {
        OrderItem item = new OrderItem();
        item.setOrderId(orderId);
        item.setSkuId(skuId);
        item.setQuantity(quantity);
        item.setPrice(new BigDecimal("99.00"));
        item.setTotalPrice(new BigDecimal("198.00"));
        return item;
    }
}
