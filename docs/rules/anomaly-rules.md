# 异常订单判定规则 (E1~E5)

纯 Java 实现，不调用 LLM；定时/事件触发扫描，结果写入 `order_anomaly`。

- E1 支付成功库存扣减失败：`payment_record.status = SUCCESS` 且库存扣减阶段失败/库存不足，且订单状态待发货(20)。扣减失败记录写 `stock_flow`，订单置异常(60)。
- E2 发货超时：订单状态待发货(20) 且 `now - paid_at > 48h`。
- E3 物流轨迹停滞：物流状态运输中 且 `now - last_track_at > 72h`。
- E4 地址异常：`receiver_address` 为空，或 `receiver_phone` 不满足 `^1[3-9]\d{9}$`。
- E5 退款后库存未回滚：退款成功 且 无对应回滚流水 且 超过 10 分钟。

说明：ProductOpsAgent 的运营诊断不是异常订单，不写入 `order_anomaly`。
