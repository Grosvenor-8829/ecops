package com.ecops.service.agent;

import com.ecops.entity.Order;
import com.ecops.entity.PaymentRecord;
import com.ecops.entity.RefundRecord;
import com.ecops.infrastructure.llm.AgentJsonParser;
import com.ecops.infrastructure.llm.DeepSeekClient;
import com.ecops.mapper.OrderMapper;
import com.ecops.mapper.PaymentRecordMapper;
import com.ecops.mapper.RefundRecordMapper;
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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * RiskAgent 单元测试。
 */
class RiskAgentTest {

    /**
     * 合法 LLM 结果的预期置信度。
     */
    private static final double EXPECTED_CONFIDENCE = 0.8;

    private OrderMapper orderMapper;
    private PaymentRecordMapper paymentRecordMapper;
    private RefundRecordMapper refundRecordMapper;
    private DeepSeekClient deepSeekClient;
    private ToolCallLogger toolCallLogger;
    private RiskAgent agent;

    @BeforeEach
    void setUp() {
        orderMapper = mock(OrderMapper.class);
        paymentRecordMapper = mock(PaymentRecordMapper.class);
        refundRecordMapper = mock(RefundRecordMapper.class);
        deepSeekClient = mock(DeepSeekClient.class);
        toolCallLogger = mock(ToolCallLogger.class);
        AgentJsonParser parser = new AgentJsonParser(new ObjectMapper());
        agent = new RiskAgent(orderMapper, paymentRecordMapper, refundRecordMapper,
                deepSeekClient, parser, new ObjectMapper(), toolCallLogger);
    }

    @Test
    void shouldReturnBlockActionWhenLlmReturnsAllowedAction() {
        when(orderMapper.selectOne(any())).thenReturn(order(100L, "EC005", 20));
        when(paymentRecordMapper.selectList(any())).thenReturn(List.of(
                payment("EC005", "PAY001", "SUCCESS", "99.00")));
        when(refundRecordMapper.selectList(any())).thenReturn(List.of(
                refund("EC005", "REF001", "SUCCESS", "600.00")));
        when(deepSeekClient.chat(anyString(), anyString())).thenReturn(
                "{\"action\":\"BLOCK_ACTION\",\"params\":{\"orderNo\":\"EC005\"},\"reason\":\"退款金额异常\"}");

        AgentResult result = agent.execute(new AgentContext(1L, 10L, "EC005", "E5"));

        assertEquals("BLOCK_ACTION", result.action());
        assertEquals("EC005", result.params().get("orderNo"));
        assertEquals(EXPECTED_CONFIDENCE, result.confidence(), 0.0001);
        assertFalse(result.degraded());
        verify(deepSeekClient).chat(contains("支付风控执行 Agent"), contains("风控规则"));
        verify(toolCallLogger).record(eq(10L), eq("查订单状态"), any(), any());
        verify(toolCallLogger).record(eq(10L), eq("查支付流水"), any(), any());
        verify(toolCallLogger).record(eq(10L), eq("查退款流水"), any(), any());
        verify(toolCallLogger).record(eq(10L), eq("查风控规则"), any(), any());
    }

    @Test
    void shouldReturnFallbackWhenLlmOutputIsMalformed() {
        when(orderMapper.selectOne(any())).thenReturn(order(100L, "EC005", 20));
        when(paymentRecordMapper.selectList(any())).thenReturn(List.of());
        when(refundRecordMapper.selectList(any())).thenReturn(List.of());
        when(deepSeekClient.chat(anyString(), anyString())).thenReturn("bad-json");

        AgentResult result = agent.execute(new AgentContext("EC005", "E5"));

        assertEquals("MANUAL_CHECK", result.action());
        assertEquals("LLM解析失败", result.reason());
        assertEquals(0.0, result.confidence(), 0.0001);
        assertTrue(result.degraded());
        assertEquals("bad-json", result.rawOutput());
    }

    @Test
    void shouldReturnFallbackWhenOrderNotFound() {
        when(orderMapper.selectOne(any())).thenReturn(null);

        AgentResult result = agent.execute(new AgentContext("EC404", "E5"));

        assertEquals("MANUAL_CHECK", result.action());
        assertTrue(result.reason().contains("订单不存在"));
        verifyNoInteractions(deepSeekClient, paymentRecordMapper, refundRecordMapper);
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

    private PaymentRecord payment(String orderNo, String payNo, String status, String amount) {
        PaymentRecord payment = new PaymentRecord();
        payment.setOrderNo(orderNo);
        payment.setPayNo(payNo);
        payment.setStatus(status);
        payment.setAmount(new BigDecimal(amount));
        payment.setCreatedAt(LocalDateTime.of(2026, 12, 1, 10, 1));
        return payment;
    }

    private RefundRecord refund(String orderNo, String refundNo, String status, String amount) {
        RefundRecord refund = new RefundRecord();
        refund.setOrderNo(orderNo);
        refund.setRefundNo(refundNo);
        refund.setStatus(status);
        refund.setAmount(new BigDecimal(amount));
        refund.setCreatedAt(LocalDateTime.of(2026, 12, 6, 10, 0));
        return refund;
    }
}
