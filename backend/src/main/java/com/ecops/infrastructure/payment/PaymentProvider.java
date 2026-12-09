package com.ecops.infrastructure.payment;

import java.math.BigDecimal;
import java.util.Map;

/**
 * 支付网关抽象。
 * <p>通过启动配置 {@code payment.provider} 在 Mock 与 Alipay 沙箱实现之间切换，
 * 业务层只依赖本接口，不感知具体支付渠道。</p>
 */
public interface PaymentProvider {

    /**
     * 发起支付，返回第三方交易号。
     *
     * @param orderNo 订单号
     * @param amount  支付金额
     * @return 第三方交易号
     */
    String createPayment(String orderNo, BigDecimal amount);

    /**
     * 校验支付回调签名。
     *
     * @param params 回调参数
     * @return 校验是否通过
     */
    boolean verifyCallback(Map<String, String> params);
}
