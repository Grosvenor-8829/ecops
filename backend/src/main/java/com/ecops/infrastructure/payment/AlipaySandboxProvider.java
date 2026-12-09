package com.ecops.infrastructure.payment;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Alipay 沙箱实现骨架。
 * <p>仅在 {@code payment.provider=alipay} 时装配；真实沙箱对接留待后续切片，
 * 当前为空实现，避免引入真实支付依赖。</p>
 */
@Component
@ConditionalOnProperty(name = "payment.provider", havingValue = "alipay")
public class AlipaySandboxProvider implements PaymentProvider {

    @Override
    public String createPayment(String orderNo, BigDecimal amount) {
        throw new UnsupportedOperationException("Alipay 沙箱支付尚未接入");
    }

    @Override
    public boolean verifyCallback(Map<String, String> params) {
        return false;
    }
}
