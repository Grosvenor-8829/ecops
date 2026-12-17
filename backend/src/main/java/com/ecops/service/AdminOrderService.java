package com.ecops.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ecops.common.exception.ResourceNotFoundException;
import com.ecops.common.result.PageResult;
import com.ecops.dto.OrderAnomalySummaryVO;
import com.ecops.dto.OrderDetailVO;
import com.ecops.dto.OrderItemVO;
import com.ecops.dto.OrderLogisticsVO;
import com.ecops.dto.OrderPaymentVO;
import com.ecops.dto.OrderVO;
import com.ecops.entity.LogisticsTrack;
import com.ecops.entity.OperationLog;
import com.ecops.entity.Order;
import com.ecops.entity.OrderAnomaly;
import com.ecops.entity.OrderItem;
import com.ecops.entity.PaymentRecord;
import com.ecops.entity.Sku;
import com.ecops.entity.Stock;
import com.ecops.entity.UserMessage;
import com.ecops.infrastructure.payment.PaymentProvider;
import com.ecops.mapper.LogisticsTrackMapper;
import com.ecops.mapper.OperationLogMapper;
import com.ecops.mapper.OrderAnomalyMapper;
import com.ecops.mapper.OrderItemMapper;
import com.ecops.mapper.OrderMapper;
import com.ecops.mapper.PaymentRecordMapper;
import com.ecops.mapper.SkuMapper;
import com.ecops.mapper.StockMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 后台订单管理服务：分页列表、详情聚合、发货、取消。
 */
@Service
public class AdminOrderService {

    private static final long MAX_PAGE_SIZE = 100L;

    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final PaymentRecordMapper paymentRecordMapper;
    private final LogisticsTrackMapper logisticsTrackMapper;
    private final OrderAnomalyMapper orderAnomalyMapper;
    private final SkuMapper skuMapper;
    private final StockMapper stockMapper;
    private final OperationLogMapper operationLogMapper;
    private final OrderService orderService;
    private final PaymentProvider paymentProvider;
    private final UserMessageService userMessageService;

    public AdminOrderService(OrderMapper orderMapper,
                             OrderItemMapper orderItemMapper,
                             PaymentRecordMapper paymentRecordMapper,
                             LogisticsTrackMapper logisticsTrackMapper,
                             OrderAnomalyMapper orderAnomalyMapper,
                             SkuMapper skuMapper,
                             StockMapper stockMapper,
                             OperationLogMapper operationLogMapper,
                             OrderService orderService,
                             PaymentProvider paymentProvider,
                             UserMessageService userMessageService) {
        this.orderMapper = orderMapper;
        this.orderItemMapper = orderItemMapper;
        this.paymentRecordMapper = paymentRecordMapper;
        this.logisticsTrackMapper = logisticsTrackMapper;
        this.orderAnomalyMapper = orderAnomalyMapper;
        this.skuMapper = skuMapper;
        this.stockMapper = stockMapper;
        this.operationLogMapper = operationLogMapper;
        this.orderService = orderService;
        this.paymentProvider = paymentProvider;
        this.userMessageService = userMessageService;
    }

    /**
     * 分页查询订单，支持状态与订单号（模糊）筛选，按创建时间倒序。
     */
    public PageResult<OrderVO> pageOrders(long pageNum, long pageSize, Integer status, String orderNo) {
        long safePageNum = Math.max(pageNum, 1L);
        long safePageSize = Math.min(Math.max(pageSize, 1L), MAX_PAGE_SIZE);

        LambdaQueryWrapper<Order> wrapper = new LambdaQueryWrapper<Order>()
                .eq(Order::getIsDeleted, 0)
                .eq(status != null, Order::getStatus, status);
        if (orderNo != null && !orderNo.trim().isEmpty()) {
            wrapper.like(Order::getOrderNo, orderNo.trim());
        }
        wrapper.orderByDesc(Order::getCreatedAt).orderByDesc(Order::getId);

        Page<Order> page = orderMapper.selectPage(new Page<>(safePageNum, safePageSize), wrapper);
        List<OrderVO> records = page.getRecords().stream().map(this::toOrderVO).toList();
        return new PageResult<>(records, page.getTotal(), page.getCurrent(), page.getSize());
    }

