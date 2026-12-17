package com.ecops.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ecops.common.exception.ResourceNotFoundException;
import com.ecops.common.result.PageResult;
import com.ecops.dto.OrderVO;
import com.ecops.entity.Order;
import com.ecops.entity.OrderItem;
import com.ecops.entity.PaymentRecord;
import com.ecops.entity.UserMessage;
import com.ecops.infrastructure.payment.PaymentProvider;
import com.ecops.mapper.OrderItemMapper;
import com.ecops.mapper.OrderMapper;
import com.ecops.mapper.PaymentRecordMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 前台订单服务：我的订单分页、Mock 支付。
 */
@Service
public class PortalOrderService {

    private static final long MAX_PAGE_SIZE = 100L;

    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final PaymentRecordMapper paymentRecordMapper;
    private final OrderService orderService;
    private final PaymentProvider paymentProvider;
    private final UserMessageService userMessageService;

    public PortalOrderService(OrderMapper orderMapper,
                              OrderItemMapper orderItemMapper,
                              PaymentRecordMapper paymentRecordMapper,
                              OrderService orderService,
                              PaymentProvider paymentProvider,
                              UserMessageService userMessageService) {
        this.orderMapper = orderMapper;
        this.orderItemMapper = orderItemMapper;
        this.paymentRecordMapper = paymentRecordMapper;
        this.orderService = orderService;
        this.paymentProvider = paymentProvider;
        this.userMessageService = userMessageService;
    }

    /**
     * 在当前用户订单中按订单 ID 支付（仅待支付状态，默认 Mock 支付成功并扣减库存）。
     */
    @Transactional(rollbackFor = Exception.class)
    public void payOrder(Long userId, Long orderId) {
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("用户ID不合法");
        }
        if (orderId == null) {
            throw new IllegalArgumentException("订单ID不能为空");
        }
        Order order = orderMapper.selectById(orderId);
        if (order == null
                || Integer.valueOf(1).equals(order.getIsDeleted())
                || !userId.equals(order.getUserId())) {
            throw new ResourceNotFoundException("订单不存在：" + orderId);
        }
        if (!Integer.valueOf(Order.STATUS_WAIT_PAY).equals(order.getStatus())) {
            throw new IllegalArgumentException("仅待支付订单可支付，当前状态："
                    + statusName(order.getStatus()));
        }

        int updated = orderMapper.compareAndSetStatus(
                orderId, Order.STATUS_WAIT_PAY, Order.STATUS_PAID_NOT_SHIPPED);
        if (updated != 1) {
            throw new IllegalStateException("订单状态已变更，请刷新后重试");
        }

        String payNo = paymentProvider.createPayment(order.getOrderNo(), order.getTotalAmount());
        LocalDateTime now = LocalDateTime.now();

        Order update = new Order();
        update.setId(orderId);
        update.setPaidAt(now);
        orderMapper.updateById(update);

        PaymentRecord record = new PaymentRecord();
        record.setOrderNo(order.getOrderNo());
        record.setPayNo(payNo);
        record.setStatus(PaymentRecord.STATUS_SUCCESS);
        record.setAmount(order.getTotalAmount());
        record.setIsDeleted(0);
        paymentRecordMapper.insert(record);

        List<OrderItem> items = orderItemMapper.selectList(new LambdaQueryWrapper<OrderItem>()
                .eq(OrderItem::getOrderId, orderId)
                .eq(OrderItem::getIsDeleted, 0));
        if (items == null || items.isEmpty()) {
            throw new IllegalStateException("订单明细为空，无法完成库存扣减");
        }
        for (OrderItem item : items) {
            if (item.getSkuId() == null || item.getQuantity() == null || item.getQuantity() <= 0) {
                throw new IllegalStateException("订单明细数据不合法");
            }
            orderService.deductStock(order.getOrderNo(), item.getSkuId(), item.getQuantity());
        }

        userMessageService.sendMessage(order.getUserId(), UserMessage.TYPE_ORDER, "订单支付成功",
                "订单 " + order.getOrderNo() + " 已支付成功，金额 ¥"
                        + order.getTotalAmount().toPlainString() + "，等待发货。",
                "ORDER", order.getOrderNo(), "/portal/orders");
    }

    /**
     * 当前用户订单分页查询，按创建时间倒序；可按订单状态筛选。
     */
    public PageResult<OrderVO> pageMyOrders(Long userId, long pageNum, long pageSize, Integer status) {
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("用户ID不合法");
        }
        if (status != null && !isValidStatus(status)) {
            throw new IllegalArgumentException("订单状态不合法：" + status);
        }
        long safePageNum = Math.max(pageNum, 1L);
        long safePageSize = Math.min(Math.max(pageSize, 1L), MAX_PAGE_SIZE);
        Page<Order> page = orderMapper.selectPage(new Page<>(safePageNum, safePageSize),
                new LambdaQueryWrapper<Order>()
                        .eq(Order::getUserId, userId)
                        .eq(Order::getIsDeleted, 0)
                        .eq(status != null, Order::getStatus, status)
                        .orderByDesc(Order::getCreatedAt)
                        .orderByDesc(Order::getId));
        List<OrderVO> records = page.getRecords().stream().map(this::toOrderVO).toList();
        return new PageResult<>(records, page.getTotal(), page.getCurrent(), page.getSize());
    }

    private boolean isValidStatus(Integer status) {
        return status == Order.STATUS_WAIT_PAY
                || status == Order.STATUS_PAID_NOT_SHIPPED
                || status == Order.STATUS_SHIPPED
                || status == Order.STATUS_COMPLETED
                || status == Order.STATUS_CANCELLED
                || status == Order.STATUS_ANOMALY;
    }

    private OrderVO toOrderVO(Order order) {
        OrderVO vo = new OrderVO();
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
