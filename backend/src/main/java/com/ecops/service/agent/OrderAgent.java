package com.ecops.service.agent;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ecops.entity.Order;
import com.ecops.entity.OrderItem;
import com.ecops.infrastructure.llm.AgentJsonParser;
import com.ecops.infrastructure.llm.DeepSeekClient;
import com.ecops.mapper.OrderItemMapper;
import com.ecops.mapper.OrderMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 订单执行 Agent。
 * <p>工具：查订单状态、查订单明细。</p>
 * <p>允许动作：CANCEL_ORDER、CHANGE_ADDRESS。</p>
 */
@Service
public class OrderAgent implements BaseAgent {

    private static final Logger log = LoggerFactory.getLogger(OrderAgent.class);

    private static final List<String> ALLOWED_ACTIONS = List.of("CANCEL_ORDER", "CHANGE_ADDRESS");

    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final DeepSeekClient deepSeekClient;
    private final AgentJsonParser jsonParser;
    private final ObjectMapper objectMapper;
    private final ToolCallLogger toolCallLogger;

    public OrderAgent(OrderMapper orderMapper,
                      OrderItemMapper orderItemMapper,
                      DeepSeekClient deepSeekClient,
                      AgentJsonParser jsonParser,
                      ObjectMapper objectMapper,
                      ToolCallLogger toolCallLogger) {
        this.orderMapper = orderMapper;
        this.orderItemMapper = orderItemMapper;
        this.deepSeekClient = deepSeekClient;
        this.jsonParser = jsonParser;
        this.objectMapper = objectMapper;
        this.toolCallLogger = toolCallLogger;
    }

    @Override
    public AgentResult execute(AgentContext context) {
        Order order = queryOrder(context);
        if (order == null) {
            return AgentResult.fallback("订单不存在: " + context.orderNo(), null);
        }
        List<OrderItem> items = queryOrderItems(context, order.getId());

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("orderNo", order.getOrderNo());
        data.put("anomalyType", context.anomalyType());
        data.put("orderStatus", order.getStatus());
        data.put("orderStatusText", AgentSupport.orderStatusText(order.getStatus()));
        data.put("totalAmount", order.getTotalAmount());
        data.put("paidAt", AgentSupport.dateTimeText(order.getPaidAt()));
        data.put("receiverName", order.getReceiverName());
        data.put("receiverPhone", order.getReceiverPhone());
        data.put("receiverAddress", order.getReceiverAddress());
        data.put("items", toItemData(items));

        String systemPrompt = AgentSupport.systemPrompt(
                "你是 ECops 的订单执行 Agent，负责查询订单状态与订单明细，并针对订单类异常给出处理建议。",
                ALLOWED_ACTIONS);
        String userPrompt = AgentSupport.userPrompt(
                context.orderNo(),
                context.anomalyType(),
                AgentSupport.chooseActionInstruction("订单状态、收货信息与订单明细", ALLOWED_ACTIONS),
                data,
                objectMapper);

        String rawOutput = deepSeekClient.chat(systemPrompt, userPrompt);
        AgentResult result = AgentSupport.toResult(jsonParser.parse(rawOutput), rawOutput, ALLOWED_ACTIONS);
        log.debug("OrderAgent 执行完成, orderNo={}, action={}, degraded={}",
                context.orderNo(), result.action(), result.degraded());
        return result;
    }

    private Order queryOrder(AgentContext context) {
        Map<String, Object> params = Map.of("orderNo", context.orderNo());
        Order order = orderMapper.selectOne(new LambdaQueryWrapper<Order>()
                .eq(Order::getOrderNo, context.orderNo())
                .eq(Order::getIsDeleted, 0));
        toolCallLogger.record(context.stepId(), "查订单状态", params, order);
        return order;
    }

    private List<OrderItem> queryOrderItems(AgentContext context, Long orderId) {
        if (orderId == null) {
            return List.of();
        }
        List<OrderItem> items = orderItemMapper.selectList(new LambdaQueryWrapper<OrderItem>()
                .eq(OrderItem::getOrderId, orderId)
                .eq(OrderItem::getIsDeleted, 0));
        List<OrderItem> result = items == null ? List.of() : items;
        toolCallLogger.record(context.stepId(), "查订单明细",
                Map.of("orderId", orderId), result);
        return result;
    }

    private List<Map<String, Object>> toItemData(List<OrderItem> items) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (OrderItem item : items) {
            Map<String, Object> itemData = new LinkedHashMap<>();
            itemData.put("skuId", item.getSkuId());
            itemData.put("quantity", item.getQuantity());
            itemData.put("price", item.getPrice());
            itemData.put("totalPrice", item.getTotalPrice());
            result.add(itemData);
        }
        return result;
    }
}
