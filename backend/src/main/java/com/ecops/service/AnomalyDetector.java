package com.ecops.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ecops.entity.LogisticsTrack;
import com.ecops.entity.Order;
import com.ecops.entity.OrderAnomaly;
import com.ecops.entity.PaymentRecord;
import com.ecops.entity.RefundRecord;
import com.ecops.entity.StockFlow;
import com.ecops.entity.UserMessage;
import com.ecops.mapper.LogisticsTrackMapper;
import com.ecops.mapper.OrderAnomalyMapper;
import com.ecops.mapper.OrderMapper;
import com.ecops.mapper.PaymentRecordMapper;
import com.ecops.mapper.RefundRecordMapper;
import com.ecops.mapper.StockFlowMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;

/**
 * 异常订单检测器（纯 Java 规则，不调用 LLM）。
 * <p>对每笔订单依次判定 E1~E5，命中即持久化到 {@code order_anomaly}；
 * 同一 {@code order_no + anomaly_type} 在未解决状态（0未处理/1处理中）只允许存在一条，
 * 避免重复扫描产生重复数据。单笔订单判定失败会被捕获，不中断整体扫描。</p>
 * <p>扫描范围由 {@code ecops.anomaly.scan-scope} 控制：
 * 默认 {@code DEMO} 只扫描固定演示订单（order_no 以 {@code EC-DEMO-} 开头），
 * 不自动扫描 V2.3 批量种子订单；配置为 {@code ALL} 时才全量扫描。
 * 单笔订单可通过 {@link #detect(Order)} 或 {@link #detectByOrderNo(String)} 手动触发。</p>
 */
@Service
public class AnomalyDetector {

    private static final Logger log = LoggerFactory.getLogger(AnomalyDetector.class);

    /** 扫描范围：仅固定演示订单（默认） */
    public static final String SCAN_SCOPE_DEMO = "DEMO";
    /** 扫描范围：全量订单（需显式配置） */
    public static final String SCAN_SCOPE_ALL = "ALL";
    /** 固定演示订单号前缀（V2.1 种子约定） */
    private static final String DEMO_ORDER_PREFIX = "EC-DEMO-";

    /** 手机号规则，与 docs/rules/anomaly-rules.md 一致 */
    private static final Pattern PHONE_PATTERN = Pattern.compile("^1[3-9]\\d{9}$");

    private static final long E2_TIMEOUT_HOURS = 48;
    private static final long E3_STAGNANT_HOURS = 72;
    private static final long E5_DELAY_MINUTES = 10;

    /** 默认仅扫描演示订单，避免批量种子订单放置超过 48h 后误报 E2 */
    @Value("${ecops.anomaly.scan-scope:DEMO}")
    private String scanScope = SCAN_SCOPE_DEMO;

    private final OrderMapper orderMapper;
    private final PaymentRecordMapper paymentRecordMapper;
    private final RefundRecordMapper refundRecordMapper;
    private final LogisticsTrackMapper logisticsTrackMapper;
    private final StockFlowMapper stockFlowMapper;
    private final OrderAnomalyMapper orderAnomalyMapper;
    private final UserMessageService userMessageService;

    public AnomalyDetector(OrderMapper orderMapper,
                           PaymentRecordMapper paymentRecordMapper,
                           RefundRecordMapper refundRecordMapper,
                           LogisticsTrackMapper logisticsTrackMapper,
                           StockFlowMapper stockFlowMapper,
                           OrderAnomalyMapper orderAnomalyMapper,
                           UserMessageService userMessageService) {
        this.orderMapper = orderMapper;
        this.paymentRecordMapper = paymentRecordMapper;
        this.refundRecordMapper = refundRecordMapper;
        this.logisticsTrackMapper = logisticsTrackMapper;
        this.stockFlowMapper = stockFlowMapper;
        this.orderAnomalyMapper = orderAnomalyMapper;
        this.userMessageService = userMessageService;
    }

