package com.ecops.infrastructure.payment;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Mock 支付实现：默认启用，用于本地开发与答辩演示。
 * <p>不发起任何外部网络请求。</p>
 */
@Component
@ConditionalOnProperty(name = "payment.provider", havingValue = "mock", matchIfMissing = true)
public class MockPaymentProvider implements PaymentProvider {

    @Override
    public String createPayment(String orderNo, BigDecimal amount) {
        return "MOCK-" + orderNo;
    }

    @Override
    public boolean verifyCallback(Map<String, String> params) {
        return true;
    }
}
