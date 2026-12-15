package com.ecops.service.agent;

import com.ecops.common.exception.IllegalStateTransitionException;
import com.ecops.dto.ApprovalVO;
import com.ecops.dto.CouponIssueRequest;
import com.ecops.entity.AgentApproval;
import com.ecops.entity.AgentTask;
import com.ecops.entity.CouponTemplate;
import com.ecops.entity.Order;
import com.ecops.entity.OrderItem;
import com.ecops.entity.RefundRecord;
import com.ecops.entity.RunSnapshot;
import com.ecops.entity.RunSnapshotEvent;
import com.ecops.entity.Stock;
import com.ecops.entity.StockFlow;
import com.ecops.entity.UserCoupon;
import com.ecops.mapper.AgentApprovalMapper;
import com.ecops.mapper.AgentTaskMapper;
import com.ecops.mapper.CouponTemplateMapper;
import com.ecops.mapper.LogisticsTrackMapper;
import com.ecops.mapper.OrderItemMapper;
import com.ecops.mapper.OrderMapper;
import com.ecops.mapper.RefundRecordMapper;
import com.ecops.mapper.RunSnapshotEventMapper;
import com.ecops.mapper.RunSnapshotMapper;
import com.ecops.mapper.StockFlowMapper;
import com.ecops.mapper.StockMapper;
import com.ecops.service.CouponService;
import com.ecops.service.OrderService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * ApprovalService 单元测试：执行、幂等、非法流转与失败回滚标记。
 */
class ApprovalServiceTest {

    private AgentApprovalMapper approvalMapper;
    private AgentTaskMapper agentTaskMapper;
    private RunSnapshotMapper runSnapshotMapper;
    private RunSnapshotEventMapper runSnapshotEventMapper;
    private OrderMapper orderMapper;
    private OrderItemMapper orderItemMapper;
    private RefundRecordMapper refundRecordMapper;
    private LogisticsTrackMapper logisticsTrackMapper;
    private CouponTemplateMapper couponTemplateMapper;
    private StockMapper stockMapper;
    private StockFlowMapper stockFlowMapper;
    private OrderService orderService;
    private CouponService couponService;
    private TransactionTemplate transactionTemplate;
    private ApprovalService approvalService;

    private AgentApproval approval;
    private AgentTask task;
    private Order order;
    private Stock stock;

    @BeforeEach
    void setUp() {
        approvalMapper = mock(AgentApprovalMapper.class);
        agentTaskMapper = mock(AgentTaskMapper.class);
        runSnapshotMapper = mock(RunSnapshotMapper.class);
        runSnapshotEventMapper = mock(RunSnapshotEventMapper.class);
        orderMapper = mock(OrderMapper.class);
        orderItemMapper = mock(OrderItemMapper.class);
        refundRecordMapper = mock(RefundRecordMapper.class);
        logisticsTrackMapper = mock(LogisticsTrackMapper.class);
        couponTemplateMapper = mock(CouponTemplateMapper.class);
        stockMapper = mock(StockMapper.class);
        stockFlowMapper = mock(StockFlowMapper.class);
        orderService = mock(OrderService.class);
        couponService = mock(CouponService.class);
        transactionTemplate = mock(TransactionTemplate.class);

        task = new AgentTask();
        task.setId(1L);
        task.setOrderNo("EC-APPROVAL-001");
        task.setAnomalyType("E1");
        task.setStatus(AgentTask.STATUS_PENDING_MANUAL);
        task.setResultPlan("最终方案：TRANSFER_STOCK");
        when(agentTaskMapper.selectById(1L)).thenReturn(task);

        order = new Order();
        order.setId(10L);
        order.setOrderNo("EC-APPROVAL-001");
        order.setUserId(1L);
        order.setTotalAmount(new BigDecimal("99.00"));
        order.setStatus(Order.STATUS_PAID_NOT_SHIPPED);
        order.setReceiverName("张三");
        order.setReceiverPhone("13800138000");
        order.setReceiverAddress("原地址");
        when(orderMapper.selectOne(any())).thenReturn(order);

        OrderItem item = new OrderItem();
        item.setOrderId(10L);
        item.setSkuId(1001L);
        item.setQuantity(2);
        when(orderItemMapper.selectList(any())).thenReturn(List.of(item));

        stock = new Stock();
        stock.setId(100L);
        stock.setSkuId(1001L);
        stock.setAvailableQty(10);
        stock.setLockedQty(0);
        stock.setVersion(0);
        when(stockMapper.selectOne(any())).thenReturn(stock);
        when(stockMapper.adjustStock(any(), any(), any())).thenReturn(1);

        RunSnapshot snapshot = new RunSnapshot();
        snapshot.setId(5L);
        snapshot.setTaskId(1L);
        when(runSnapshotMapper.selectByTaskId(1L)).thenReturn(snapshot);
        when(runSnapshotEventMapper.selectList(any())).thenReturn(List.of());

        doAnswer(invocation -> {
            Consumer<TransactionStatus> action = invocation.getArgument(0);
            action.accept(null);
            return null;
        }).when(transactionTemplate).executeWithoutResult(any());

        approvalService = new ApprovalService(approvalMapper, agentTaskMapper,
                runSnapshotMapper, runSnapshotEventMapper, orderMapper, orderItemMapper,
                refundRecordMapper, logisticsTrackMapper, couponTemplateMapper,
                stockMapper, stockFlowMapper, orderService, couponService,
                new ObjectMapper(), transactionTemplate);
    }

