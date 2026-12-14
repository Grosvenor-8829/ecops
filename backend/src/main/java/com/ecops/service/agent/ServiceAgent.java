package com.ecops.service.agent;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ecops.entity.CouponTemplate;
import com.ecops.entity.Order;
import com.ecops.entity.OrderAnomaly;
import com.ecops.infrastructure.llm.AgentJsonParser;
import com.ecops.infrastructure.llm.DeepSeekClient;
import com.ecops.mapper.CouponTemplateMapper;
import com.ecops.mapper.OrderAnomalyMapper;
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
 * 客服执行 Agent。
 * <p>工具：查工单（复用 {@code order_anomaly} 记录）、查补偿规则（本地规则表）、查优惠券模板。</p>
 * <p>允许动作：ISSUE_COUPON、REPLY_USER。</p>
 */
@Service
public class ServiceAgent implements BaseAgent {

    private static final Logger log = LoggerFactory.getLogger(ServiceAgent.class);

    private static final List<String> ALLOWED_ACTIONS = List.of("ISSUE_COUPON", "REPLY_USER");

    /**
     * E1 补偿优惠券金额（元）。
     */
    private static final int E1_COUPON_AMOUNT = 10;

    /**
     * E2 补偿优惠券金额（元）。
     */
    private static final int E2_COUPON_AMOUNT = 20;

    /**
     * E3 补偿优惠券金额（元）。
     */
    private static final int E3_COUPON_AMOUNT = 10;

    /**
     * E4 补偿优惠券金额（元）。
     */
    private static final int E4_COUPON_AMOUNT = 5;

    /**
     * E5 补偿优惠券金额（元）。
     */
    private static final int E5_COUPON_AMOUNT = 20;

    /**
     * 本地补偿规则，仅实现优惠券形式，符合宪法业务范围约束。
     */
    private static final Map<String, String> COMPENSATION_RULES = Map.of(
            "E1", "发放 " + E1_COUPON_AMOUNT + " 元优惠券",
            "E2", "发放 " + E2_COUPON_AMOUNT + " 元优惠券",
            "E3", "发放 " + E3_COUPON_AMOUNT + " 元优惠券",
            "E4", "发放 " + E4_COUPON_AMOUNT + " 元优惠券",
            "E5", "发放 " + E5_COUPON_AMOUNT + " 元优惠券");

    private final OrderMapper orderMapper;
    private final OrderAnomalyMapper orderAnomalyMapper;
    private final CouponTemplateMapper couponTemplateMapper;
    private final DeepSeekClient deepSeekClient;
    private final AgentJsonParser jsonParser;
    private final ObjectMapper objectMapper;
    private final ToolCallLogger toolCallLogger;

    public ServiceAgent(OrderMapper orderMapper,
                        OrderAnomalyMapper orderAnomalyMapper,
                        CouponTemplateMapper couponTemplateMapper,
                        DeepSeekClient deepSeekClient,
                        AgentJsonParser jsonParser,
                        ObjectMapper objectMapper,
                        ToolCallLogger toolCallLogger) {
        this.orderMapper = orderMapper;
        this.orderAnomalyMapper = orderAnomalyMapper;
        this.couponTemplateMapper = couponTemplateMapper;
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
        List<OrderAnomaly> tickets = queryTickets(context, context.orderNo());
        String compensationRule = COMPENSATION_RULES.getOrDefault(
                context.anomalyType(), "无匹配补偿规则");
        toolCallLogger.record(context.stepId(), "查补偿规则",
                Map.of("anomalyType", context.anomalyType()), compensationRule);
        List<CouponTemplate> couponTemplates = queryCouponTemplates(context);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("orderNo", order.getOrderNo());
        data.put("anomalyType", context.anomalyType());
        data.put("orderStatus", order.getStatus());
        data.put("orderStatusText", AgentSupport.orderStatusText(order.getStatus()));
        data.put("totalAmount", order.getTotalAmount());
        data.put("paidAt", AgentSupport.dateTimeText(order.getPaidAt()));
        data.put("tickets", toTicketData(tickets));
        data.put("compensationRule", compensationRule);
        data.put("couponTemplates", toCouponTemplateData(couponTemplates));

        String systemPrompt = AgentSupport.systemPrompt(
                "你是 ECops 的客服执行 Agent，负责查询异常工单与补偿规则，并给出客服处理建议。",
                ALLOWED_ACTIONS);
        String userPrompt = AgentSupport.userPrompt(
                context.orderNo(),
                context.anomalyType(),
                AgentSupport.chooseActionInstruction("异常工单与补偿规则", ALLOWED_ACTIONS),
                data,
                objectMapper);

        String rawOutput = deepSeekClient.chat(systemPrompt, userPrompt);
        AgentResult result = AgentSupport.toResult(jsonParser.parse(rawOutput), rawOutput, ALLOWED_ACTIONS);
        log.debug("ServiceAgent 执行完成, orderNo={}, action={}, degraded={}",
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

    private List<OrderAnomaly> queryTickets(AgentContext context, String orderNo) {
        List<OrderAnomaly> tickets = orderAnomalyMapper.selectList(new LambdaQueryWrapper<OrderAnomaly>()
                .eq(OrderAnomaly::getOrderNo, orderNo)
                .eq(OrderAnomaly::getIsDeleted, 0)
                .orderByDesc(OrderAnomaly::getDetectTime));
        List<OrderAnomaly> result = tickets == null ? List.of() : tickets;
        toolCallLogger.record(context.stepId(), "查异常工单",
                Map.of("orderNo", orderNo), result);
        return result;
    }

    private List<CouponTemplate> queryCouponTemplates(AgentContext context) {
        List<CouponTemplate> templates = couponTemplateMapper.selectList(new LambdaQueryWrapper<CouponTemplate>()
                .eq(CouponTemplate::getIsDeleted, 0)
                .eq(CouponTemplate::getStatus, CouponTemplate.STATUS_ENABLED));
        List<CouponTemplate> result = templates == null ? List.of() : templates;
        toolCallLogger.record(context.stepId(), "查优惠券模板", Map.of(), result);
        return result;
    }

    private List<Map<String, Object>> toCouponTemplateData(List<CouponTemplate> templates) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (CouponTemplate template : templates) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("templateId", template.getId());
            item.put("name", template.getName());
            item.put("amount", template.getAmount());
            item.put("threshold", template.getThreshold());
            item.put("totalQty", template.getTotalQty());
            item.put("issuedQty", template.getIssuedQty());
            item.put("status", template.getStatus());
            result.add(item);
        }
        return result;
    }

    private List<Map<String, Object>> toTicketData(List<OrderAnomaly> tickets) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (OrderAnomaly ticket : tickets) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("ticketId", ticket.getId());
            item.put("anomalyType", ticket.getAnomalyType());
            item.put("status", ticket.getStatus());
            item.put("statusText", AgentSupport.anomalyStatusText(ticket.getStatus()));
            item.put("detectTime", AgentSupport.dateTimeText(ticket.getDetectTime()));
            result.add(item);
        }
        return result;
    }
}
