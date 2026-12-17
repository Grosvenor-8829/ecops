package com.ecops.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ecops.dto.OrderCreateRequest;
import com.ecops.dto.OrderItemRequest;
import com.ecops.entity.Order;
import com.ecops.entity.OrderItem;
import com.ecops.entity.Sku;
import com.ecops.entity.Spu;
import com.ecops.entity.Stock;
import com.ecops.entity.StockFlow;
import com.ecops.entity.UserMessage;
import com.ecops.mapper.OrderItemMapper;
import com.ecops.mapper.OrderMapper;
import com.ecops.mapper.SkuMapper;
import com.ecops.mapper.SpuMapper;
import com.ecops.mapper.StockFlowMapper;
import com.ecops.mapper.StockMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 订单库存三段式服务。
 * <p>下单预占（LOCK）→ 支付成功扣减（DEDUCT）→ 支付失败/超时释放（RELEASE）。
 * 每段操作均：</p>
 * <ul>
 *     <li>使用 {@code stock.version} 条件更新实现乐观锁；</li>
 *     <li>同步写入一条 {@code stock_flow} 流水；</li>
 *     <li>流水的 {@code before_qty/after_qty} 记录可用库存变更前后值。</li>
 * </ul>
 */
@Service
public class OrderService {

    private static final DateTimeFormatter ORDER_NO_FORMATTER =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

    /** 兼容旧契约（仅传 addressId）时的演示收货信息，保证 E4 判定不误报 */
    private static final String DEMO_RECEIVER_NAME = "演示用户";
    private static final String DEMO_RECEIVER_PHONE = "13800138000";
    private static final String DEMO_RECEIVER_ADDRESS_PREFIX = "演示收货地址#";

    private final StockMapper stockMapper;
    private final StockFlowMapper stockFlowMapper;
    private final SkuMapper skuMapper;
    private final SpuMapper spuMapper;
    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final CartService cartService;
    private final UserMessageService userMessageService;

    public OrderService(StockMapper stockMapper,
                        StockFlowMapper stockFlowMapper,
                        SkuMapper skuMapper,
                        SpuMapper spuMapper,
                        OrderMapper orderMapper,
                        OrderItemMapper orderItemMapper,
                        CartService cartService,
                        UserMessageService userMessageService) {
        this.stockMapper = stockMapper;
        this.stockFlowMapper = stockFlowMapper;
        this.skuMapper = skuMapper;
        this.spuMapper = spuMapper;
        this.orderMapper = orderMapper;
        this.orderItemMapper = orderItemMapper;
        this.cartService = cartService;
        this.userMessageService = userMessageService;
    }

    /**
     * 下单：支持单商品（兼容旧契约）或多商品明细；按 sku 单价汇总总价，
     * 写订单与多条明细，并在同一事务内逐项执行 LOCK 段预占库存。
     * <p>订单、明细、库存流水、购物车条目清理在同一事务内，任一步失败全部回滚。</p>
     *
     * @param userId  下单用户ID
     * @param request 下单请求（items 或 skuId/quantity；receiverName / receiverPhone / receiverAddress）
     * @return 订单ID
     */
    @Transactional(rollbackFor = Exception.class)
    public Long createOrder(Long userId, OrderCreateRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("用户ID不合法");
        }

        String receiverName = trimToNull(request.getReceiverName());
        String receiverPhone = trimToNull(request.getReceiverPhone());
        String receiverAddress = trimToNull(request.getReceiverAddress());
        if (receiverName == null && receiverPhone == null && receiverAddress == null
                && request.getAddressId() != null) {
            // 兼容旧契约：仅传 addressId 时使用演示收货信息
            receiverName = DEMO_RECEIVER_NAME;
            receiverPhone = DEMO_RECEIVER_PHONE;
            receiverAddress = DEMO_RECEIVER_ADDRESS_PREFIX + request.getAddressId();
        }
        if (receiverName == null || receiverPhone == null || receiverAddress == null) {
            throw new IllegalArgumentException("收货人姓名、手机号、地址不能为空");
        }
        if (receiverName.length() > 50) {
            throw new IllegalArgumentException("收货人姓名长度不能超过 50");
        }
        if (receiverPhone.length() > 20) {
            throw new IllegalArgumentException("收货人手机号长度不能超过 20");
        }
        if (receiverAddress.length() > 255) {
            throw new IllegalArgumentException("收货地址长度不能超过 255");
        }

        List<ResolvedOrderLine> lines = resolveOrderLines(request);
        BigDecimal totalAmount = BigDecimal.ZERO;
        for (ResolvedOrderLine line : lines) {
            totalAmount = totalAmount.add(line.totalPrice());
        }