    @Test
    void shouldExecuteStockActionOnceForDuplicateApproval() {
        stubApprovalState(AgentApproval.STATUS_PENDING);

        ApprovalVO first = approvalService.approve(1L, "AP-1", "APPROVED");
        assertEquals(AgentApproval.STATUS_SUCCESS, first.getStatus());
        assertEquals("审批执行成功", first.getMessage());
        verify(stockMapper, times(1)).adjustStock(100L, 2, 0);
        verify(stockFlowMapper, times(1)).insert(any(StockFlow.class));

        ArgumentCaptor<StockFlow> flowCaptor = ArgumentCaptor.forClass(StockFlow.class);
        verify(stockFlowMapper).insert(flowCaptor.capture());
        StockFlow flow = flowCaptor.getValue();
        assertEquals(StockFlow.BIZ_TRANSFER_ADJUST, flow.getBizType());
        assertEquals(1001L, flow.getSkuId());
        assertEquals(10, flow.getBeforeQty());
        assertEquals(12, flow.getAfterQty());
        assertEquals("EC-APPROVAL-001", flow.getOrderNo());
        verify(orderService, never()).lockStock(anyString(), any(), any());

        ApprovalVO duplicate = approvalService.approve(1L, "AP-1", "APPROVED");
        assertEquals(AgentApproval.STATUS_SUCCESS, duplicate.getStatus());
        assertTrue(duplicate.getMessage().contains("重复审批请求"));
        verify(stockMapper, times(1)).adjustStock(100L, 2, 0);
        verify(stockFlowMapper, times(1)).insert(any(StockFlow.class));

        verify(approvalMapper).compareAndSetStatus("AP-1", "PENDING", "APPROVED");
        verify(approvalMapper).compareAndSetStatus("AP-1", "APPROVED", "EXECUTING");
        verify(approvalMapper).compareAndSetStatus("AP-1", "EXECUTING", "SUCCESS");
        verify(runSnapshotEventMapper, times(3)).insert(any(RunSnapshotEvent.class));
    }

    @Test
    void shouldRejectIllegalTransitionFromRejectedToApproved() {
        stubApprovalState(AgentApproval.STATUS_REJECTED);

        IllegalStateTransitionException exception = assertThrows(
                IllegalStateTransitionException.class,
                () -> approvalService.approve(1L, "AP-1", "APPROVED"));

        assertTrue(exception.getMessage().contains(IllegalStateTransitionException.ERROR_CODE));
        verify(orderService, never()).lockStock(anyString(), any(), any());

        ArgumentCaptor<RunSnapshotEvent> captor = ArgumentCaptor.forClass(RunSnapshotEvent.class);
        verify(runSnapshotEventMapper).insert(captor.capture());
        assertEquals(RunSnapshotEvent.EVENT_ERROR, captor.getValue().getEventType());
        assertTrue(captor.getValue().getPayload().contains("ILLEGAL_STATE_TRANSITION"));
    }

    @Test
    void shouldMarkFailedAndRecordEventWhenExecutionFails() {
        stubApprovalState(AgentApproval.STATUS_PENDING);
        when(stockMapper.adjustStock(any(), any(), any()))
                .thenThrow(new IllegalArgumentException("库存不足：available=0"));

        ApprovalVO result = approvalService.approve(1L, "AP-1", "APPROVED");

        assertEquals(AgentApproval.STATUS_FAILED, result.getStatus());
        assertTrue(result.getMessage().contains("库存不足"));
        verify(approvalMapper).compareAndSetStatus("AP-1", "EXECUTING", "FAILED");
        verify(approvalMapper, never())
                .compareAndSetStatus("AP-1", "EXECUTING", "SUCCESS");

        ArgumentCaptor<RunSnapshotEvent> captor = ArgumentCaptor.forClass(RunSnapshotEvent.class);
        verify(runSnapshotEventMapper, times(3)).insert(captor.capture());
        assertTrue(captor.getAllValues().stream()
                .anyMatch(event -> RunSnapshotEvent.EVENT_APPROVAL_FAILED.equals(event.getEventType())
                        && event.getPayload().contains("库存不足")));
    }

