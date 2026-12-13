package com.ecops.service.agent;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ecops.common.exception.IllegalStateTransitionException;
import com.ecops.dto.ApprovalVO;
import com.ecops.entity.AgentApproval;
import com.ecops.entity.AgentTask;
import com.ecops.entity.LogisticsTrack;
import com.ecops.entity.Order;
import com.ecops.entity.OrderItem;
import com.ecops.entity.RefundRecord;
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
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 审批执行服务：待审批记录创建、审批执行、幂等控制与状态流转校验。
 *
 * <p>幂等设计：</p>
 * <ul>
 *   <li>{@code agent_approval.action_id} 唯一约束是审批动作的幂等锚点；
 *       创建待审批记录时捕获 {@link DuplicateKeyException}，直接返回已存在记录。</li>
 *   <li>审批执行使用 {@code WHERE status = from} 的原子更新推进状态，
 *       并发重复审批只有一个请求能抢到状态推进权，其余请求轮询并返回首次处理结果。</li>
 * </ul>
 *
 * <p>事务设计：业务写操作在 {@link TransactionTemplate} 中执行，失败时整体回滚；
 * 审批状态先推进到 {@code EXECUTING}，失败后回写 {@code FAILED} 并落
 * {@code run_snapshot_event}，保证失败状态不会被业务回滚一并抹掉。</p>
 */
@Service
public class ApprovalService {

    private static final Logger log = LoggerFactory.getLogger(ApprovalService.class);

    private static final String ACTION_LOCK_STOCK = "LOCK_STOCK";
    private static final String ACTION_TRANSFER_STOCK = "TRANSFER_STOCK";
    private static final String ACTION_REFUND_MONEY = "REFUND_MONEY";
    private static final String ACTION_CANCEL_ORDER = "CANCEL_ORDER";
    private static final String ACTION_BLOCK_ACTION = "BLOCK_ACTION";
    private static final String ACTION_RESEND = "RESEND";
    private static final String ACTION_INTERCEPT = "INTERCEPT";

    private static final DateTimeFormatter ID_FORMATTER =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

    /** 并发重复审批时等待首次执行结果的最长时间 */
    private static final long DUPLICATE_WAIT_MS = 3_000L;
    private static final long DUPLICATE_POLL_MS = 50L;

    private final AgentApprovalMapper approvalMapper;
    private final AgentTaskMapper agentTaskMapper;
    private final RunSnapshotMapper runSnapshotMapper;
    private final RunSnapshotEventMapper runSnapshotEventMapper;
    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final RefundRecordMapper refundRecordMapper;
    private final LogisticsTrackMapper logisticsTrackMapper;
    private final OrderService orderService;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;

    public ApprovalService(AgentApprovalMapper approvalMapper,
                           AgentTaskMapper agentTaskMapper,
                           RunSnapshotMapper runSnapshotMapper,
                           RunSnapshotEventMapper runSnapshotEventMapper,
                           OrderMapper orderMapper,
                           OrderItemMapper orderItemMapper,
                           RefundRecordMapper refundRecordMapper,
                           LogisticsTrackMapper logisticsTrackMapper,
                           OrderService orderService,
                           ObjectMapper objectMapper,
                           TransactionTemplate transactionTemplate) {
        this.approvalMapper = approvalMapper;
        this.agentTaskMapper = agentTaskMapper;
        this.runSnapshotMapper = runSnapshotMapper;
        this.runSnapshotEventMapper = runSnapshotEventMapper;
        this.orderMapper = orderMapper;
        this.orderItemMapper = orderItemMapper;
        this.refundRecordMapper = refundRecordMapper;
        this.logisticsTrackMapper = logisticsTrackMapper;
        this.orderService = orderService;
        this.objectMapper = objectMapper;
        this.transactionTemplate = transactionTemplate;
    }

