package com.ecops.service.agent;

import com.ecops.entity.Order;
import com.ecops.entity.OrderItem;
import com.ecops.entity.Stock;
import com.ecops.entity.StockFlow;
import com.ecops.infrastructure.llm.AgentJsonParser;
import com.ecops.infrastructure.llm.DeepSeekClient;
import com.ecops.mapper.OrderItemMapper;
import com.ecops.mapper.OrderMapper;
import com.ecops.mapper.StockFlowMapper;
import com.ecops.mapper.StockMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * InventoryAgent 单元测试。
 */
class InventoryAgentTest {

    /**
     * 合法 LLM 结果的预期置信度。
     */
    private static final double EXPECTED_CONFIDENCE = 0.8;

    private OrderMapper orderMapper;
    private OrderItemMapper orderItemMapper;
    private StockMapper stockMapper;
    private StockFlowMapper stockFlowMapper;
    private DeepSeekClient deepSeekClient;
    private ToolCallLogger toolCallLogger;
    private InventoryAgent agent;

    @BeforeEach
    void setUp() {
        orderMapper = mock(OrderMapper.class);
        orderItemMapper = mock(OrderItemMapper.class);
        stockMapper = mock(StockMapper.class);
        stockFlowMapper = mock(StockFlowMapper.class);
        deepSeekClient = mock(DeepSeekClient.class);
        toolCallLogger = mock(ToolCallLogger.class);
        AgentJsonParser parser = new AgentJsonParser(new ObjectMapper());
        agent = new InventoryAgent(orderMapper, orderItemMapper, stockMapper, stockFlowMapper,
                deepSeekClient, parser, new ObjectMapper(), toolCallLogger);
    }

    @Test
    void shouldReturnTransferStockWhenLlmReturnsAllowedAction() {
        stubOrderData();
        when(deepSeekClient.chat(anyString(), anyString())).thenReturn(
                "{\"action\":\"TRANSFER_STOCK\",\"params\":{\"skuId\":1001,\"qty\":1},\"reason\":\"可用库存不足\"}");

        AgentResult result = agent.execute(new AgentContext(1L, 10L, "EC002", "E1"));

        assertEquals("TRANSFER_STOCK", result.action());
        assertEquals(1001, ((Number) result.params().get("skuId")).intValue());
        assertEquals(EXPECTED_CONFIDENCE, result.confidence(), 0.0001);
        assertFalse(result.degraded());
        verify(deepSeekClient).chat(contains("库存执行 Agent"), contains("EC002"));
        verify(toolCallLogger).record(eq(10L), eq("查订单状态"), any(), any());
        verify(toolCallLogger).record(eq(10L), eq("查订单明细"), any(), any());
        verify(toolCallLogger).record(eq(10L), eq("查库存流水"), any(), any());
        verify(toolCallLogger, times(2)).record(eq(10L), eq("查可用库存"), any(), any());
    }

    @Test
    void shouldAllowReplenishStockSuggestionAction() {
        stubOrderData();
        when(deepSeekClient.chat(anyString(), anyString())).thenReturn(
                "{\"action\":\"REPLENISH_STOCK\",\"params\":{\"skuId\":1001,\"qty\":10},\"reason\":\"库存偏低建议补货\"}");

        AgentResult result = agent.execute(new AgentContext("EC002", "E1"));

        assertEquals("REPLENISH_STOCK", result.action());
        assertEquals(EXPECTED_CONFIDENCE, result.confidence(), 0.0001);
        assertFalse(result.degraded());
    }

    @Test
    void shouldReturnFallbackWhenLlmOutputIsMalformed() {
        stubOrderData();
        when(deepSeekClient.chat(anyString(), anyString())).thenReturn("格式错误");

        AgentResult result = agent.execute(new AgentContext("EC002", "E1"));

        assertEquals("MANUAL_CHECK", result.action());
        assertEquals("LLM解析失败", result.reason());
        assertEquals(0.0, result.confidence(), 0.0001);
        assertTrue(result.degraded());
        assertEquals("格式错误", result.rawOutput());
    }

    @Test
    void shouldReturnFallbackWhenOrderNotFound() {
        when(orderMapper.selectOne(any())).thenReturn(null);

        AgentResult result = agent.execute(new AgentContext("EC404", "E1"));

        assertEquals("MANUAL_CHECK", result.action());
        assertTrue(result.reason().contains("订单不存在"));
        verifyNoInteractions(deepSeekClient, orderItemMapper, stockMapper, stockFlowMapper);
    }

    private void stubOrderData() {
        when(orderMapper.selectOne(any())).thenReturn(order(100L, "EC002", 20));
        when(orderItemMapper.selectList(any())).thenReturn(List.of(
                item(100L, 1001L, 2),
                item(100L, 1002L, 1)));
        when(stockMapper.selectOne(any())).thenReturn(
                stock(1001L, 5, 2, 0),
                stock(1002L, 10, 0, 0));
        when(stockFlowMapper.selectList(any())).thenReturn(List.of(
                flow(1001L, "EC002", "LOCK", 2, 10, 8)));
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

    private OrderItem item(Long orderId, Long skuId, int quantity) {
        OrderItem item = new OrderItem();
        item.setOrderId(orderId);
        item.setSkuId(skuId);
        item.setQuantity(quantity);
        item.setPrice(new BigDecimal("99.00"));
        item.setTotalPrice(new BigDecimal("198.00"));
        return item;
    }

    private Stock stock(Long skuId, int availableQty, int lockedQty, int version) {
        Stock stock = new Stock();
        stock.setSkuId(skuId);
        stock.setAvailableQty(availableQty);
        stock.setLockedQty(lockedQty);
        stock.setVersion(version);
        return stock;
    }

    private StockFlow flow(Long skuId, String orderNo, String bizType,
                           int changeQty, int beforeQty, int afterQty) {
        StockFlow flow = new StockFlow();
        flow.setSkuId(skuId);
        flow.setOrderNo(orderNo);
        flow.setBizType(bizType);
        flow.setChangeQty(changeQty);
        flow.setBeforeQty(beforeQty);
        flow.setAfterQty(afterQty);
        flow.setCreatedAt(LocalDateTime.of(2026, 12, 1, 10, 5));
        return flow;
    }
}
