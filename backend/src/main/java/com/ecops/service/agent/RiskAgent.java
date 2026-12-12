package com.ecops.service.agent;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ecops.entity.Order;
import com.ecops.entity.PaymentRecord;
import com.ecops.entity.RefundRecord;
import com.ecops.infrastructure.llm.AgentJsonParser;
import com.ecops.infrastructure.llm.DeepSeekClient;
import com.ecops.mapper.OrderMapper;
import com.ecops.mapper.PaymentRecordMapper;
import com.ecops.mapper.RefundRecordMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 支付/风控执行 Agent。
 * <p>工具：查支付流水、查风控规则（本地规则清单）。</p>
 * <p>允许动作：REFUND_MONEY、BLOCK_ACTION。</p>
 */
@Service
public class RiskAgent implements BaseAgent {

    private static final Logger log = LoggerFactory.getLogger(RiskAgent.class);

    private static final List<String> ALLOWED_ACTIONS = List.of("REFUND_MONEY", "BLOCK_ACTION");

    /**
     * 单笔退款金额风控阈值（元）。
     */
    private static final long REFUND_BLOCK_THRESHOLD_YUAN = 500L;

    /**
     * 本地风控规则清单，不做外部风控系统集成。
     */
    private static final List<String> RISK_RULES = List.of(
            "单笔退款金额超过 " + REFUND_BLOCK_THRESHOLD_YUAN + " 元时，建议 BLOCK_ACTION 并转人工复核",
            "同一订单存在多条 SUCCESS 退款流水时，建议 BLOCK_ACTION",
            "支付成功但退款流水缺失或失败时，可建议 REFUND_MONEY");

    private final OrderMapper orderMapper;
    private final PaymentRecordMapper paymentRecordMapper;
    private final RefundRecordMapper refundRecordMapper;
    private final DeepSeekClient deepSeekClient;
    private final AgentJsonParser jsonParser;
    private final ObjectMapper objectMapper;
    private final ToolCallLogger toolCallLogger;

    public RiskAgent(OrderMapper orderMapper,
                     PaymentRecordMapper paymentRecordMapper,
                     RefundRecordMapper refundRecordMapper,
                     DeepSeekClient deepSeekClient,
                     AgentJsonParser jsonParser,
                     ObjectMapper objectMapper,
                     ToolCallLogger toolCallLogger) {
        this.orderMapper = orderMapper;
        this.paymentRecordMapper = paymentRecordMapper;
        this.refundRecordMapper = refundRecordMapper;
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
        List<PaymentRecord> payments = queryPayments(context, context.orderNo());
        List<RefundRecord> refunds = queryRefunds(context, context.orderNo());

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("orderNo", order.getOrderNo());
        data.put("anomalyType", context.anomalyType());
        data.put("orderStatus", order.getStatus());
        data.put("orderStatusText", AgentSupport.orderStatusText(order.getStatus()));
        data.put("totalAmount", order.getTotalAmount());
        data.put("paidAt", AgentSupport.dateTimeText(order.getPaidAt()));
        data.put("payments", toPaymentData(payments));
        data.put("refunds", toRefundData(refunds));
        data.put("riskRules", RISK_RULES);
        toolCallLogger.record(context.stepId(), "查风控规则",
                Map.of("anomalyType", context.anomalyType()), RISK_RULES);

        String systemPrompt = AgentSupport.systemPrompt(
                "你是 ECops 的支付风控执行 Agent，负责查询支付流水与退款流水，并结合本地风控规则给出处理建议。",
                ALLOWED_ACTIONS);
        String userPrompt = AgentSupport.userPrompt(
                context.orderNo(),
                context.anomalyType(),
                AgentSupport.chooseActionInstruction("支付流水、退款流水与风控规则", ALLOWED_ACTIONS),
                data,
                objectMapper);

        String rawOutput = deepSeekClient.chat(systemPrompt, userPrompt);
        AgentResult result = AgentSupport.toResult(jsonParser.parse(rawOutput), rawOutput, ALLOWED_ACTIONS);
        log.debug("RiskAgent 执行完成, orderNo={}, action={}, degraded={}",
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

    private List<PaymentRecord> queryPayments(AgentContext context, String orderNo) {
        List<PaymentRecord> records = paymentRecordMapper.selectList(new LambdaQueryWrapper<PaymentRecord>()
                .eq(PaymentRecord::getOrderNo, orderNo));
        List<PaymentRecord> result = records == null ? List.of() : records;
        toolCallLogger.record(context.stepId(), "查支付流水",
                Map.of("orderNo", orderNo), result);
        return result;
    }

    private List<RefundRecord> queryRefunds(AgentContext context, String orderNo) {
        List<RefundRecord> records = refundRecordMapper.selectList(new LambdaQueryWrapper<RefundRecord>()
                .eq(RefundRecord::getOrderNo, orderNo));
        List<RefundRecord> result = records == null ? List.of() : records;
        toolCallLogger.record(context.stepId(), "查退款流水",
                Map.of("orderNo", orderNo), result);
        return result;
    }

    private List<Map<String, Object>> toPaymentData(List<PaymentRecord> payments) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (PaymentRecord payment : payments) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("payNo", payment.getPayNo());
            item.put("status", payment.getStatus());
            item.put("amount", payment.getAmount());
            item.put("createdAt", AgentSupport.dateTimeText(payment.getCreatedAt()));
            result.add(item);
        }
        return result;
    }

    private List<Map<String, Object>> toRefundData(List<RefundRecord> refunds) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (RefundRecord refund : refunds) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("refundNo", refund.getRefundNo());
            item.put("status", refund.getStatus());
            item.put("amount", refund.getAmount());
            item.put("createdAt", AgentSupport.dateTimeText(refund.getCreatedAt()));
            result.add(item);
        }
        return result;
    }
}