    /**
     * 创建一条待审批记录，并写入 {@code APPROVAL_PENDING} 快照事件。
     * <p>若 action_id 唯一键冲突，说明并发下已创建，直接返回已存在记录。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public AgentApproval createPending(Long taskId,
                                       String orderNo,
                                       String actionType,
                                       Map<String, Object> params,
                                       String conflictType,
                                       String conflictReason) {
        if (taskId == null) {
            throw new IllegalArgumentException("taskId 不能为空");
        }
        if (actionType == null || actionType.isBlank()) {
            throw new IllegalArgumentException("actionType 不能为空");
        }

        AgentApproval approval = new AgentApproval();
        approval.setActionId(generateActionId(taskId));
        approval.setTaskId(taskId);
        approval.setActionType(actionType);
        approval.setStatus(AgentApproval.STATUS_PENDING);
        try {
            int rows = approvalMapper.insert(approval);
            if (rows <= 0 || approval.getId() == null) {
                throw new IllegalStateException("创建 agent_approval 失败");
            }
        } catch (DuplicateKeyException e) {
            AgentApproval existing = approvalMapper.selectByActionId(approval.getActionId());
            if (existing != null) {
                log.warn("action_id 唯一键冲突，返回已存在审批记录, actionId={}",
                        approval.getActionId());
                return existing;
            }
            throw e;
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("taskId", taskId);
        payload.put("orderNo", orderNo);
        payload.put("actionId", approval.getActionId());
        payload.put("actionType", actionType);
        payload.put("status", AgentApproval.STATUS_PENDING);
        payload.put("conflictType", conflictType);
        payload.put("conflictReason", conflictReason);
        payload.put("params", params == null ? Map.of() : params);
        payload.put("timestamp", LocalDateTime.now().toString());
        recordEvent(taskId, RunSnapshotEvent.EVENT_APPROVAL_PENDING, payload);
        log.info("创建待审批记录, taskId={}, actionId={}, actionType={}, conflict={}",
                taskId, approval.getActionId(), actionType, conflictType);
        return approval;
    }

    /**
     * 审批入口：APPROVED 触发执行，REJECTED 直接结束。
     * <p>非法状态流转抛出 {@link IllegalStateTransitionException}，由全局异常处理器返回 409。</p>
     */
    public ApprovalVO approve(Long taskId, String actionId, String result) {
        if (taskId == null) {
            throw new IllegalArgumentException("taskId 不能为空");
        }
        if (actionId == null || actionId.isBlank()) {
            throw new IllegalArgumentException("actionId 不能为空");
        }
        ApprovalStatus decision = parseDecision(result);
        AgentApproval approval = requireApproval(actionId);
        if (!taskId.equals(approval.getTaskId())) {
            throw new IllegalArgumentException("actionId 不属于任务: " + taskId);
        }

        ApprovalStatus current = ApprovalStatus.of(approval.getStatus());

        // 终态：仅接受与首次处理一致的重复请求，否则视为非法流转
        if (current == ApprovalStatus.REJECTED) {
            if (decision == ApprovalStatus.REJECTED) {
                return toVO(approval, "重复审批请求，返回首次处理结果：REJECTED");
            }
            throw illegal(taskId, actionId, current, decision);
        }
        if (current == ApprovalStatus.SUCCESS || current == ApprovalStatus.FAILED) {
            if (decision == ApprovalStatus.APPROVED) {
                return toVO(approval, "重复审批请求，返回首次处理结果：" + current);
            }
            throw illegal(taskId, actionId, current, decision);
        }

        // 已被其他并发请求推进：等待首次执行结果
        if (current == ApprovalStatus.APPROVED || current == ApprovalStatus.EXECUTING) {
            if (decision == ApprovalStatus.REJECTED) {
                throw illegal(taskId, actionId, current, decision);
            }
            return awaitResult(taskId, actionId);
        }

        // PENDING：拒绝分支
        if (decision == ApprovalStatus.REJECTED) {
            int updated = approvalMapper.compareAndSetStatus(actionId,
                    ApprovalStatus.PENDING.name(), ApprovalStatus.REJECTED.name());
            if (updated == 0) {
                return awaitResult(taskId, actionId);
            }
            AgentApproval rejected = requireApproval(actionId);
            recordApprovalEvent(rejected, RunSnapshotEvent.EVENT_APPROVAL_REJECTED, "审批已拒绝");
            appendTaskPlan(taskId, "审批拒绝：actionId=" + actionId + "，动作未执行");
            log.info("审批已拒绝, taskId={}, actionId={}", taskId, actionId);
            return toVO(rejected, "审批已拒绝");
        }

        // PENDING：通过分支，抢到状态推进权后执行
        int claimed = approvalMapper.compareAndSetStatus(actionId,
                ApprovalStatus.PENDING.name(), ApprovalStatus.APPROVED.name());
        if (claimed == 0) {
            return awaitResult(taskId, actionId);
        }
        AgentApproval approved = requireApproval(actionId);
        recordApprovalEvent(approved, RunSnapshotEvent.EVENT_APPROVAL_APPROVED, "审批已通过");
        return execute(taskId, actionId);
    }

