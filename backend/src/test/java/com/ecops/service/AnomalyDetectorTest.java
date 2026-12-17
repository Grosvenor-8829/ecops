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
    @Mock
    private UserMessageService userMessageService;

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

    /**
     * 去重：同一 order_no + anomaly_type 已存在未解决异常（0/1）时不再重复插入。
     */
    @Test
    void shouldSkipInsertWhenUnresolvedAnomalyAlreadyExists() {
        Order order = paidOrder();
        when(paymentRecordMapper.selectCount(any())).thenReturn(1L);
        when(stockFlowMapper.selectCount(any())).thenReturn(0L);
        when(orderAnomalyMapper.selectCount(any())).thenReturn(1L);

        int count = anomalyDetector.detect(order);

        assertEquals(0, count);
        verify(orderAnomalyMapper, never()).insert(any(OrderAnomaly.class));
    }

    /**
     * 默认扫描范围 DEMO：只检测 EC-DEMO-* 演示订单，跳过 EC-SEED-* 批量订单。
     */
    @Test
    void shouldScanOnlyDemoOrdersByDefault() {
        Order demoOrder = blankAddressOrder("EC-DEMO-E4-001");
        Order batchOrder = blankAddressOrder("EC-SEED-000101");
        when(orderMapper.selectList(any())).thenReturn(java.util.List.of(demoOrder, batchOrder));
        when(orderAnomalyMapper.selectCount(any())).thenReturn(0L);
        when(orderAnomalyMapper.insert(any(OrderAnomaly.class))).thenReturn(1);

        int count = anomalyDetector.detectAll();

        assertEquals(1, count);
        ArgumentCaptor<OrderAnomaly> captor = ArgumentCaptor.forClass(OrderAnomaly.class);
        verify(orderAnomalyMapper).insert(captor.capture());
        assertEquals("EC-DEMO-E4-001", captor.getValue().getOrderNo());
    }

    /**
     * 显式配置 ALL 时才扫描全部订单（包含批量订单）。
     */
    @Test
    void shouldScanAllOrdersWhenScopeIsAll() {
        anomalyDetector.setScanScope(AnomalyDetector.SCAN_SCOPE_ALL);
        Order demoOrder = blankAddressOrder("EC-DEMO-E4-001");
        Order batchOrder = blankAddressOrder("EC-SEED-000101");
        when(orderMapper.selectList(any())).thenReturn(java.util.List.of(demoOrder, batchOrder));
        when(orderAnomalyMapper.selectCount(any())).thenReturn(0L);
        when(orderAnomalyMapper.insert(any(OrderAnomaly.class))).thenReturn(1);

        int count = anomalyDetector.detectAll();

        assertEquals(2, count);
        verify(orderAnomalyMapper, org.mockito.Mockito.times(2)).insert(any(OrderAnomaly.class));
    }

    /**
     * 手动触发单笔订单检测：不受默认 DEMO 扫描范围限制。
     */
    @Test
    void shouldManuallyDetectSingleOrderByOrderNo() {
        Order batchOrder = blankAddressOrder("EC-SEED-000101");
        when(orderMapper.selectOne(any())).thenReturn(batchOrder);
        when(orderAnomalyMapper.selectCount(any())).thenReturn(0L);
        when(orderAnomalyMapper.insert(any(OrderAnomaly.class))).thenReturn(1);

        int count = anomalyDetector.detectByOrderNo("EC-SEED-000101");

        assertEquals(1, count);
        verify(orderAnomalyMapper).insert(any(OrderAnomaly.class));
    }

    private Order blankAddressOrder(String orderNo) {
        Order order = new Order();
        order.setOrderNo(orderNo);
        order.setStatus(Order.STATUS_WAIT_PAY);
        order.setReceiverAddress(" ");
        order.setReceiverPhone("13800138000");
        return order;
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