    @Test
    void shouldIssueCouponOnApprovedIssueCoupon() {
        stubApprovalState(AgentApproval.STATUS_PENDING, "ISSUE_COUPON");
        stubPendingParams("{\"couponTemplateId\":2}");
        when(couponService.issueCoupon(any(CouponIssueRequest.class))).thenReturn(88L);

        ApprovalVO result = approvalService.approve(1L, "AP-1", "APPROVED");

        assertEquals(AgentApproval.STATUS_SUCCESS, result.getStatus());
        ArgumentCaptor<CouponIssueRequest> captor = ArgumentCaptor.forClass(CouponIssueRequest.class);
        verify(couponService).issueCoupon(captor.capture());
        assertEquals(1L, captor.getValue().getUserId());
        assertEquals(2L, captor.getValue().getCouponTemplateId());
        assertEquals(UserCoupon.SOURCE_AGENT_COMPENSATION, captor.getValue().getSource());
    }

    @Test
    void shouldMatchCouponTemplateByAmountWhenTemplateIdMissing() {
        stubApprovalState(AgentApproval.STATUS_PENDING, "ISSUE_COUPON");
        stubPendingParams("{\"amount\":10}");
        CouponTemplate template = new CouponTemplate();
        template.setId(1L);
        template.setAmount(new BigDecimal("10.00"));
        template.setTotalQty(100);
        template.setIssuedQty(0);
        template.setStatus(CouponTemplate.STATUS_ENABLED);
        when(couponTemplateMapper.selectList(any())).thenReturn(List.of(template));
        when(couponService.issueCoupon(any(CouponIssueRequest.class))).thenReturn(88L);

        ApprovalVO result = approvalService.approve(1L, "AP-1", "APPROVED");

        assertEquals(AgentApproval.STATUS_SUCCESS, result.getStatus());
        ArgumentCaptor<CouponIssueRequest> captor = ArgumentCaptor.forClass(CouponIssueRequest.class);
        verify(couponService).issueCoupon(captor.capture());
        assertEquals(1L, captor.getValue().getCouponTemplateId());
    }

    @Test
    void shouldReplenishStockOnApprovedReplenishStock() {
        stubApprovalState(AgentApproval.STATUS_PENDING, "REPLENISH_STOCK");
        stubPendingParams("{\"skuId\":1001,\"qty\":10}");

        ApprovalVO result = approvalService.approve(1L, "AP-1", "APPROVED");

        assertEquals(AgentApproval.STATUS_SUCCESS, result.getStatus());
        verify(stockMapper).adjustStock(100L, 10, 0);
        ArgumentCaptor<StockFlow> captor = ArgumentCaptor.forClass(StockFlow.class);
        verify(stockFlowMapper).insert(captor.capture());
        assertEquals(StockFlow.BIZ_ADJUST, captor.getValue().getBizType());
        assertEquals(10, captor.getValue().getBeforeQty());
        assertEquals(20, captor.getValue().getAfterQty());
    }

    @Test
    void shouldCancelOrderAndReleaseLockedStock() {
        stubApprovalState(AgentApproval.STATUS_PENDING, "CANCEL_ORDER");
        stock.setLockedQty(2);

        ApprovalVO result = approvalService.approve(1L, "AP-1", "APPROVED");

        assertEquals(AgentApproval.STATUS_SUCCESS, result.getStatus());
        ArgumentCaptor<Order> orderCaptor = ArgumentCaptor.forClass(Order.class);
        verify(orderMapper).updateById(orderCaptor.capture());
        assertEquals(Order.STATUS_CANCELLED, orderCaptor.getValue().getStatus());
        verify(orderService).releaseStock("EC-APPROVAL-001", 1001L, 2);
    }

    @Test
    void shouldChangeOrderAddressFromApprovalParams() {
        stubApprovalState(AgentApproval.STATUS_PENDING, "CHANGE_ADDRESS");
        stubPendingParams(
                "{\"receiverName\":\"李四\",\"receiverPhone\":\"13900139000\",\"receiverAddress\":\"新地址 1 号\"}");

        ApprovalVO result = approvalService.approve(1L, "AP-1", "APPROVED");

        assertEquals(AgentApproval.STATUS_SUCCESS, result.getStatus());
        ArgumentCaptor<Order> orderCaptor = ArgumentCaptor.forClass(Order.class);
        verify(orderMapper).updateById(orderCaptor.capture());
        Order update = orderCaptor.getValue();
        assertEquals(10L, update.getId());
        assertEquals("李四", update.getReceiverName());
        assertEquals("13900139000", update.getReceiverPhone());
        assertEquals("新地址 1 号", update.getReceiverAddress());
    }