    /**
     * 查询审批列表，可按状态过滤。
     */
    public List<ApprovalVO> list(String status) {
        LambdaQueryWrapper<AgentApproval> wrapper = new LambdaQueryWrapper<AgentApproval>()
                .eq(AgentApproval::getIsDeleted, 0)
                .orderByDesc(AgentApproval::getId);
        if (status != null && !status.isBlank()) {
            wrapper.eq(AgentApproval::getStatus, ApprovalStatus.of(status).name());
        }
        return approvalMapper.selectList(wrapper).stream()
                .map(approval -> toVO(approval, null))
                .toList();
    }

    private ApprovalVO execute(Long taskId, String actionId) {
        int executing = approvalMapper.compareAndSetStatus(actionId,
                ApprovalStatus.APPROVED.name(), ApprovalStatus.EXECUTING.name());
        if (executing == 0) {
            return awaitResult(taskId, actionId);
        }
        AgentApproval approval = requireApproval(actionId);
        recordApprovalEvent(approval, RunSnapshotEvent.EVENT_APPROVAL_EXECUTING, "开始执行审批动作");

        try {
            transactionTemplate.executeWithoutResult(status -> {
                performAction(approval);
                int success = approvalMapper.compareAndSetStatus(actionId,
                        ApprovalStatus.EXECUTING.name(), ApprovalStatus.SUCCESS.name());
                if (success != 1) {
                    throw new IllegalStateException("审批状态更新为 SUCCESS 失败");
                }
            });
            AgentApproval success = requireApproval(actionId);
            recordApprovalEvent(success, RunSnapshotEvent.EVENT_APPROVAL_SUCCESS, "审批动作执行成功");
            updateTaskStatus(taskId, AgentTask.STATUS_SUCCESS,
                    "审批执行成功：actionId=" + actionId + "，action=" + success.getActionType());
            log.info("审批执行成功, taskId={}, actionId={}, actionType={}",
                    taskId, actionId, success.getActionType());
            return toVO(success, "审批执行成功");
        } catch (Exception e) {
            String reason = message(e);
            approvalMapper.compareAndSetStatus(actionId,
                    ApprovalStatus.EXECUTING.name(), ApprovalStatus.FAILED.name());
            AgentApproval failed = requireApproval(actionId);
            recordApprovalEvent(failed, RunSnapshotEvent.EVENT_APPROVAL_FAILED,
                    "执行失败，业务写操作已回滚：" + reason);
            updateTaskStatus(taskId, AgentTask.STATUS_FAILED,
                    "审批执行失败，已回滚：" + reason);
            log.error("审批执行失败并已回滚, taskId={}, actionId={}, reason={}",
                    taskId, actionId, reason, e);
            return toVO(failed, "审批执行失败，已回滚：" + reason);
        }
    }

    /**
     * 审批通过后的业务写操作。
     * <p>调用方已开启事务；任一步失败都会整体回滚。</p>
     */
    private void performAction(AgentApproval approval) {
        AgentTask task = agentTaskMapper.selectById(approval.getTaskId());
        if (task == null) {
            throw new IllegalStateException("任务不存在: " + approval.getTaskId());
        }
        Order order = orderMapper.selectOne(new LambdaQueryWrapper<Order>()
                .eq(Order::getOrderNo, task.getOrderNo())
                .eq(Order::getIsDeleted, 0));
        if (order == null) {
            throw new IllegalStateException("订单不存在: " + task.getOrderNo());
        }

        String actionType = approval.getActionType();
        switch (actionType) {
            case ACTION_TRANSFER_STOCK, ACTION_LOCK_STOCK -> lockOrderStock(task.getOrderNo(), order.getId());
            case ACTION_REFUND_MONEY -> createMockRefund(order);
            case ACTION_CANCEL_ORDER -> updateOrderStatus(order, Order.STATUS_CANCELLED);
            case ACTION_BLOCK_ACTION -> updateOrderStatus(order, Order.STATUS_ANOMALY);
            case ACTION_RESEND -> updateLogisticsStatus(task.getOrderNo(), LogisticsTrack.STATUS_RESENT);
            case ACTION_INTERCEPT -> updateLogisticsStatus(task.getOrderNo(), LogisticsTrack.STATUS_INTERCEPTED);
            default -> throw new IllegalStateException("未支持的审批动作: " + actionType);
        }
    }

