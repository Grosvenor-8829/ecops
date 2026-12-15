package com.ecops.dto;

import java.util.List;

/**
 * 后台订单详情视图对象：订单基础信息 + 明细 + 支付 + 物流 + 异常摘要。
 */
public class OrderDetailVO extends OrderVO {

    private List<OrderItemVO> items;
    private List<OrderPaymentVO> payments;
    private OrderLogisticsVO logistics;
    private List<OrderAnomalySummaryVO> anomalies;

    public List<OrderItemVO> getItems() {
        return items;
    }

    public void setItems(List<OrderItemVO> items) {
        this.items = items;
    }

    public List<OrderPaymentVO> getPayments() {
        return payments;
    }

    public void setPayments(List<OrderPaymentVO> payments) {
        this.payments = payments;
    }

    public OrderLogisticsVO getLogistics() {
        return logistics;
    }

    public void setLogistics(OrderLogisticsVO logistics) {
        this.logistics = logistics;
    }

    public List<OrderAnomalySummaryVO> getAnomalies() {
        return anomalies;
    }

    public void setAnomalies(List<OrderAnomalySummaryVO> anomalies) {
        this.anomalies = anomalies;
    }
}