    /**
     * 订单详情：订单基础信息、明细、支付流水、物流轨迹、异常摘要。
     */
    public OrderDetailVO getOrderDetail(Long id) {
        Order order = requireOrder(id);
        OrderDetailVO detail = new OrderDetailVO();
        fillOrderVO(detail, order);

        List<OrderItem> items = orderItemMapper.selectList(new LambdaQueryWrapper<OrderItem>()
                .eq(OrderItem::getOrderId, id)
                .eq(OrderItem::getIsDeleted, 0)
                .orderByAsc(OrderItem::getId));
        detail.setItems(toItemVOs(items));

        List<PaymentRecord> payments = paymentRecordMapper.selectList(
                new LambdaQueryWrapper<PaymentRecord>()
                        .eq(PaymentRecord::getOrderNo, order.getOrderNo())
                        .eq(PaymentRecord::getIsDeleted, 0)
                        .orderByDesc(PaymentRecord::getCreatedAt)
                        .orderByDesc(PaymentRecord::getId));
        detail.setPayments(payments.stream().map(this::toPaymentVO).toList());

        LogisticsTrack track = logisticsTrackMapper.selectOne(new LambdaQueryWrapper<LogisticsTrack>()
                .eq(LogisticsTrack::getOrderNo, order.getOrderNo())
                .eq(LogisticsTrack::getIsDeleted, 0));
        detail.setLogistics(track == null ? null : toLogisticsVO(track));

        List<OrderAnomaly> anomalies = orderAnomalyMapper.selectList(
                new LambdaQueryWrapper<OrderAnomaly>()
                        .eq(OrderAnomaly::getOrderNo, order.getOrderNo())
                        .eq(OrderAnomaly::getIsDeleted, 0)
                        .orderByDesc(OrderAnomaly::getDetectTime)
                        .orderByDesc(OrderAnomaly::getId));
        detail.setAnomalies(anomalies.stream().map(this::toAnomalyVO).toList());
        return detail;
    }

    /**
     * 发货：仅状态 20（已支付待发货）可发货；状态改 30，写物流轨迹与操作日志。
     */
    @Transactional(rollbackFor = Exception.class)
    public OrderDetailVO shipOrder(Long id) {
        Order order = requireOrder(id);
        if (!Integer.valueOf(Order.STATUS_PAID_NOT_SHIPPED).equals(order.getStatus())) {
            throw new IllegalArgumentException("仅已支付待发货订单可发货，当前状态："
                    + statusName(order.getStatus()));
        }
        int updated = orderMapper.compareAndSetStatus(
                id, Order.STATUS_PAID_NOT_SHIPPED, Order.STATUS_SHIPPED);
        if (updated != 1) {
            throw new IllegalStateException("订单状态已变更，请刷新后重试");
        }
        upsertShippingTrack(order.getOrderNo());
        saveOperationLog("SHIP", order.getOrderNo(),
                "订单发货 orderId=" + id + ", orderNo=" + order.getOrderNo()
                        + ", status=" + Order.STATUS_PAID_NOT_SHIPPED + "->" + Order.STATUS_SHIPPED
                        + ", logisticsStatus=" + LogisticsTrack.STATUS_IN_TRANSIT);
        userMessageService.sendMessage(order.getUserId(), UserMessage.TYPE_ORDER, "订单已发货",
                "订单 " + order.getOrderNo() + " 已发货，物流运输中，请留意签收。",
                "ORDER", order.getOrderNo(), "/portal/orders");
        return getOrderDetail(id);
    }