    /**
     * 库存类动作：按订单明细为每个 SKU 锁定库存。
     * <p>演示环境没有多仓模型，“调拨”落为把订单所需数量锁入预占池，
     * 复用库存三段式的第一段，保证 available_qty/locked_qty 与库存流水同步变化。</p>
     */
    private void lockOrderStock(String orderNo, Long orderId) {
        List<OrderItem> items = orderItemMapper.selectList(new LambdaQueryWrapper<OrderItem>()
                .eq(OrderItem::getOrderId, orderId)
                .eq(OrderItem::getIsDeleted, 0));
        if (items == null || items.isEmpty()) {
            throw new IllegalStateException("订单明细为空，无法执行库存动作: " + orderNo);
        }
        for (OrderItem item : items) {
            orderService.lockStock(orderNo, item.getSkuId(), item.getQuantity());
        }
    }

    /**
     * 资金类动作：演示环境不接真实支付网关，落一条 SUCCESS 退款流水。
     */
    private void createMockRefund(Order order) {
        RefundRecord refund = new RefundRecord();
        refund.setOrderNo(order.getOrderNo());
        refund.setRefundNo(generateRefundNo());
        refund.setStatus(RefundRecord.STATUS_SUCCESS);
        refund.setAmount(order.getTotalAmount() == null ? BigDecimal.ZERO : order.getTotalAmount());
        refundRecordMapper.insert(refund);
    }

    private void updateOrderStatus(Order order, int status) {
        Order update = new Order();
        update.setId(order.getId());
        update.setStatus(status);
        orderMapper.updateById(update);
    }

    private void updateLogisticsStatus(String orderNo, String status) {
        LogisticsTrack track = logisticsTrackMapper.selectOne(new LambdaQueryWrapper<LogisticsTrack>()
                .eq(LogisticsTrack::getOrderNo, orderNo)
                .eq(LogisticsTrack::getIsDeleted, 0));
        if (track == null) {
            track = new LogisticsTrack();
            track.setOrderNo(orderNo);
            track.setStatus(status);
            track.setLastTrackAt(LocalDateTime.now());
            logisticsTrackMapper.insert(track);
            return;
        }
        track.setStatus(status);
        track.setLastTrackAt(LocalDateTime.now());
        logisticsTrackMapper.updateById(track);
    }

    /**
     * 等待并发请求把审批推进到终态；超时则返回当前状态。
     */
    private ApprovalVO awaitResult(Long taskId, String actionId) {
        long deadline = System.currentTimeMillis() + DUPLICATE_WAIT_MS;
        AgentApproval latest = requireApproval(actionId);
        while (!ApprovalStatus.of(latest.getStatus()).terminal()
                && System.currentTimeMillis() < deadline) {
            try {
                Thread.sleep(DUPLICATE_POLL_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
            latest = requireApproval(actionId);
        }
        return toVO(latest, "重复审批请求，返回首次处理结果：" + latest.getStatus());
    }

    private ApprovalStatus parseDecision(String result) {
        if (result == null || result.isBlank()) {
            throw new IllegalArgumentException("result 不能为空");
        }
        String normalized = result.trim().toUpperCase(Locale.ROOT);
        return switch (normalized) {
            case "APPROVED" -> ApprovalStatus.APPROVED;
            case "REJECTED" -> ApprovalStatus.REJECTED;
            default -> throw new IllegalArgumentException("result 仅支持 APPROVED / REJECTED");
        };
    }

    private AgentApproval requireApproval(String actionId) {
        AgentApproval approval = approvalMapper.selectByActionId(actionId);
        if (approval == null) {
            throw new IllegalArgumentException("审批记录不存在: " + actionId);
        }
        return approval;
    }

    private IllegalStateTransitionException illegal(Long taskId,
                                                    String actionId,
                                                    ApprovalStatus from,
                                                    ApprovalStatus to) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("taskId", taskId);
        payload.put("actionId", actionId);
        payload.put("from", from.name());
        payload.put("to", to.name());
        payload.put("message", IllegalStateTransitionException.ERROR_CODE);
        payload.put("timestamp", LocalDateTime.now().toString());
        recordEvent(taskId, RunSnapshotEvent.EVENT_ERROR, payload);
        return new IllegalStateTransitionException(taskId, actionId, from.name(), to.name());
    }

    private void recordApprovalEvent(AgentApproval approval, String eventType, String message) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("taskId", approval.getTaskId());
        payload.put("actionId", approval.getActionId());
        payload.put("actionType", approval.getActionType());
        payload.put("status", approval.getStatus());
        payload.put("message", message);
        payload.put("timestamp", LocalDateTime.now().toString());
        recordEvent(approval.getTaskId(), eventType, payload);
    }