    /**
     * 按扫描范围检测异常订单。
     * <p>默认（DEMO）只扫描固定演示订单（{@code EC-DEMO-*}），不扫描 V2.3 批量订单；
     * 配置为 ALL 时扫描全部未删除订单。批量订单或任意订单可手动调用
     * {@link #detect(Order)} / {@link #detectByOrderNo(String)} 触发。</p>
     *
     * @return 本次新写入的异常记录数
     */
    public int detectAll() {
        boolean scanAll = isScanAll();
        LambdaQueryWrapper<Order> wrapper = new LambdaQueryWrapper<Order>()
                .eq(Order::getIsDeleted, 0);
        if (!scanAll) {
            wrapper.likeRight(Order::getOrderNo, DEMO_ORDER_PREFIX);
        }
        List<Order> orders = orderMapper.selectList(wrapper);
        if (orders == null || orders.isEmpty()) {
            return 0;
        }
        int total = 0;
        for (Order order : orders) {
            if (!scanAll && !isDemoOrder(order)) {
                continue;
            }
            try {
                total += detect(order);
            } catch (Exception e) {
                log.error("订单异常检测失败, orderNo={}", order.getOrderNo(), e);
            }
        }
        log.info("异常检测完成, scope={}, scannedOrders={}, newAnomalies={}",
                scanAll ? SCAN_SCOPE_ALL : SCAN_SCOPE_DEMO, orders.size(), total);
        return total;
    }

    /**
     * 手动触发：按订单号检测单笔订单（不受全量扫描范围限制）。
     *
     * @return 本次新写入的异常记录数
     */
    public int detectByOrderNo(String orderNo) {
        if (orderNo == null || orderNo.isBlank()) {
            return 0;
        }
        Order order = orderMapper.selectOne(new LambdaQueryWrapper<Order>()
                .eq(Order::getOrderNo, orderNo.trim())
                .eq(Order::getIsDeleted, 0));
        if (order == null) {
            return 0;
        }
        return detect(order);
    }

    /**
     * 测试用：设置扫描范围。
     */
    void setScanScope(String scanScope) {
        this.scanScope = scanScope;
    }

    private boolean isScanAll() {
        String scope = scanScope == null ? SCAN_SCOPE_DEMO : scanScope.trim().toUpperCase(Locale.ROOT);
        if (SCAN_SCOPE_ALL.equals(scope)) {
            return true;
        }
        if (!SCAN_SCOPE_DEMO.equals(scope)) {
            log.warn("未知异常扫描范围 '{}'，按 DEMO（仅演示订单）处理", scanScope);
        }
        return false;
    }

    private boolean isDemoOrder(Order order) {
        return order != null && order.getOrderNo() != null
                && order.getOrderNo().startsWith(DEMO_ORDER_PREFIX);
    }

    /**
     * 检测单笔订单的 E1~E5。
     *
     * @return 本次新写入的异常记录数
     */
    public int detect(Order order) {
        if (order == null || order.getOrderNo() == null || order.getOrderNo().isBlank()) {
            return 0;
        }
        int count = 0;
        count += tryDetect(order, OrderAnomaly.TYPE_E1, () -> matchE1(order));
        count += tryDetect(order, OrderAnomaly.TYPE_E2, () -> matchE2(order));
        count += tryDetect(order, OrderAnomaly.TYPE_E3, () -> matchE3(order));
        count += tryDetect(order, OrderAnomaly.TYPE_E4, () -> matchE4(order));
        count += tryDetect(order, OrderAnomaly.TYPE_E5, () -> matchE5(order));
        return count;
    }

    /**
     * E1 扣减失败：支付成功、订单已支付待发货，但不存在 DEDUCT 流水。
     */
    private boolean matchE1(Order order) {
        if (!Integer.valueOf(Order.STATUS_PAID_NOT_SHIPPED).equals(order.getStatus())) {
            return false;
        }
        Long successPayments = paymentRecordMapper.selectCount(new LambdaQueryWrapper<PaymentRecord>()
                .eq(PaymentRecord::getOrderNo, order.getOrderNo())
                .eq(PaymentRecord::getStatus, PaymentRecord.STATUS_SUCCESS));
        if (successPayments == null || successPayments == 0) {
            return false;
        }
        Long deductFlows = stockFlowMapper.selectCount(new LambdaQueryWrapper<StockFlow>()
                .eq(StockFlow::getOrderNo, order.getOrderNo())
                .eq(StockFlow::getBizType, StockFlow.BIZ_DEDUCT)
                .eq(StockFlow::getIsDeleted, 0));
        return deductFlows == null || deductFlows == 0;
    }

    /**
     * E2 发货超时：已支付待发货且支付时间超过 48 小时。
     */
    private boolean matchE2(Order order) {
        if (!Integer.valueOf(Order.STATUS_PAID_NOT_SHIPPED).equals(order.getStatus())) {
            return false;
        }
        LocalDateTime paidAt = order.getPaidAt();
        return paidAt != null && paidAt.isBefore(LocalDateTime.now().minusHours(E2_TIMEOUT_HOURS));
    }