    @Test
    void shouldCreateRefundAndRollbackStockForE5Anomaly() {
        task.setAnomalyType("E5");
        stubApprovalState(AgentApproval.STATUS_PENDING, "REFUND_MONEY");

        ApprovalVO result = approvalService.approve(1L, "AP-1", "APPROVED");

        assertEquals(AgentApproval.STATUS_SUCCESS, result.getStatus());
        ArgumentCaptor<RefundRecord> refundCaptor = ArgumentCaptor.forClass(RefundRecord.class);
        verify(refundRecordMapper).insert(refundCaptor.capture());
        assertEquals(RefundRecord.STATUS_SUCCESS, refundCaptor.getValue().getStatus());
        assertEquals(new BigDecimal("99.00"), refundCaptor.getValue().getAmount());
        verify(stockMapper).adjustStock(100L, 2, 0);
        ArgumentCaptor<StockFlow> flowCaptor = ArgumentCaptor.forClass(StockFlow.class);
        verify(stockFlowMapper).insert(flowCaptor.capture());
        assertEquals(StockFlow.BIZ_RELEASE, flowCaptor.getValue().getBizType());
        assertEquals(10, flowCaptor.getValue().getBeforeQty());
        assertEquals(12, flowCaptor.getValue().getAfterQty());
    }

    @Test
    void shouldNotWriteBusinessDataForBlockAction() {
        stubApprovalState(AgentApproval.STATUS_PENDING, "BLOCK_ACTION");

        ApprovalVO result = approvalService.approve(1L, "AP-1", "APPROVED");

        assertEquals(AgentApproval.STATUS_SUCCESS, result.getStatus());
        verify(orderMapper, never()).updateById(any(Order.class));
        verify(stockMapper, never()).adjustStock(any(), any(), any());
        verify(stockFlowMapper, never()).insert(any(StockFlow.class));
        verify(refundRecordMapper, never()).insert(any(RefundRecord.class));
        verify(orderService, never()).releaseStock(anyString(), any(), any());
    }

    @Test
    void shouldReturnExistingApprovalWhenCreatePendingHitsUniqueKey() {
        AgentApproval existing = new AgentApproval();
        existing.setId(9L);
        existing.setActionId("AP-EXISTING");
        existing.setTaskId(1L);
        existing.setActionType("TRANSFER_STOCK");
        existing.setStatus(AgentApproval.STATUS_PENDING);

        when(approvalMapper.insert(any(AgentApproval.class)))
                .thenThrow(new DuplicateKeyException("uk_agent_approval_action_id"));
        when(approvalMapper.selectByActionId(anyString())).thenReturn(existing);

        AgentApproval result = approvalService.createPending(1L, "EC-APPROVAL-001",
                "TRANSFER_STOCK", Map.of("skuId", 1001), "STOCK_VS_REFUND", "调拨与退款冲突");

        assertEquals("AP-EXISTING", result.getActionId());
        verify(runSnapshotEventMapper, never()).insert(any(RunSnapshotEvent.class));
    }

    private void stubApprovalState(String initialStatus) {
        stubApprovalState(initialStatus, "TRANSFER_STOCK");
    }

    private void stubApprovalState(String initialStatus, String actionType) {
        approval = new AgentApproval();
        approval.setId(1L);
        approval.setActionId("AP-1");
        approval.setTaskId(1L);
        approval.setActionType(actionType);
        approval.setStatus(initialStatus);

        when(approvalMapper.selectByActionId("AP-1")).thenAnswer(invocation -> approval);
        when(approvalMapper.compareAndSetStatus(eq("AP-1"), anyString(), anyString()))
                .thenAnswer(invocation -> {
                    String from = invocation.getArgument(1);
                    String to = invocation.getArgument(2);
                    if (approval.getStatus().equals(from)) {
                        approval.setStatus(to);
                        return 1;
                    }
                    return 0;
                });
    }

    private void stubPendingParams(String paramsJson) {
        RunSnapshotEvent event = new RunSnapshotEvent();
        event.setId(100L);
        event.setTaskId(1L);
        event.setEventType(RunSnapshotEvent.EVENT_APPROVAL_PENDING);
        event.setPayload("{\"actionId\":\"AP-1\",\"params\":" + paramsJson + "}");
        when(runSnapshotEventMapper.selectList(any())).thenReturn(List.of(event));
    }
}