    private void recordEvent(Long taskId, String eventType, Map<String, Object> payload) {
        try {
            RunSnapshot snapshot = ensureSnapshot(taskId);
            RunSnapshotEvent event = new RunSnapshotEvent();
            event.setSnapshotId(snapshot.getId());
            event.setTaskId(taskId);
            event.setEventType(eventType);
            event.setPayload(toJson(payload));
            runSnapshotEventMapper.insert(event);
        } catch (Exception e) {
            // 事件审计失败不应覆盖主流程结果
            log.error("写入 run_snapshot_event 失败, taskId={}, eventType={}", taskId, eventType, e);
        }
    }

    private RunSnapshot ensureSnapshot(Long taskId) {
        RunSnapshot snapshot = runSnapshotMapper.selectByTaskId(taskId);
        if (snapshot != null) {
            return snapshot;
        }
        snapshot = new RunSnapshot();
        snapshot.setTaskId(taskId);
        int rows = runSnapshotMapper.insert(snapshot);
        if (rows <= 0 || snapshot.getId() == null) {
            throw new IllegalStateException("创建 run_snapshot 失败: taskId=" + taskId);
        }
        return snapshot;
    }

    private void updateTaskStatus(Long taskId, String status, String note) {
        AgentTask task = agentTaskMapper.selectById(taskId);
        if (task == null) {
            return;
        }
        task.setStatus(status);
        task.setResultPlan(appendLine(task.getResultPlan(), note));
        agentTaskMapper.updateById(task);
    }

    private void appendTaskPlan(Long taskId, String note) {
        AgentTask task = agentTaskMapper.selectById(taskId);
        if (task == null) {
            return;
        }
        task.setResultPlan(appendLine(task.getResultPlan(), note));
        agentTaskMapper.updateById(task);
    }

    private String appendLine(String existing, String note) {
        if (existing == null || existing.isBlank()) {
            return note;
        }
        return existing + "\n" + note;
    }

    private ApprovalVO toVO(AgentApproval approval, String message) {
        ApprovalVO vo = new ApprovalVO();
        vo.setId(approval.getId());
        vo.setActionId(approval.getActionId());
        vo.setTaskId(approval.getTaskId());
        vo.setActionType(approval.getActionType());
        vo.setStatus(approval.getStatus());
        vo.setCreatedAt(approval.getCreatedAt());
        vo.setMessage(message);
        AgentTask task = agentTaskMapper.selectById(approval.getTaskId());
        if (task != null) {
            vo.setOrderNo(task.getOrderNo());
        }
        return vo;
    }

    private String generateActionId(Long taskId) {
        return "AP-" + taskId + "-" + LocalDateTime.now().format(ID_FORMATTER)
                + "-" + ThreadLocalRandom.current().nextInt(1000, 10000);
    }

    private String generateRefundNo() {
        return "RF" + LocalDateTime.now().format(ID_FORMATTER)
                + ThreadLocalRandom.current().nextInt(1000, 10000);
    }

    private String toJson(Map<String, Object> payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            return String.valueOf(payload);
        }
    }

    private String message(Throwable throwable) {
        if (throwable == null) {
            return "未知异常";
        }
        String message = throwable.getMessage();
        return message == null || message.isBlank()
                ? throwable.getClass().getSimpleName() : message;
    }
}