    /**
     * E3 物流停滞：物流状态为运输中且最新轨迹超过 72 小时。
     */
    private boolean matchE3(Order order) {
        LogisticsTrack track = logisticsTrackMapper.selectOne(new LambdaQueryWrapper<LogisticsTrack>()
                .eq(LogisticsTrack::getOrderNo, order.getOrderNo())
                .eq(LogisticsTrack::getIsDeleted, 0));
        if (track == null || !LogisticsTrack.STATUS_IN_TRANSIT.equals(track.getStatus())) {
            return false;
        }
        LocalDateTime lastTrackAt = track.getLastTrackAt();
        return lastTrackAt != null && lastTrackAt.isBefore(LocalDateTime.now().minusHours(E3_STAGNANT_HOURS));
    }

    /**
     * E4 地址异常：收货地址为空，或收货人手机号不合法。
     */
    private boolean matchE4(Order order) {
        String address = order.getReceiverAddress();
        if (address == null || address.isBlank()) {
            return true;
        }
        String phone = order.getReceiverPhone();
        return phone == null || !PHONE_PATTERN.matcher(phone).matches();
    }

    /**
     * E5 退款未回滚：存在 10 分钟前的成功退款，但没有对应 RELEASE 流水。
     */
    private boolean matchE5(Order order) {
        List<RefundRecord> refunds = refundRecordMapper.selectList(new LambdaQueryWrapper<RefundRecord>()
                .eq(RefundRecord::getOrderNo, order.getOrderNo())
                .eq(RefundRecord::getStatus, RefundRecord.STATUS_SUCCESS));
        if (refunds == null || refunds.isEmpty()) {
            return false;
        }
        LocalDateTime deadline = LocalDateTime.now().minusMinutes(E5_DELAY_MINUTES);
        boolean hasMatureRefund = refunds.stream()
                .anyMatch(refund -> refund.getCreatedAt() != null
                        && !refund.getCreatedAt().isAfter(deadline));
        if (!hasMatureRefund) {
            return false;
        }
        Long releaseFlows = stockFlowMapper.selectCount(new LambdaQueryWrapper<StockFlow>()
                .eq(StockFlow::getOrderNo, order.getOrderNo())
                .eq(StockFlow::getBizType, StockFlow.BIZ_RELEASE)
                .eq(StockFlow::getIsDeleted, 0));
        return releaseFlows == null || releaseFlows == 0;
    }

    private int tryDetect(Order order, String anomalyType, BooleanSupplier matcher) {
        try {
            if (!matcher.getAsBoolean()) {
                return 0;
            }
            return saveIfAbsent(order, anomalyType);
        } catch (Exception e) {
            log.error("异常判定失败, orderNo={}, type={}", order.getOrderNo(), anomalyType, e);
            return 0;
        }
    }

    /**
     * 持久化异常记录：同一 order_no + anomaly_type 在未解决状态（0未处理/1处理中）
     * 只允许存在一条；已解决（2）后再次命中可重新生成新记录。
     */
    private int saveIfAbsent(Order order, String anomalyType) {
        String orderNo = order.getOrderNo();
        Long unresolved = orderAnomalyMapper.selectCount(new LambdaQueryWrapper<OrderAnomaly>()
                .eq(OrderAnomaly::getOrderNo, orderNo)
                .eq(OrderAnomaly::getAnomalyType, anomalyType)
                .in(OrderAnomaly::getStatus,
                        OrderAnomaly.STATUS_UNHANDLED, OrderAnomaly.STATUS_HANDLING)
                .eq(OrderAnomaly::getIsDeleted, 0));
        if (unresolved != null && unresolved > 0) {
            return 0;
        }
        OrderAnomaly anomaly = new OrderAnomaly();
        anomaly.setOrderNo(orderNo);
        anomaly.setAnomalyType(anomalyType);
        anomaly.setStatus(OrderAnomaly.STATUS_UNHANDLED);
        anomaly.setDetectTime(LocalDateTime.now());
        int inserted = orderAnomalyMapper.insert(anomaly);
        if (inserted > 0) {
            userMessageService.sendMessage(order.getUserId(), UserMessage.TYPE_ORDER, "订单异常提醒",
                    "订单 " + orderNo + " 检测到异常（" + anomalyType
                            + "），已进入多 Agent 协同处理流程。",
                    "ORDER", orderNo, "/portal/orders");
        }
        return inserted;
    }
}