    /**
     * 取消订单：仅状态 10（待支付）/20（已支付待发货）可取消；释放预占库存并写 RELEASE 流水与操作日志。
     */
    @Transactional(rollbackFor = Exception.class)
    public OrderDetailVO cancelOrder(Long id) {
        Order order = requireOrder(id);
        Integer fromStatus = order.getStatus();
        if (!Integer.valueOf(Order.STATUS_WAIT_PAY).equals(fromStatus)
                && !Integer.valueOf(Order.STATUS_PAID_NOT_SHIPPED).equals(fromStatus)) {
            throw new IllegalArgumentException("仅待支付或已支付待发货订单可取消，当前状态："
                    + statusName(fromStatus));
        }
        int updated = orderMapper.compareAndSetStatus(id, fromStatus, Order.STATUS_CANCELLED);
        if (updated != 1) {
            throw new IllegalStateException("订单状态已变更，请刷新后重试");
        }

        List<OrderItem> items = orderItemMapper.selectList(new LambdaQueryWrapper<OrderItem>()
                .eq(OrderItem::getOrderId, id)
                .eq(OrderItem::getIsDeleted, 0)
                .orderByAsc(OrderItem::getId));
        int releasedCount = 0;
        int skippedCount = 0;
        for (OrderItem item : items) {
            if (item.getSkuId() == null || item.getQuantity() == null || item.getQuantity() <= 0) {
                skippedCount++;
                continue;
            }
            Stock stock = stockMapper.selectOne(new LambdaQueryWrapper<Stock>()
                    .eq(Stock::getSkuId, item.getSkuId())
                    .eq(Stock::getIsDeleted, 0));
            // 存在预占库存时按三段式释放并写 RELEASE 流水；历史/演示批量订单无预占则跳过
            if (stock != null && stock.getLockedQty() != null
                    && stock.getLockedQty() >= item.getQuantity()) {
                orderService.releaseStock(order.getOrderNo(), item.getSkuId(), item.getQuantity());
                releasedCount++;
            } else {
                skippedCount++;
            }
        }
        saveOperationLog("CANCEL", order.getOrderNo(),
                "取消订单 orderId=" + id + ", orderNo=" + order.getOrderNo()
                        + ", status=" + fromStatus + "->" + Order.STATUS_CANCELLED
                        + ", releasedItems=" + releasedCount + ", skippedItems=" + skippedCount);
        userMessageService.sendMessage(order.getUserId(), UserMessage.TYPE_ORDER, "订单已取消",
                "订单 " + order.getOrderNo() + " 已取消。",
                "ORDER", order.getOrderNo(), "/portal/orders");
        return getOrderDetail(id);
    }

