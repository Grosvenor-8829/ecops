package com.ecops.service.agent;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ecops.entity.LogisticsTrack;
import com.ecops.entity.Order;
import com.ecops.infrastructure.llm.AgentJsonParser;
import com.ecops.infrastructure.llm.DeepSeekClient;
import com.ecops.mapper.LogisticsTrackMapper;
import com.ecops.mapper.OrderMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 物流执行 Agent。
 * <p>工具：查物流轨迹、查时效。</p>
 * <p>允许动作：RESEND、INTERCEPT。</p>
 */
@Service
public class LogisticsAgent implements BaseAgent {

    private static final Logger log = LoggerFactory.getLogger(LogisticsAgent.class);

    private static final List<String> ALLOWED_ACTIONS = List.of("RESEND", "INTERCEPT");

    private final OrderMapper orderMapper;
    private final LogisticsTrackMapper logisticsTrackMapper;
    private final DeepSeekClient deepSeekClient;
    private final AgentJsonParser jsonParser;
    private final ObjectMapper objectMapper;
    private final ToolCallLogger toolCallLogger;

    public LogisticsAgent(OrderMapper orderMapper,
                          LogisticsTrackMapper logisticsTrackMapper,
                          DeepSeekClient deepSeekClient,
                          AgentJsonParser jsonParser,
                          ObjectMapper objectMapper,
                          ToolCallLogger toolCallLogger) {
        this.orderMapper = orderMapper;
        this.logisticsTrackMapper = logisticsTrackMapper;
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
        LogisticsTrack track = queryTrack(context, context.orderNo());
        LocalDateTime now = LocalDateTime.now();
        Long hoursSincePaid = hoursBetween(order.getPaidAt(), now);
        Long hoursSinceLastTrack = track == null ? null : hoursBetween(track.getLastTrackAt(), now);

        Map<String, Object> timingParams = new LinkedHashMap<>();
        timingParams.put("paidAt", AgentSupport.dateTimeText(order.getPaidAt()));
        timingParams.put("lastTrackAt",
                track == null ? null : AgentSupport.dateTimeText(track.getLastTrackAt()));
        Map<String, Object> timingResponse = new LinkedHashMap<>();
        timingResponse.put("hoursSincePaid", hoursSincePaid);
        timingResponse.put("hoursSinceLastTrack", hoursSinceLastTrack);
        toolCallLogger.record(context.stepId(), "查时效", timingParams, timingResponse);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("orderNo", order.getOrderNo());
        data.put("anomalyType", context.anomalyType());
        data.put("orderStatus", order.getStatus());
        data.put("orderStatusText", AgentSupport.orderStatusText(order.getStatus()));
        data.put("totalAmount", order.getTotalAmount());
        data.put("paidAt", AgentSupport.dateTimeText(order.getPaidAt()));
        data.put("hoursSincePaid", hoursSincePaid);
        if (track == null) {
            data.put("track", null);
        } else {
            Map<String, Object> trackData = new LinkedHashMap<>();
            trackData.put("status", track.getStatus());
            trackData.put("lastTrackAt", AgentSupport.dateTimeText(track.getLastTrackAt()));
            trackData.put("hoursSinceLastTrack", hoursSinceLastTrack);
            data.put("track", trackData);
        }

        String systemPrompt = AgentSupport.systemPrompt(
                "你是 ECops 的物流执行 Agent，负责查询物流轨迹与时效，并针对物流类异常给出处理建议。",
                ALLOWED_ACTIONS);
        String userPrompt = AgentSupport.userPrompt(
                context.orderNo(),
                context.anomalyType(),
                AgentSupport.chooseActionInstruction("物流轨迹、最后轨迹时间与订单支付时间", ALLOWED_ACTIONS),
                data,
                objectMapper);

        String rawOutput = deepSeekClient.chat(systemPrompt, userPrompt);
        AgentResult result = AgentSupport.toResult(jsonParser.parse(rawOutput), rawOutput, ALLOWED_ACTIONS);
        log.debug("LogisticsAgent 执行完成, orderNo={}, action={}, degraded={}",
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

    private LogisticsTrack queryTrack(AgentContext context, String orderNo) {
        LogisticsTrack track = logisticsTrackMapper.selectOne(new LambdaQueryWrapper<LogisticsTrack>()
                .eq(LogisticsTrack::getOrderNo, orderNo)
                .eq(LogisticsTrack::getIsDeleted, 0));
        toolCallLogger.record(context.stepId(), "查物流轨迹",
                Map.of("orderNo", orderNo), track);
        return track;
    }

    private Long hoursBetween(LocalDateTime from, LocalDateTime to) {
        if (from == null || to == null) {
            return null;
        }
        return Duration.between(from, to).toHours();
    }
}