        String orderNo = generateOrderNo();
        Order order = new Order();
        order.setOrderNo(orderNo);
        order.setUserId(userId);
        order.setTotalAmount(totalAmount.setScale(2, RoundingMode.HALF_UP));
        order.setStatus(Order.STATUS_WAIT_PAY);
        order.setReceiverName(receiverName);
        order.setReceiverPhone(receiverPhone);
        order.setReceiverAddress(receiverAddress);
        orderMapper.insert(order);

        for (ResolvedOrderLine line : lines) {
            OrderItem item = new OrderItem();
            item.setOrderId(order.getId());
            item.setSkuId(line.skuId());
            item.setQuantity(line.quantity());
            item.setPrice(line.unitPrice());
            item.setTotalPrice(line.totalPrice());
            orderItemMapper.insert(item);
        }

        // 第一段：下单预占（逐项执行，任一失败由事务整体回滚）
        for (ResolvedOrderLine line : lines) {
            lockStock(orderNo, line.skuId(), line.quantity());
        }

        // 购物车下单：同一事务内软删除对应购物车条目
        cartService.removeSelectedItems(userId, request.getCartItemIds());

        userMessageService.sendMessage(userId, UserMessage.TYPE_ORDER, "订单已创建，待支付",
                "订单 " + orderNo + " 已提交，金额 ¥" + order.getTotalAmount().toPlainString()
                        + "，请尽快完成支付。",
                "ORDER", orderNo, "/portal/orders");
        return order.getId();
    }

    /**
     * 解析并校验下单明细：items 非空时使用 items（重复 SKU 合并数量），否则兼容旧 skuId/quantity。
     */
    private List<ResolvedOrderLine> resolveOrderLines(OrderCreateRequest request) {
        Map<Long, Integer> merged = new LinkedHashMap<>();
        List<OrderItemRequest> itemRequests = request.getItems();
        if (itemRequests != null && !itemRequests.isEmpty()) {
            for (OrderItemRequest itemRequest : itemRequests) {
                if (itemRequest == null) {
                    throw new IllegalArgumentException("订单明细不能为空");
                }
                Long skuId = itemRequest.getSkuId();
                Integer quantity = itemRequest.getQuantity();
                if (skuId == null) {
                    throw new IllegalArgumentException("skuId 不能为空");
                }
                if (quantity == null || quantity <= 0) {
                    throw new IllegalArgumentException("购买数量必须大于 0");
                }
                int mergedQuantity = merged.merge(skuId, quantity, Integer::sum);
                if (mergedQuantity <= 0) {
                    throw new IllegalArgumentException("购买数量不合法");
                }
            }
        } else {
            Long skuId = request.getSkuId();
            Integer quantity = request.getQuantity();
            if (skuId == null) {
                throw new IllegalArgumentException("skuId 不能为空");
            }
            if (quantity == null || quantity <= 0) {
                throw new IllegalArgumentException("购买数量必须大于 0");
            }
            merged.put(skuId, quantity);
        }
        if (merged.isEmpty()) {
            throw new IllegalArgumentException("订单明细不能为空");
        }

        List<ResolvedOrderLine> lines = new ArrayList<>(merged.size());
        List<Long> sortedSkuIds = new ArrayList<>(merged.keySet());
        sortedSkuIds.sort(Long::compareTo);
        for (Long skuId : sortedSkuIds) {
            Integer quantity = merged.get(skuId);
            Sku sku = requireOnShelfSku(skuId);
            BigDecimal unitPrice = sku.getPrice();
            BigDecimal lineTotal = unitPrice.multiply(BigDecimal.valueOf(quantity))
                    .setScale(2, RoundingMode.HALF_UP);
            lines.add(new ResolvedOrderLine(skuId, quantity, unitPrice, lineTotal));
        }
        return lines;
    }

    private Sku requireOnShelfSku(Long skuId) {
        Sku sku = skuMapper.selectById(skuId);
        if (sku == null || Integer.valueOf(1).equals(sku.getIsDeleted())) {
            throw new IllegalArgumentException("商品不存在：skuId=" + skuId);
        }
        if (!Integer.valueOf(Sku.STATUS_ON).equals(sku.getStatus())) {
            throw new IllegalArgumentException("商品SKU已下架：skuId=" + skuId);
        }
        Spu spu = sku.getSpuId() == null ? null : spuMapper.selectById(sku.getSpuId());
        if (spu == null || Integer.valueOf(1).equals(spu.getIsDeleted())
                || !Integer.valueOf(Spu.STATUS_ON).equals(spu.getStatus())) {
            throw new IllegalArgumentException("商品已下架：skuId=" + skuId);
        }
        return sku;
    }

    private record ResolvedOrderLine(Long skuId, Integer quantity,
                                     BigDecimal unitPrice, BigDecimal totalPrice) {
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * 第一段：下单预占。
     *
     * @param orderNo  订单号
     * @param skuId    商品SKU ID
     * @param quantity 购买数量
     */
    @Transactional(rollbackFor = Exception.class)
    public void lockStock(String orderNo, Long skuId, Integer quantity) {
        checkArgs(orderNo, skuId, quantity);
        Stock stock = requireStock(skuId);
        int beforeQty = stock.getAvailableQty();
        if (beforeQty < quantity) {
            throw new IllegalArgumentException("库存不足：skuId=" + skuId
                    + "，可用=" + beforeQty + "，需要=" + quantity);
        }

        int updated = stockMapper.lockStock(stock.getId(), quantity, stock.getVersion());
        if (updated != 1) {
            throw new IllegalStateException("库存预占失败：库存已被并发修改，请重试");
        }

        saveFlow(orderNo, skuId, StockFlow.BIZ_LOCK, quantity, beforeQty, beforeQty - quantity);
    }

    /**
     * 第二段：支付成功真实扣减。
     * <p>扣减失败即为 E1 异常触发场景。</p>
     *
     * @param orderNo  订单号
     * @param skuId    商品SKU ID
     * @param quantity 扣减数量
     */
    @Transactional(rollbackFor = Exception.class)
    public void deductStock(String orderNo, Long skuId, Integer quantity) {
        checkArgs(orderNo, skuId, quantity);
        Stock stock = requireStock(skuId);
        if (stock.getLockedQty() < quantity) {
            throw new IllegalArgumentException("预占库存不足：skuId=" + skuId
                    + "，预占=" + stock.getLockedQty() + "，需要=" + quantity);
        }

        int beforeQty = stock.getAvailableQty();
        int updated = stockMapper.deductStock(stock.getId(), quantity, stock.getVersion());
        if (updated != 1) {
            throw new IllegalStateException("库存扣减失败：库存已被并发修改，请重试");
        }

        // 扣减阶段可用库存不变，before_qty 与 after_qty 相同
        saveFlow(orderNo, skuId, StockFlow.BIZ_DEDUCT, quantity, beforeQty, beforeQty);
    }

    /**
     * 第三段：支付失败/超时释放预占。
     *
     * @param orderNo  订单号
     * @param skuId    商品SKU ID
     * @param quantity 释放数量
     */
    @Transactional(rollbackFor = Exception.class)
    public void releaseStock(String orderNo, Long skuId, Integer quantity) {
        checkArgs(orderNo, skuId, quantity);
        Stock stock = requireStock(skuId);
        if (stock.getLockedQty() < quantity) {
            throw new IllegalArgumentException("预占库存不足：skuId=" + skuId
                    + "，预占=" + stock.getLockedQty() + "，需要=" + quantity);
        }

        int beforeQty = stock.getAvailableQty();
        int updated = stockMapper.releaseStock(stock.getId(), quantity, stock.getVersion());
        if (updated != 1) {
            throw new IllegalStateException("库存释放失败：库存已被并发修改，请重试");
        }

        saveFlow(orderNo, skuId, StockFlow.BIZ_RELEASE, quantity, beforeQty, beforeQty + quantity);
    }

    private Stock requireStock(Long skuId) {
        Stock stock = stockMapper.selectOne(new LambdaQueryWrapper<Stock>()
                .eq(Stock::getSkuId, skuId)
                .eq(Stock::getIsDeleted, 0));
        if (stock == null) {
            throw new IllegalArgumentException("库存记录不存在：skuId=" + skuId);
        }
        return stock;
    }

    private void saveFlow(String orderNo, Long skuId, String bizType,
                          Integer quantity, Integer beforeQty, Integer afterQty) {
        StockFlow flow = new StockFlow();
        flow.setOrderNo(orderNo);
        flow.setSkuId(skuId);
        flow.setBizType(bizType);
        flow.setChangeQty(quantity);
        flow.setBeforeQty(beforeQty);
        flow.setAfterQty(afterQty);
        stockFlowMapper.insert(flow);
    }

    private String generateOrderNo() {
        return "EC" + LocalDateTime.now().format(ORDER_NO_FORMATTER)
                + ThreadLocalRandom.current().nextInt(1000, 10000);
    }

    private void checkArgs(String orderNo, Long skuId, Integer quantity) {
        if (orderNo == null || orderNo.isBlank()) {
            throw new IllegalArgumentException("订单号不能为空");
        }
        if (skuId == null) {
            throw new IllegalArgumentException("skuId 不能为空");
        }
        if (quantity == null || quantity <= 0) {
            throw new IllegalArgumentException("购买数量必须大于 0");
        }
    }
}
