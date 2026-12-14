package com.ecops.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * 后台工作台统计视图对象。
 */
public class DashboardStatsVO {

    /** 近 7 日销售额趋势（含今日，按日期升序，无数据日期补 0） */
    private List<SalesTrendVO> salesTrend;

    /** 各状态订单数（6 种状态全量返回） */
    private List<OrderStatusDistributionVO> orderStatusDistribution;

    /** 库存预警 TOP10（可用库存 <= 10，按可用库存升序） */
    private List<StockVO> lowStockTop10;

    /** Agent 任务完成率（百分比 0~100，SUCCESS 任务数 / 全部未删除任务数） */
    private BigDecimal agentTaskCompletionRate;

    public List<SalesTrendVO> getSalesTrend() {
        return salesTrend;
    }

    public void setSalesTrend(List<SalesTrendVO> salesTrend) {
        this.salesTrend = salesTrend;
    }

    public List<OrderStatusDistributionVO> getOrderStatusDistribution() {
        return orderStatusDistribution;
    }

    public void setOrderStatusDistribution(List<OrderStatusDistributionVO> orderStatusDistribution) {
        this.orderStatusDistribution = orderStatusDistribution;
    }

    public List<StockVO> getLowStockTop10() {
        return lowStockTop10;
    }

    public void setLowStockTop10(List<StockVO> lowStockTop10) {
        this.lowStockTop10 = lowStockTop10;
    }

    public BigDecimal getAgentTaskCompletionRate() {
        return agentTaskCompletionRate;
    }

    public void setAgentTaskCompletionRate(BigDecimal agentTaskCompletionRate) {
        this.agentTaskCompletionRate = agentTaskCompletionRate;
    }
}
