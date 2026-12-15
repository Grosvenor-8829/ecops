package com.ecops.service.agent;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ecops.common.exception.IllegalStateTransitionException;
import com.ecops.dto.ApprovalVO;
import com.ecops.dto.CouponIssueRequest;
import com.ecops.entity.AgentApproval;
import com.ecops.entity.AgentTask;
import com.ecops.entity.CouponTemplate;
import com.ecops.entity.LogisticsTrack;
import com.ecops.entity.Order;
import com.ecops.entity.OrderAnomaly;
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
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;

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
    private static final String ACTION_REPLENISH_STOCK = "REPLENISH_STOCK";
    private static final String ACTION_ISSUE_COUPON = "ISSUE_COUPON";
    private static final String ACTION_REFUND_MONEY = "REFUND_MONEY";
    private static final String ACTION_CANCEL_ORDER = "CANCEL_ORDER";
    private static final String ACTION_CHANGE_ADDRESS = "CHANGE_ADDRESS";
    private static final String ACTION_BLOCK_ACTION = "BLOCK_ACTION";
    private static final String ACTION_RESEND = "RESEND";
    private static final String ACTION_INTERCEPT = "INTERCEPT";

    private static final DateTimeFormatter ID_FORMATTER =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");
    private static final Pattern PHONE_PATTERN = Pattern.compile("^1[3-9]\\d{9}$");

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
    private final CouponTemplateMapper couponTemplateMapper;
    private final StockMapper stockMapper;
    private final StockFlowMapper stockFlowMapper;
    private final OrderService orderService;
    private final CouponService couponService;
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
                           CouponTemplateMapper couponTemplateMapper,
                           StockMapper stockMapper,
                           StockFlowMapper stockFlowMapper,
                           OrderService orderService,
                           CouponService couponService,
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
        this.couponTemplateMapper = couponTemplateMapper;
        this.stockMapper = stockMapper;
        this.stockFlowMapper = stockFlowMapper;
        this.orderService = orderService;
        this.couponService = couponService;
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
        Map<String, Object> params = loadApprovalParams(approval);

        String actionType = approval.getActionType();
        switch (actionType) {
            case ACTION_LOCK_STOCK -> lockOrderStock(task.getOrderNo(), order.getId());
            case ACTION_TRANSFER_STOCK -> increaseStock(order, params, StockFlow.BIZ_TRANSFER_ADJUST);
            case ACTION_REPLENISH_STOCK -> increaseStock(order, params, StockFlow.BIZ_ADJUST);
            case ACTION_ISSUE_COUPON -> issueCoupon(order, params);
            case ACTION_REFUND_MONEY -> createMockRefund(order, task);
            case ACTION_CANCEL_ORDER -> cancelOrder(order);
            case ACTION_CHANGE_ADDRESS -> changeAddress(order, params);
            case ACTION_BLOCK_ACTION -> log.info(
                    "审批阻断动作已记录，不写业务数据, taskId={}, actionId={}",
                    approval.getTaskId(), approval.getActionId());
            case ACTION_RESEND -> updateLogisticsStatus(task.getOrderNo(), LogisticsTrack.STATUS_RESENT);
            case ACTION_INTERCEPT -> updateLogisticsStatus(task.getOrderNo(), LogisticsTrack.STATUS_INTERCEPTED);
            default -> throw new IllegalStateException("未支持的审批动作: " + actionType);
        }
    }

    /**
     * 审批动作参数保存在 APPROVAL_PENDING 快照事件的 payload.params 中，按 actionId 匹配。
     */
    private Map<String, Object> loadApprovalParams(AgentApproval approval) {
        List<RunSnapshotEvent> events = runSnapshotEventMapper.selectList(
                new LambdaQueryWrapper<RunSnapshotEvent>()
                        .eq(RunSnapshotEvent::getTaskId, approval.getTaskId())
                        .eq(RunSnapshotEvent::getEventType, RunSnapshotEvent.EVENT_APPROVAL_PENDING)
                        .eq(RunSnapshotEvent::getIsDeleted, 0)
                        .orderByDesc(RunSnapshotEvent::getId));
        if (events == null || events.isEmpty()) {
            return Map.of();
        }
        for (RunSnapshotEvent event : events) {
            if (event.getPayload() == null || event.getPayload().isBlank()) {
                continue;
            }
            try {
                JsonNode root = objectMapper.readTree(event.getPayload());
                if (!approval.getActionId().equals(root.path("actionId").asText())) {
                    continue;
                }
                JsonNode paramsNode = root.get("params");
                if (paramsNode != null && paramsNode.isObject()) {
                    return objectMapper.convertValue(paramsNode,
                            new TypeReference<Map<String, Object>>() {
                            });
                }
                return Map.of();
            } catch (Exception ignored) {
                // 跳过损坏事件，继续匹配其它事件
            }
        }
        return Map.of();
    }

    /**
     * 库存类动作：LOCK_STOCK 按订单明细将库存锁入预占池。
     */
    private void lockOrderStock(String orderNo, Long orderId) {
        List<OrderItem> items = loadOrderItems(orderId);
        if (items.isEmpty()) {
            throw new IllegalStateException("订单明细为空，无法执行库存动作: " + orderNo);
        }
        for (OrderItem item : items) {
            orderService.lockStock(orderNo, item.getSkuId(), item.getQuantity());
        }
    }

    /**
     * 单仓简化调拨/补货：增加 available_qty，写 stock_flow 并记录前后值。
     * <p>TRANSFER_STOCK 写 {@code TRANSFER_ADJUST}，REPLENISH_STOCK 写 {@code ADJUST}。</p>
     */
    private void increaseStock(Order order, Map<String, Object> params, String bizType) {
        List<StockTarget> targets = resolveStockTargets(order, params);
        for (StockTarget target : targets) {
            applyStockIncrease(order.getOrderNo(), target.skuId(), target.quantity(), bizType);
        }
    }

    private List<StockTarget> resolveStockTargets(Order order, Map<String, Object> params) {
        Long skuId = toLong(params.get("skuId"));
        Integer qty = toPositiveInt(params.get("qty"));
        if (qty == null) {
            qty = toPositiveInt(params.get("quantity"));
        }
        if (skuId != null && qty != null) {
            return List.of(new StockTarget(skuId, qty));
        }
        List<OrderItem> items = loadOrderItems(order.getId());
        List<StockTarget> targets = new ArrayList<>();
        for (OrderItem item : items) {
            if (item.getSkuId() != null && item.getQuantity() != null && item.getQuantity() > 0) {
                targets.add(new StockTarget(item.getSkuId(), item.getQuantity()));
            }
        }
        if (targets.isEmpty()) {
            throw new IllegalStateException("订单明细为空，无法执行库存动作: " + order.getOrderNo());
        }
        return targets;
    }

    private void applyStockIncrease(String orderNo, Long skuId, int qty, String bizType) {
        Stock stock = stockMapper.selectOne(new LambdaQueryWrapper<Stock>()
                .eq(Stock::getSkuId, skuId)
                .eq(Stock::getIsDeleted, 0));
        if (stock == null) {
            throw new IllegalStateException("库存记录不存在：skuId=" + skuId);
        }
        int beforeQty = stock.getAvailableQty() == null ? 0 : stock.getAvailableQty();
        long afterQtyLong = (long) beforeQty + qty;
        if (afterQtyLong > Integer.MAX_VALUE) {
            throw new IllegalStateException("库存调整后数量溢出：skuId=" + skuId);
        }
        int updated = stockMapper.adjustStock(stock.getId(), qty, stock.getVersion());
        if (updated != 1) {
            throw new IllegalStateException("库存调整失败：库存已被并发修改，请重试");
        }
        StockFlow flow = new StockFlow();
        flow.setSkuId(skuId);
        flow.setOrderNo(orderNo);
        flow.setBizType(bizType);
        flow.setChangeQty(qty);
        flow.setBeforeQty(beforeQty);
        flow.setAfterQty((int) afterQtyLong);
        flow.setIsDeleted(0);
        stockFlowMapper.insert(flow);
    }

    /**
     * 资金/补偿类动作：发券补偿，写 user_coupon 并更新 coupon_template.issued_qty。
     * <p>优先使用审批参数中的 couponTemplateId/templateId；否则按 amount 匹配模板，
     * 仍未匹配时取第一个启用且有余量的模板。</p>
     */
    private void issueCoupon(Order order, Map<String, Object> params) {
        Long userId = order.getUserId();
        if (userId == null || userId <= 0) {
            throw new IllegalStateException("订单用户不合法，无法发券: " + order.getOrderNo());
        }
        Long templateId = toLong(params.get("couponTemplateId"));
        if (templateId == null) {
            templateId = toLong(params.get("templateId"));
        }
        if (templateId == null) {
            templateId = resolveCouponTemplateId(params);
        }
        if (templateId == null) {
            throw new IllegalStateException("未找到可发放的优惠券模板: " + order.getOrderNo());
        }
        CouponIssueRequest request = new CouponIssueRequest();
        request.setUserId(userId);
        request.setCouponTemplateId(templateId);
        request.setSource(UserCoupon.SOURCE_AGENT_COMPENSATION);
        couponService.issueCoupon(request);
    }

    private Long resolveCouponTemplateId(Map<String, Object> params) {
        List<CouponTemplate> raw = couponTemplateMapper.selectList(
                new LambdaQueryWrapper<CouponTemplate>()
                        .eq(CouponTemplate::getIsDeleted, 0)
                        .eq(CouponTemplate::getStatus, CouponTemplate.STATUS_ENABLED)
                        .orderByAsc(CouponTemplate::getId));
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        List<CouponTemplate> available = raw.stream()
                .filter(template -> template.getTotalQty() != null
                        && (template.getIssuedQty() == null ? 0 : template.getIssuedQty())
                        < template.getTotalQty())
                .toList();
        if (available.isEmpty()) {
            return null;
        }
        BigDecimal targetAmount = toBigDecimal(params.get("amount"));
        if (targetAmount != null) {
            for (CouponTemplate template : available) {
                if (template.getAmount() != null
                        && template.getAmount().compareTo(targetAmount) == 0) {
                    return template.getId();
                }
            }
            CouponTemplate closest = null;
            BigDecimal minDiff = null;
            for (CouponTemplate template : available) {
                if (template.getAmount() == null) {
                    continue;
                }
                BigDecimal diff = template.getAmount().subtract(targetAmount).abs();
                if (minDiff == null || diff.compareTo(minDiff) < 0) {
                    minDiff = diff;
                    closest = template;
                }
            }
            if (closest != null) {
                return closest.getId();
            }
        }
        return available.get(0).getId();
    }

    /**
     * 资金类动作：演示环境不接真实支付网关，落一条 SUCCESS 退款流水。
     * <p>E5（退款未回滚）场景同时补回库存并写 RELEASE 流水。</p>
     */
    private void createMockRefund(Order order, AgentTask task) {
        RefundRecord refund = new RefundRecord();
        refund.setOrderNo(order.getOrderNo());
        refund.setRefundNo(generateRefundNo());
        refund.setStatus(RefundRecord.STATUS_SUCCESS);
        refund.setAmount(order.getTotalAmount() == null ? BigDecimal.ZERO : order.getTotalAmount());
        refundRecordMapper.insert(refund);
        if (OrderAnomaly.TYPE_E5.equals(task.getAnomalyType())) {
            List<OrderItem> items = loadOrderItems(order.getId());
            for (OrderItem item : items) {
                if (item.getSkuId() != null && item.getQuantity() != null && item.getQuantity() > 0) {
                    applyStockIncrease(order.getOrderNo(), item.getSkuId(),
                            item.getQuantity(), StockFlow.BIZ_RELEASE);
                }
            }
        }
    }

    /**
     * 取消订单：状态置 50，有预占时释放库存并写 RELEASE 流水。
     */
    private void cancelOrder(Order order) {
        updateOrderStatus(order, Order.STATUS_CANCELLED);
        List<OrderItem> items = loadOrderItems(order.getId());
        for (OrderItem item : items) {
            if (item.getSkuId() == null || item.getQuantity() == null || item.getQuantity() <= 0) {
                continue;
            }
            Stock stock = stockMapper.selectOne(new LambdaQueryWrapper<Stock>()
                    .eq(Stock::getSkuId, item.getSkuId())
                    .eq(Stock::getIsDeleted, 0));
            if (stock != null && stock.getLockedQty() != null
                    && stock.getLockedQty() >= item.getQuantity()) {
                orderService.releaseStock(order.getOrderNo(), item.getSkuId(), item.getQuantity());
            }
        }
    }

    /**
     * 修改收货信息：仅更新审批参数中提供的字段。
     */
    private void changeAddress(Order order, Map<String, Object> params) {
        String receiverName = firstNonBlank(params.get("receiverName"));
        String receiverPhone = firstNonBlank(params.get("receiverPhone"));
        if (receiverPhone == null) {
            receiverPhone = firstNonBlank(params.get("phone"));
        }
        String receiverAddress = firstNonBlank(params.get("receiverAddress"));
        if (receiverAddress == null) {
            receiverAddress = firstNonBlank(params.get("address"));
        }
        if (receiverAddress == null) {
            receiverAddress = firstNonBlank(params.get("newAddress"));
        }
        if (receiverName == null && receiverPhone == null && receiverAddress == null) {
            throw new IllegalArgumentException("CHANGE_ADDRESS 缺少收货信息参数");
        }
        if (receiverName != null && receiverName.length() > 50) {
            throw new IllegalArgumentException("收货人姓名长度不能超过 50");
        }
        if (receiverPhone != null && !PHONE_PATTERN.matcher(receiverPhone).matches()) {
            throw new IllegalArgumentException("收货人手机号格式不合法");
        }
        if (receiverAddress != null && receiverAddress.length() > 255) {
            throw new IllegalArgumentException("收货地址长度不能超过 255");
        }
        Order update = new Order();
        update.setId(order.getId());
        if (receiverName != null) {
            update.setReceiverName(receiverName);
        }
        if (receiverPhone != null) {
            update.setReceiverPhone(receiverPhone);
        }
        if (receiverAddress != null) {
            update.setReceiverAddress(receiverAddress);
        }
        orderMapper.updateById(update);
    }

    private List<OrderItem> loadOrderItems(Long orderId) {
        List<OrderItem> items = orderItemMapper.selectList(new LambdaQueryWrapper<OrderItem>()
                .eq(OrderItem::getOrderId, orderId)
                .eq(OrderItem::getIsDeleted, 0));
        return items == null ? List.of() : items;
    }

    private Long toLong(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        String text = String.valueOf(value).trim();
        if (text.isEmpty()) {
            return null;
        }
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Integer toPositiveInt(Object value) {
        Long number = toLong(value);
        if (number == null || number <= 0 || number > Integer.MAX_VALUE) {
            return null;
        }
        return number.intValue();
    }

    private BigDecimal toBigDecimal(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        try {
            return new BigDecimal(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String firstNonBlank(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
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

    /**
     * 库存动作目标：SKU 与调整数量。
     */
    private record StockTarget(Long skuId, int quantity) {
    }
}
