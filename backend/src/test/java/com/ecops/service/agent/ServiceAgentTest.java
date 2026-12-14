package com.ecops.service.agent;

import com.ecops.entity.CouponTemplate;
import com.ecops.entity.Order;
import com.ecops.entity.OrderAnomaly;
import com.ecops.infrastructure.llm.AgentJsonParser;
import com.ecops.infrastructure.llm.DeepSeekClient;
import com.ecops.mapper.CouponTemplateMapper;
import com.ecops.mapper.OrderAnomalyMapper;
import com.ecops.mapper.OrderMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * ServiceAgent 单元测试。
 */
class ServiceAgentTest {

    /**
     * 合法 LLM 结果的预期置信度。
     */
    private static final double EXPECTED_CONFIDENCE = 0.8;

    private OrderMapper orderMapper;
    private OrderAnomalyMapper orderAnomalyMapper;
    private CouponTemplateMapper couponTemplateMapper;
    private DeepSeekClient deepSeekClient;
    private ToolCallLogger toolCallLogger;
    private ServiceAgent agent;

    @BeforeEach
    void setUp() {
        orderMapper = mock(OrderMapper.class);
        orderAnomalyMapper = mock(OrderAnomalyMapper.class);
        couponTemplateMapper = mock(CouponTemplateMapper.class);
        deepSeekClient = mock(DeepSeekClient.class);
        toolCallLogger = mock(ToolCallLogger.class);
        AgentJsonParser parser = new AgentJsonParser(new ObjectMapper());
        agent = new ServiceAgent(orderMapper, orderAnomalyMapper, couponTemplateMapper,
                deepSeekClient, parser, new ObjectMapper(), toolCallLogger);
    }

    @Test
    void shouldReturnIssueCouponAndIncludeCompensationRule() {
        when(orderMapper.selectOne(any())).thenReturn(order(100L, "EC006", 20));
        when(orderAnomalyMapper.selectList(any())).thenReturn(List.of(
                ticket(1L, "EC006", "E1", 0)));
        when(couponTemplateMapper.selectList(any())).thenReturn(List.of(
                couponTemplate(1L, "满100减10", new BigDecimal("10.00"), new BigDecimal("100.00"), 1)));
        when(deepSeekClient.chat(anyString(), anyString())).thenReturn(
                "{\"action\":\"ISSUE_COUPON\",\"params\":{\"amount\":10},\"reason\":\"E1 补偿\"}");

        AgentResult result = agent.execute(new AgentContext(1L, 10L, "EC006", "E1"));

        assertEquals("ISSUE_COUPON", result.action());
        assertEquals(10, ((Number) result.params().get("amount")).intValue());
        assertEquals(EXPECTED_CONFIDENCE, result.confidence(), 0.0001);
        assertFalse(result.degraded());

        ArgumentCaptor<String> userPromptCaptor = ArgumentCaptor.forClass(String.class);
        verify(deepSeekClient).chat(contains("客服执行 Agent"), userPromptCaptor.capture());
        assertTrue(userPromptCaptor.getValue().contains("发放 10 元优惠券"));
        assertTrue(userPromptCaptor.getValue().contains("未处理"));
        assertTrue(userPromptCaptor.getValue().contains("满100减10"));
        verify(toolCallLogger).record(eq(10L), eq("查订单状态"), any(), any());
        verify(toolCallLogger).record(eq(10L), eq("查异常工单"), any(), any());
        verify(toolCallLogger).record(eq(10L), eq("查补偿规则"), any(), any());
        verify(toolCallLogger).record(eq(10L), eq("查优惠券模板"), any(), any());
    }

    @Test
    void shouldReturnFallbackWhenLlmOutputIsMalformed() {
        when(orderMapper.selectOne(any())).thenReturn(order(100L, "EC006", 20));
        when(orderAnomalyMapper.selectList(any())).thenReturn(List.of());
        when(deepSeekClient.chat(anyString(), anyString())).thenReturn("bad-json");

        AgentResult result = agent.execute(new AgentContext("EC006", "E1"));

        assertEquals("MANUAL_CHECK", result.action());
        assertEquals("LLM解析失败", result.reason());
        assertEquals(0.0, result.confidence(), 0.0001);
        assertTrue(result.degraded());
        assertEquals("bad-json", result.rawOutput());
    }

    @Test
    void shouldReturnFallbackWhenOrderNotFound() {
        when(orderMapper.selectOne(any())).thenReturn(null);

        AgentResult result = agent.execute(new AgentContext("EC404", "E1"));

        assertEquals("MANUAL_CHECK", result.action());
        assertTrue(result.reason().contains("订单不存在"));
        verifyNoInteractions(deepSeekClient, orderAnomalyMapper);
    }

    private Order order(Long id, String orderNo, int status) {
        Order order = new Order();
        order.setId(id);
        order.setOrderNo(orderNo);
        order.setStatus(status);
        order.setTotalAmount(new BigDecimal("99.00"));
        order.setPaidAt(LocalDateTime.of(2026, 12, 1, 10, 0));
        return order;
    }

    private CouponTemplate couponTemplate(Long id, String name, BigDecimal amount,
                                          BigDecimal threshold, int status) {
        CouponTemplate template = new CouponTemplate();
        template.setId(id);
        template.setName(name);
        template.setAmount(amount);
        template.setThreshold(threshold);
        template.setTotalQty(100);
        template.setIssuedQty(0);
        template.setStatus(status);
        return template;
    }

    private OrderAnomaly ticket(Long id, String orderNo, String anomalyType, int status) {
        OrderAnomaly ticket = new OrderAnomaly();
        ticket.setId(id);
        ticket.setOrderNo(orderNo);
        ticket.setAnomalyType(anomalyType);
        ticket.setStatus(status);
        ticket.setDetectTime(LocalDateTime.of(2026, 12, 8, 10, 0));
        return ticket;
    }
}
