package com.ecops.service.agent;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ecops.entity.Order;
import com.ecops.entity.OrderItem;
import com.ecops.entity.Stock;
import com.ecops.entity.StockFlow;
import com.ecops.infrastructure.llm.AgentJsonParser;
import com.ecops.infrastructure.llm.DeepSeekClient;
import com.ecops.mapper.OrderItemMapper;
import com.ecops.mapper.OrderMapper;
import com.ecops.mapper.StockFlowMapper;
import com.ecops.mapper.StockMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 库存执行 Agent。
 * <p>工具：查可用库存、查库存流水。</p>
 * <p>允许动作：LOCK_STOCK、TRANSFER_STOCK、REPLENISH_STOCK（建议）。</p>
 */
@Service
public class InventoryAgent implements BaseAgent {

    private static final Logger log = LoggerFactory.getLogger(InventoryAgent.class);

    private static final List<String> ALLOWED_ACTIONS =
            List.of("LOCK_STOCK", "TRANSFER_STOCK", "REPLENISH_STOCK");

    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final StockMapper stockMapper;
    private final StockFlowMapper stockFlowMapper;
    private final DeepSeekClient deepSeekClient;
    private final AgentJsonParser jsonParser;
    private final ObjectMapper objectMapper;
    private final ToolCallLogger toolCallLogger;

    public InventoryAgent(OrderMapper orderMapper,
                          OrderItemMapper orderItemMapper,
                          StockMapper stockMapper,
                          StockFlowMapper stockFlowMapper,
                          DeepSeekClient deepSeekClient,
                          AgentJsonParser jsonParser,
                          ObjectMapper objectMapper,
                          ToolCallLogger toolCallLogger) {
        this.orderMapper = orderMapper;
        this.orderItemMapper = orderItemMapper;
        this.stockMapper = stockMapper;
        this.stockFlowMapper = stockFlowMapper;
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
        Map<Long, List<StockFlow>> flowsBySku = groupFlowsBySku(queryStockFlows(context, context.orderNo()));

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("orderNo", order.getOrderNo());
        data.put("anomalyType", context.anomalyType());
        data.put("orderStatus", order.getStatus());
        data.put("orderStatusText", AgentSupport.orderStatusText(order.getStatus()));
        data.put("totalAmount", order.getTotalAmount());
        data.put("paidAt", AgentSupport.dateTimeText(order.getPaidAt()));
        data.put("items", toItemData(context, items, flowsBySku));

        String systemPrompt = AgentSupport.systemPrompt(
                "你是 ECops 的库存执行 Agent，负责查询可用库存与库存流水，并针对库存类异常给出处理建议。",
                ALLOWED_ACTIONS);
        String userPrompt = AgentSupport.userPrompt(
                context.orderNo(),
                context.anomalyType(),
                AgentSupport.chooseActionInstruction("各 SKU 的可用库存、预占库存与库存流水", ALLOWED_ACTIONS),
                data,
                objectMapper);

        String rawOutput = deepSeekClient.chat(systemPrompt, userPrompt);
        AgentResult result = AgentSupport.toResult(jsonParser.parse(rawOutput), rawOutput, ALLOWED_ACTIONS);
        log.debug("InventoryAgent 执行完成, orderNo={}, action={}, degraded={}",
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

    private List<StockFlow> queryStockFlows(AgentContext context, String orderNo) {
        List<StockFlow> flows = stockFlowMapper.selectList(new LambdaQueryWrapper<StockFlow>()
                .eq(StockFlow::getOrderNo, orderNo)
                .eq(StockFlow::getIsDeleted, 0));
        List<StockFlow> result = flows == null ? List.of() : flows;
        toolCallLogger.record(context.stepId(), "查库存流水",
                Map.of("orderNo", orderNo), result);
        return result;
    }

    private Stock queryStock(AgentContext context, Long skuId) {
        Stock stock = stockMapper.selectOne(new LambdaQueryWrapper<Stock>()
                .eq(Stock::getSkuId, skuId)
                .eq(Stock::getIsDeleted, 0));
        toolCallLogger.record(context.stepId(), "查可用库存",
                Map.of("skuId", skuId), stock);
        return stock;
    }

    private Map<Long, List<StockFlow>> groupFlowsBySku(List<StockFlow> flows) {
        Map<Long, List<StockFlow>> result = new HashMap<>();
        for (StockFlow flow : flows) {
            result.computeIfAbsent(flow.getSkuId(), key -> new ArrayList<>()).add(flow);
        }
        return result;
    }

    private List<Map<String, Object>> toItemData(AgentContext context,
                                                 List<OrderItem> items,
                                                 Map<Long, List<StockFlow>> flowsBySku) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (OrderItem item : items) {
            Map<String, Object> itemData = new LinkedHashMap<>();
            itemData.put("skuId", item.getSkuId());
            itemData.put("quantity", item.getQuantity());

            Stock stock = queryStock(context, item.getSkuId());
            if (stock == null) {
                itemData.put("stock", null);
            } else {
                Map<String, Object> stockData = new LinkedHashMap<>();
                stockData.put("availableQty", stock.getAvailableQty());
                stockData.put("lockedQty", stock.getLockedQty());
                stockData.put("version", stock.getVersion());
                itemData.put("stock", stockData);
            }
            itemData.put("flows", toFlowData(flowsBySku.getOrDefault(item.getSkuId(), List.of())));
            result.add(itemData);
        }
        return result;
    }

    private List<Map<String, Object>> toFlowData(List<StockFlow> flows) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (StockFlow flow : flows) {
            Map<String, Object> flowData = new LinkedHashMap<>();
            flowData.put("bizType", flow.getBizType());
            flowData.put("changeQty", flow.getChangeQty());
            flowData.put("beforeQty", flow.getBeforeQty());
            flowData.put("afterQty", flow.getAfterQty());
            flowData.put("createdAt", AgentSupport.dateTimeText(flow.getCreatedAt()));
            result.add(flowData);
        }
        return result;
    }
}
