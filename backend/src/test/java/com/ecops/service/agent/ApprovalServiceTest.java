package com.ecops.service.agent;

import com.ecops.common.exception.IllegalStateTransitionException;
import com.ecops.dto.ApprovalVO;
import com.ecops.entity.AgentApproval;
import com.ecops.entity.AgentTask;
import com.ecops.entity.Order;
import com.ecops.entity.OrderItem;
import com.ecops.entity.RunSnapshot;
import com.ecops.entity.RunSnapshotEvent;
import com.ecops.mapper.AgentApprovalMapper;
import com.ecops.mapper.AgentTaskMapper;
import com.ecops.mapper.LogisticsTrackMapper;
import com.ecops.mapper.OrderItemMapper;
import com.ecops.mapper.OrderMapper;
import com.ecops.mapper.RefundRecordMapper;
import com.ecops.mapper.RunSnapshotEventMapper;
import com.ecops.mapper.RunSnapshotMapper;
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
import static org.mockito.Mockito.doThrow;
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
    private OrderService orderService;
    private TransactionTemplate transactionTemplate;
    private ApprovalService approvalService;

    private AgentApproval approval;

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
        orderService = mock(OrderService.class);
        transactionTemplate = mock(TransactionTemplate.class);

        AgentTask task = new AgentTask();
        task.setId(1L);
        task.setOrderNo("EC-APPROVAL-001");
        task.setStatus(AgentTask.STATUS_PENDING_MANUAL);
        task.setResultPlan("最终方案：TRANSFER_STOCK");
        when(agentTaskMapper.selectById(1L)).thenReturn(task);

        Order order = new Order();
        order.setId(10L);
        order.setOrderNo("EC-APPROVAL-001");
        order.setTotalAmount(new BigDecimal("99.00"));
        order.setStatus(Order.STATUS_PAID_NOT_SHIPPED);
        when(orderMapper.selectOne(any())).thenReturn(order);

        OrderItem item = new OrderItem();
        item.setOrderId(10L);
        item.setSkuId(1001L);
        item.setQuantity(2);
        when(orderItemMapper.selectList(any())).thenReturn(List.of(item));

        RunSnapshot snapshot = new RunSnapshot();
        snapshot.setId(5L);
        snapshot.setTaskId(1L);
        when(runSnapshotMapper.selectByTaskId(1L)).thenReturn(snapshot);

        doAnswer(invocation -> {
            Consumer<TransactionStatus> action = invocation.getArgument(0);
            action.accept(null);
            return null;
        }).when(transactionTemplate).executeWithoutResult(any());

        approvalService = new ApprovalService(approvalMapper, agentTaskMapper,
                runSnapshotMapper, runSnapshotEventMapper, orderMapper, orderItemMapper,
                refundRecordMapper, logisticsTrackMapper, orderService,
                new ObjectMapper(), transactionTemplate);
    }

    @Test
    void shouldExecuteStockActionOnceForDuplicateApproval() {
        stubApprovalState(AgentApproval.STATUS_PENDING);

        ApprovalVO first = approvalService.approve(1L, "AP-1", "APPROVED");
        assertEquals(AgentApproval.STATUS_SUCCESS, first.getStatus());
        assertEquals("审批执行成功", first.getMessage());
        verify(orderService, times(1)).lockStock("EC-APPROVAL-001", 1001L, 2);

        ApprovalVO duplicate = approvalService.approve(1L, "AP-1", "APPROVED");
        assertEquals(AgentApproval.STATUS_SUCCESS, duplicate.getStatus());
        assertTrue(duplicate.getMessage().contains("重复审批请求"));
        verify(orderService, times(1)).lockStock("EC-APPROVAL-001", 1001L, 2);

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
        doThrow(new IllegalArgumentException("库存不足：available=0"))
                .when(orderService).lockStock("EC-APPROVAL-001", 1001L, 2);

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
        approval = new AgentApproval();
        approval.setId(1L);
        approval.setActionId("AP-1");
        approval.setTaskId(1L);
        approval.setActionType("TRANSFER_STOCK");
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
}
