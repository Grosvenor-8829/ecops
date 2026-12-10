package com.ecops.service;

import com.ecops.entity.Order;
import com.ecops.entity.OrderAnomaly;
import com.ecops.mapper.LogisticsTrackMapper;
import com.ecops.mapper.OrderAnomalyMapper;
import com.ecops.mapper.OrderMapper;
import com.ecops.mapper.PaymentRecordMapper;
import com.ecops.mapper.RefundRecordMapper;
import com.ecops.mapper.StockFlowMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * AnomalyDetector 单元测试，重点覆盖 E1 场景。
 */
@ExtendWith(MockitoExtension.class)
class AnomalyDetectorTest {

    @Mock
    private OrderMapper orderMapper;
    @Mock
    private PaymentRecordMapper paymentRecordMapper;
    @Mock
    private RefundRecordMapper refundRecordMapper;
    @Mock
    private LogisticsTrackMapper logisticsTrackMapper;
    @Mock
    private StockFlowMapper stockFlowMapper;
    @Mock
    private OrderAnomalyMapper orderAnomalyMapper;

    @InjectMocks
    private AnomalyDetector anomalyDetector;

    /**
     * E1：支付成功 + 订单状态 20 + 无 DEDUCT 流水 → 写入 E1 异常。
     */
    @Test
    void shouldDetectE1WhenPaymentSuccessAndDeductFlowMissing() {
        Order order = paidOrder();
        when(paymentRecordMapper.selectCount(any())).thenReturn(1L);
        when(stockFlowMapper.selectCount(any())).thenReturn(0L);
        when(orderAnomalyMapper.selectCount(any())).thenReturn(0L);
        when(orderAnomalyMapper.insert(any(OrderAnomaly.class))).thenReturn(1);

        int count = anomalyDetector.detect(order);

        assertEquals(1, count);
        ArgumentCaptor<OrderAnomaly> captor = ArgumentCaptor.forClass(OrderAnomaly.class);
        verify(orderAnomalyMapper).insert(captor.capture());
        OrderAnomaly saved = captor.getValue();
        assertEquals("E1-TEST-001", saved.getOrderNo());
        assertEquals(OrderAnomaly.TYPE_E1, saved.getAnomalyType());
        assertEquals(OrderAnomaly.STATUS_UNHANDLED, saved.getStatus());
        assertNotNull(saved.getDetectTime());
    }

    /**
     * E1 反例：已存在 DEDUCT 流水时不判定为 E1。
     */
    @Test
    void shouldNotDetectE1WhenDeductFlowExists() {
        Order order = paidOrder();
        when(paymentRecordMapper.selectCount(any())).thenReturn(1L);
        when(stockFlowMapper.selectCount(any())).thenReturn(1L);

        int count = anomalyDetector.detect(order);

        assertEquals(0, count);
        verify(orderAnomalyMapper, never()).insert(any(OrderAnomaly.class));
    }

    /**
     * E4：收货地址为空时写入 E4 异常。
     */
    @Test
    void shouldDetectE4WhenReceiverAddressBlank() {
        Order order = new Order();
        order.setOrderNo("E4-TEST-001");
        order.setStatus(Order.STATUS_WAIT_PAY);
        order.setReceiverAddress(" ");
        order.setReceiverPhone("13800138000");
        when(orderAnomalyMapper.selectCount(any())).thenReturn(0L);
        when(orderAnomalyMapper.insert(any(OrderAnomaly.class))).thenReturn(1);

        int count = anomalyDetector.detect(order);

        assertEquals(1, count);
        ArgumentCaptor<OrderAnomaly> captor = ArgumentCaptor.forClass(OrderAnomaly.class);
        verify(orderAnomalyMapper).insert(captor.capture());
        assertEquals(OrderAnomaly.TYPE_E4, captor.getValue().getAnomalyType());
    }

    private Order paidOrder() {
        Order order = new Order();
        order.setOrderNo("E1-TEST-001");
        order.setStatus(Order.STATUS_PAID_NOT_SHIPPED);
        order.setReceiverName("张三");
        order.setReceiverPhone("13800138000");
        order.setReceiverAddress("北京市朝阳区测试路 1 号");
        return order;
    }
}
