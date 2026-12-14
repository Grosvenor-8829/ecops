package com.ecops.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ecops.dto.DashboardStatsVO;
import com.ecops.dto.OrderStatusDistributionVO;
import com.ecops.dto.SalesTrendVO;
import com.ecops.entity.AgentTask;
import com.ecops.entity.Order;
import com.ecops.mapper.AgentTaskMapper;
import com.ecops.mapper.OrderMapper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 后台工作台统计服务，全部数据来自真实表查询。
 */
@Service
public class DashboardService {

    private static final int TREND_DAYS = 7;
    private static final int LOW_STOCK_THRESHOLD = 10;
    private static final int LOW_STOCK_LIMIT = 10;

    /** 订单状态及展示名称，顺序固定 */
    private static final Map<Integer, String> ORDER_STATUS_NAMES = Map.of(
            Order.STATUS_WAIT_PAY, "待支付",
            Order.STATUS_PAID_NOT_SHIPPED, "已支付待发货",
            Order.STATUS_SHIPPED, "已发货",
            Order.STATUS_COMPLETED, "已完成",
            Order.STATUS_CANCELLED, "已取消",
            Order.STATUS_ANOMALY, "异常"
    );
    private static final List<Integer> ORDER_STATUS_ORDER = List.of(
            Order.STATUS_WAIT_PAY,
            Order.STATUS_PAID_NOT_SHIPPED,
            Order.STATUS_SHIPPED,
            Order.STATUS_COMPLETED,
            Order.STATUS_CANCELLED,
            Order.STATUS_ANOMALY
    );

    private final OrderMapper orderMapper;
    private final AgentTaskMapper agentTaskMapper;
    private final StockService stockService;

    public DashboardService(OrderMapper orderMapper,
                            AgentTaskMapper agentTaskMapper,
                            StockService stockService) {
        this.orderMapper = orderMapper;
        this.agentTaskMapper = agentTaskMapper;
        this.stockService = stockService;
    }

    /**
     * 工作台真实统计：近 7 日销售额、订单状态分布、库存预警 TOP10、Agent 任务完成率。
     */
    public DashboardStatsVO getStats() {
        DashboardStatsVO stats = new DashboardStatsVO();
        stats.setSalesTrend(buildSalesTrend());
        stats.setOrderStatusDistribution(buildOrderStatusDistribution());
        stats.setLowStockTop10(stockService
                .pageStocks(1, LOW_STOCK_LIMIT, null, true, LOW_STOCK_THRESHOLD)
                .getRecords());
        stats.setAgentTaskCompletionRate(buildAgentTaskCompletionRate());
        return stats;
    }

    private List<SalesTrendVO> buildSalesTrend() {
        LocalDate today = LocalDate.now();
        LocalDate startDate = today.minusDays(TREND_DAYS - 1L);
        List<SalesTrendVO> rows = orderMapper.selectSalesTrend(
                startDate.atStartOfDay(), today.plusDays(1).atStartOfDay());

        Map<String, BigDecimal> amountByDate = new HashMap<>();
        if (rows != null) {
            for (SalesTrendVO row : rows) {
                if (row.getDate() != null) {
                    amountByDate.put(row.getDate(),
                            row.getAmount() == null ? BigDecimal.ZERO : row.getAmount());
                }
            }
        }

        List<SalesTrendVO> result = new ArrayList<>(TREND_DAYS);
        for (int i = 0; i < TREND_DAYS; i++) {
            String date = startDate.plusDays(i).toString();
            BigDecimal amount = amountByDate.getOrDefault(date, BigDecimal.ZERO)
                    .setScale(2, RoundingMode.HALF_UP);
            SalesTrendVO item = new SalesTrendVO();
            item.setDate(date);
            item.setAmount(amount);
            result.add(item);
        }
        return result;
    }

    private List<OrderStatusDistributionVO> buildOrderStatusDistribution() {
        List<OrderStatusDistributionVO> rows = orderMapper.selectOrderStatusDistribution();
        Map<Integer, Long> countByStatus = new HashMap<>();
        if (rows != null) {
            for (OrderStatusDistributionVO row : rows) {
                if (row.getStatus() != null) {
                    countByStatus.put(row.getStatus(),
                            row.getCount() == null ? 0L : row.getCount());
                }
            }
        }
        List<OrderStatusDistributionVO> result = new ArrayList<>(ORDER_STATUS_ORDER.size());
        for (Integer status : ORDER_STATUS_ORDER) {
            OrderStatusDistributionVO item = new OrderStatusDistributionVO();
            item.setStatus(status);
            item.setStatusName(ORDER_STATUS_NAMES.get(status));
            item.setCount(countByStatus.getOrDefault(status, 0L));
            result.add(item);
        }
        return result;
    }

    private BigDecimal buildAgentTaskCompletionRate() {
        long total = agentTaskMapper.selectCount(new LambdaQueryWrapper<AgentTask>()
                .eq(AgentTask::getIsDeleted, 0));
        if (total <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        long success = agentTaskMapper.selectCount(new LambdaQueryWrapper<AgentTask>()
                .eq(AgentTask::getIsDeleted, 0)
                .eq(AgentTask::getStatus, AgentTask.STATUS_SUCCESS));
        return BigDecimal.valueOf(success * 100L)
                .divide(BigDecimal.valueOf(total), 2, RoundingMode.HALF_UP);
    }
}