    /**
     * 演示开关：模拟“支付成功但库存扣减失败”触发 E1。
     * <p>仅待支付订单可操作；写入 SUCCESS 支付流水、订单置为已支付待发货，但不执行扣减
     * （不写 DEDUCT 流水），同时直接落 E1 异常记录与 MANUAL_DEMO 操作日志；
     * 不自动发起 Agent 任务。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public OrderDetailVO simulateDeductFail(Long id) {
        Order order = requireOrder(id);
        if (!Integer.valueOf(Order.STATUS_WAIT_PAY).equals(order.getStatus())) {
            throw new IllegalArgumentException("仅待支付订单可模拟扣减失败，当前状态："
                    + statusName(order.getStatus()));
        }
        Long unresolvedE1 = orderAnomalyMapper.selectCount(new LambdaQueryWrapper<OrderAnomaly>()
                .eq(OrderAnomaly::getOrderNo, order.getOrderNo())
                .eq(OrderAnomaly::getAnomalyType, OrderAnomaly.TYPE_E1)
                .in(OrderAnomaly::getStatus,
                        OrderAnomaly.STATUS_UNHANDLED, OrderAnomaly.STATUS_HANDLING)
                .eq(OrderAnomaly::getIsDeleted, 0));
        if (unresolvedE1 != null && unresolvedE1 > 0) {
            throw new IllegalArgumentException("该订单已存在未解决的 E1 异常");
        }

        int updated = orderMapper.compareAndSetStatus(
                id, Order.STATUS_WAIT_PAY, Order.STATUS_PAID_NOT_SHIPPED);
        if (updated != 1) {
            throw new IllegalStateException("订单状态已变更，请刷新后重试");
        }
        LocalDateTime now = LocalDateTime.now();
        Order orderUpdate = new Order();
        orderUpdate.setId(id);
        orderUpdate.setPaidAt(now);
        orderMapper.updateById(orderUpdate);

        // 模拟支付成功流水，但故意不执行库存扣减（不产生 DEDUCT 流水）
        String payNo = paymentProvider.createPayment(order.getOrderNo(), order.getTotalAmount());
        PaymentRecord payment = new PaymentRecord();
        payment.setOrderNo(order.getOrderNo());
        payment.setPayNo(payNo);
        payment.setStatus(PaymentRecord.STATUS_SUCCESS);
        payment.setAmount(order.getTotalAmount());
        payment.setIsDeleted(0);
        paymentRecordMapper.insert(payment);

        OrderAnomaly anomaly = new OrderAnomaly();
        anomaly.setOrderNo(order.getOrderNo());
        anomaly.setAnomalyType(OrderAnomaly.TYPE_E1);
        anomaly.setStatus(OrderAnomaly.STATUS_UNHANDLED);
        anomaly.setDetectTime(now);
        anomaly.setIsDeleted(0);
        orderAnomalyMapper.insert(anomaly);

        saveOperationLog("MANUAL_DEMO", order.getOrderNo(),
                "MANUAL_DEMO 模拟库存扣减失败 orderId=" + id
                        + ", orderNo=" + order.getOrderNo()
                        + ", paymentStatus=" + PaymentRecord.STATUS_SUCCESS
                        + ", deductStatus=FAIL"
                        + ", anomalyId=" + anomaly.getId()
                        + ", anomalyType=" + OrderAnomaly.TYPE_E1);
        userMessageService.sendMessage(order.getUserId(), UserMessage.TYPE_ORDER, "订单异常提醒",
                "订单 " + order.getOrderNo() + " 出现库存扣减异常（E1），已进入多 Agent 协同处理流程。",
                "ORDER", order.getOrderNo(), "/portal/orders");
        return getOrderDetail(id);
    }

    private Order requireOrder(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("订单ID不能为空");
        }
        Order order = orderMapper.selectById(id);
        if (order == null || Integer.valueOf(1).equals(order.getIsDeleted())) {
            throw new ResourceNotFoundException("订单不存在：" + id);
        }
        return order;
    }

    private void upsertShippingTrack(String orderNo) {
        LocalDateTime now = LocalDateTime.now();
        LogisticsTrack track = logisticsTrackMapper.selectOne(new LambdaQueryWrapper<LogisticsTrack>()
                .eq(LogisticsTrack::getOrderNo, orderNo));
        if (track == null) {
            track = new LogisticsTrack();
            track.setOrderNo(orderNo);
            track.setStatus(LogisticsTrack.STATUS_IN_TRANSIT);
            track.setLastTrackAt(now);
            track.setIsDeleted(0);
            logisticsTrackMapper.insert(track);
            return;
        }
        track.setStatus(LogisticsTrack.STATUS_IN_TRANSIT);
        track.setLastTrackAt(now);
        track.setIsDeleted(0);
        logisticsTrackMapper.updateById(track);
    }

    private void saveOperationLog(String action, String bizId, String detail) {
        OperationLog log = new OperationLog();
        log.setModule("ORDER");
        log.setAction(action);
        log.setBizId(bizId);
        log.setDetail(detail);
        fillOperatorAndIp(log);
        operationLogMapper.insert(log);
    }

    private void fillOperatorAndIp(OperationLog log) {
        try {
            if (StpUtil.isLogin()) {
                Object loginId = StpUtil.getLoginId();
                if (loginId != null) {
                    String text = String.valueOf(loginId);
                    log.setUsername(text);
                    try {
                        log.setUserId(Long.valueOf(text));
                    } catch (NumberFormatException ignored) {
                        // 非数字登录标识仅记录用户名
                    }
                }
            }
        } catch (Exception ignored) {
            // 无登录上下文时仅记录业务操作日志
        }
        try {
            ServletRequestAttributes attributes =
                    (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attributes != null) {
                HttpServletRequest request = attributes.getRequest();
                log.setIp(request.getRemoteAddr());
            }
        } catch (Exception ignored) {
            // 获取请求IP失败不影响订单操作
        }
    }

    private List<OrderItemVO> toItemVOs(List<OrderItem> items) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }
        Set<Long> skuIds = items.stream()
                .map(OrderItem::getSkuId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, Sku> skuMap = new HashMap<>();
        if (!skuIds.isEmpty()) {
            for (Sku sku : skuMapper.selectBatchIds(skuIds)) {
                skuMap.put(sku.getId(), sku);
            }
        }
        List<OrderItemVO> result = new ArrayList<>(items.size());
        for (OrderItem item : items) {
            OrderItemVO vo = new OrderItemVO();
            vo.setId(item.getId());
            vo.setSkuId(item.getSkuId());
            Sku sku = skuMap.get(item.getSkuId());
            if (sku != null) {
                vo.setSkuCode(sku.getSkuCode());
                vo.setSkuName(sku.getSkuName());
                vo.setSpecName(sku.getSpecName());
            }
            vo.setQuantity(item.getQuantity());
            vo.setPrice(item.getPrice());
            vo.setTotalPrice(item.getTotalPrice());
            result.add(vo);
        }
        return result;
    }

    private OrderVO toOrderVO(Order order) {
        OrderVO vo = new OrderVO();
        fillOrderVO(vo, order);
        return vo;
    }

    private void fillOrderVO(OrderVO vo, Order order) {
        vo.setId(order.getId());
        vo.setOrderNo(order.getOrderNo());
        vo.setUserId(order.getUserId());
        vo.setTotalAmount(order.getTotalAmount());
        vo.setStatus(order.getStatus());
        vo.setStatusName(statusName(order.getStatus()));
        vo.setPaidAt(order.getPaidAt());
        vo.setReceiverName(order.getReceiverName());
        vo.setReceiverPhone(order.getReceiverPhone());
        vo.setReceiverAddress(order.getReceiverAddress());
        vo.setCreatedAt(order.getCreatedAt());
        vo.setUpdatedAt(order.getUpdatedAt());
    }

    private OrderPaymentVO toPaymentVO(PaymentRecord record) {
        OrderPaymentVO vo = new OrderPaymentVO();
        vo.setId(record.getId());
        vo.setPayNo(record.getPayNo());
        vo.setStatus(record.getStatus());
        vo.setAmount(record.getAmount());
        vo.setCreatedAt(record.getCreatedAt());
        return vo;
    }

    private OrderLogisticsVO toLogisticsVO(LogisticsTrack track) {
        OrderLogisticsVO vo = new OrderLogisticsVO();
        vo.setId(track.getId());
        vo.setStatus(track.getStatus());
        vo.setLastTrackAt(track.getLastTrackAt());
        vo.setCreatedAt(track.getCreatedAt());
        return vo;
    }

    private OrderAnomalySummaryVO toAnomalyVO(OrderAnomaly anomaly) {
        OrderAnomalySummaryVO vo = new OrderAnomalySummaryVO();
        vo.setId(anomaly.getId());
        vo.setAnomalyType(anomaly.getAnomalyType());
        vo.setStatus(anomaly.getStatus());
        vo.setDetectTime(anomaly.getDetectTime());
        return vo;
    }

    private String statusName(Integer status) {
        if (status == null) {
            return "未知";
        }
        return switch (status) {
            case Order.STATUS_WAIT_PAY -> "待支付";
            case Order.STATUS_PAID_NOT_SHIPPED -> "已支付待发货";
            case Order.STATUS_SHIPPED -> "已发货";
            case Order.STATUS_COMPLETED -> "已完成";
            case Order.STATUS_CANCELLED -> "已取消";
            case Order.STATUS_ANOMALY -> "异常";
            default -> "未知";
        };
    }
}
