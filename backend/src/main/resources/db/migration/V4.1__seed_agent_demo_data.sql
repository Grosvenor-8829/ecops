-- =====================================================================
-- ECops 切片6/7：Agent 演示任务种子数据
-- V4.1__seed_agent_demo_data.sql
--
-- 说明：
--   1. 在 V4（agent_approval / run_snapshot / run_snapshot_event）之后、
--      V5.1（实验导出数据，引用 task_id 1~4）之前执行。
--   2. 固定插入 agent_task id 1~4、对应 agent_step、agent_approval、
--      run_snapshot、run_snapshot_event，保证 V5.1 的 task_id 1~4 可追溯。
--   3. 任务关联 V2.1 的固定演示订单号（EC-DEMO-E1-001 / E1-002 / E2-001 / E2-002）。
--   4. 仅用于演示与回放联调，非运行时生成。
-- =====================================================================

-- ---------------------------------------------------------------------
-- Agent 任务 4 条（id 1~4，与 V5.1 引用一致）
-- ---------------------------------------------------------------------
INSERT INTO agent_task (id, order_no, anomaly_type, status, result_plan, created_at) VALUES
(1, 'EC-DEMO-E1-001', 'E1', 'SUCCESS',
 '订单：EC-DEMO-E1-001；异常：E1\n最终动作：REFUND_MONEY\n参数：{"orderNo":"EC-DEMO-E1-001","amount":99.00}\n理由：支付成功但库存扣减失败，建议原路退款\n仲裁依据：资金安全优先：退款操作\n冲突检测：NONE\n审批：需要人工审批（库存/物流/资金写操作）',
 '2026-12-14 09:10:00'),
(2, 'EC-DEMO-E1-002', 'E1', 'SUCCESS',
 '订单：EC-DEMO-E1-002；异常：E1\n最终动作：TRANSFER_STOCK\n参数：{"orderNo":"EC-DEMO-E1-002","skuId":1142,"qty":2}\n理由：库存不足时优先调拨补入\n仲裁依据：库存准确优先：调拨优先于退款\n冲突检测：STOCK_VS_REFUND（库存准确优先：调拨优先于退款）\n审批：需要人工审批（库存/物流/资金写操作）',
 '2026-12-14 09:15:00'),
(3, 'EC-DEMO-E2-001', 'E2', 'PENDING_MANUAL',
 '订单：EC-DEMO-E2-001；异常：E2\n仲裁结果：PENDING_MANUAL\n原因：代码规则无法唯一确定最终方案，需人工介入\n各 Agent 建议：\n- RESEND（物流停滞，建议补发）\n- REFUND_MONEY（超时较久，建议退款）',
 '2026-12-14 09:20:00'),
(4, 'EC-DEMO-E2-002', 'E2', 'FAILED',
 '任务执行失败：Planner 执行失败（演示数据）',
 '2026-12-14 09:25:00');

-- ---------------------------------------------------------------------
-- Agent 执行步骤
-- ---------------------------------------------------------------------
INSERT INTO agent_step (id, task_id, agent_name, status, input_context, output_result, cost_ms, created_at) VALUES
-- Task 1：E1 协同，最终 REFUND_MONEY
(1, 1, 'Planner', 'SUCCESS', '{"orderNo":"EC-DEMO-E1-001","anomalyType":"E1"}',
 '匹配模板 E1，调用 Agent: OrderAgent, InventoryAgent, RiskAgent, ServiceAgent', 35, '2026-12-14 09:10:00'),
(2, 1, 'OrderAgent', 'SUCCESS', '{"orderNo":"EC-DEMO-E1-001"}',
 '建议动作 CANCEL_ORDER：订单已支付待发货，但库存扣减失败，建议取消订单', 620, '2026-12-14 09:10:01'),
(3, 1, 'InventoryAgent', 'SUCCESS', '{"orderNo":"EC-DEMO-E1-001"}',
 '建议动作 TRANSFER_STOCK：SKU 1141 可用库存 49，建议调拨补入 1 件', 710, '2026-12-14 09:10:01'),
(4, 1, 'RiskAgent', 'SUCCESS', '{"orderNo":"EC-DEMO-E1-001"}',
 '建议动作 REFUND_MONEY：支付状态 SUCCESS，建议原路退款 99.00', 560, '2026-12-14 09:10:01'),
(5, 1, 'ServiceAgent', 'SUCCESS', '{"orderNo":"EC-DEMO-E1-001"}',
 '建议动作 ISSUE_COUPON：向用户发放 10 元补偿券', 480, '2026-12-14 09:10:01'),
(6, 1, 'Reviewer', 'SUCCESS', '{"taskId":1}',
 '仲裁结果：REFUND_MONEY（资金安全优先，补偿券不得覆盖退款）', 22, '2026-12-14 09:10:01'),
-- Task 2：E1 调拨与退款冲突，最终 TRANSFER_STOCK
(7, 2, 'Planner', 'SUCCESS', '{"orderNo":"EC-DEMO-E1-002","anomalyType":"E1"}',
 '匹配模板 E1，调用 Agent: OrderAgent, InventoryAgent, RiskAgent, ServiceAgent', 31, '2026-12-14 09:15:00'),
(8, 2, 'OrderAgent', 'SUCCESS', '{"orderNo":"EC-DEMO-E1-002"}',
 '建议动作 CANCEL_ORDER：建议取消订单', 590, '2026-12-14 09:15:01'),
(9, 2, 'InventoryAgent', 'SUCCESS', '{"orderNo":"EC-DEMO-E1-002"}',
 '建议动作 TRANSFER_STOCK：SKU 1142 库存不足，建议调拨补入 2 件', 680, '2026-12-14 09:15:01'),
(10, 2, 'RiskAgent', 'SUCCESS', '{"orderNo":"EC-DEMO-E1-002"}',
 '建议动作 REFUND_MONEY：建议退款 198.00', 610, '2026-12-14 09:15:01'),
(11, 2, 'ServiceAgent', 'SUCCESS', '{"orderNo":"EC-DEMO-E1-002"}',
 '建议动作 ISSUE_COUPON：发放 10 元补偿券', 450, '2026-12-14 09:15:01'),
(12, 2, 'Reviewer', 'SUCCESS', '{"taskId":2}',
 '仲裁结果：TRANSFER_STOCK（STOCK_VS_REFUND：调拨优先于退款）', 20, '2026-12-14 09:15:01'),
-- Task 3：E2 待人工介入
(13, 3, 'Planner', 'SUCCESS', '{"orderNo":"EC-DEMO-E2-001","anomalyType":"E2"}',
 '匹配模板 E2，调用 Agent: OrderAgent, InventoryAgent, LogisticsAgent, ServiceAgent', 33, '2026-12-14 09:20:00'),
(14, 3, 'OrderAgent', 'SUCCESS', '{"orderNo":"EC-DEMO-E2-001"}',
 '建议动作 CANCEL_ORDER：订单支付已超过 48 小时未发货', 600, '2026-12-14 09:20:01'),
(15, 3, 'InventoryAgent', 'SUCCESS', '{"orderNo":"EC-DEMO-E2-001"}',
 '无库存类异常，建议维持当前库存', 520, '2026-12-14 09:20:01'),
(16, 3, 'LogisticsAgent', 'SUCCESS', '{"orderNo":"EC-DEMO-E2-001"}',
 '建议动作 RESEND：发货超时，建议补发', 640, '2026-12-14 09:20:01'),
(17, 3, 'ServiceAgent', 'SUCCESS', '{"orderNo":"EC-DEMO-E2-001"}',
 '建议动作 REPLY_USER：安抚用户并告知处理进度', 410, '2026-12-14 09:20:01'),
(18, 3, 'Reviewer', 'SUCCESS', '{"taskId":3}',
 '仲裁结果：PENDING_MANUAL（规则无法唯一确定方案，需人工介入）', 18, '2026-12-14 09:20:01'),
-- Task 4：失败任务
(19, 4, 'Planner', 'FAILED', '{"orderNo":"EC-DEMO-E2-002","anomalyType":"E2"}',
 'Planner 执行失败：演示数据（模拟上游解析异常）', 15, '2026-12-14 09:25:00');

-- ---------------------------------------------------------------------
-- 审批记录 3 条（任务 1、2 已成功执行；任务 3 待审批）
-- ---------------------------------------------------------------------
INSERT INTO agent_approval (id, action_id, task_id, action_type, status, created_at, updated_at) VALUES
(1, 'AP-DEMO-0001', 1, 'REFUND_MONEY', 'SUCCESS', '2026-12-14 09:11:00', '2026-12-14 09:12:00'),
(2, 'AP-DEMO-0002', 2, 'TRANSFER_STOCK', 'SUCCESS', '2026-12-14 09:16:00', '2026-12-14 09:17:00'),
(3, 'AP-DEMO-0003', 3, 'RESEND', 'PENDING', '2026-12-14 09:21:00', '2026-12-14 09:21:00');

-- ---------------------------------------------------------------------
-- 回放快照 4 条
-- ---------------------------------------------------------------------
INSERT INTO run_snapshot (id, task_id, created_at) VALUES
(1, 1, '2026-12-14 09:10:00'),
(2, 2, '2026-12-14 09:15:00'),
(3, 3, '2026-12-14 09:20:00'),
(4, 4, '2026-12-14 09:25:00');

-- ---------------------------------------------------------------------
-- 回放事件（按 id 升序即回放顺序）
-- ---------------------------------------------------------------------
INSERT INTO run_snapshot_event (id, snapshot_id, task_id, event_type, payload, created_at) VALUES
(1, 1, 1, 'APPROVAL_PENDING',
 '{"taskId":1,"orderNo":"EC-DEMO-E1-001","actionId":"AP-DEMO-0001","actionType":"REFUND_MONEY","status":"PENDING","timestamp":"2026-12-14T09:11:00"}',
 '2026-12-14 09:11:00'),
(2, 1, 1, 'APPROVAL_APPROVED',
 '{"taskId":1,"actionId":"AP-DEMO-0001","actionType":"REFUND_MONEY","status":"APPROVED","message":"审批已通过","timestamp":"2026-12-14T09:12:00"}',
 '2026-12-14 09:12:00'),
(3, 1, 1, 'APPROVAL_EXECUTING',
 '{"taskId":1,"actionId":"AP-DEMO-0001","actionType":"REFUND_MONEY","status":"EXECUTING","message":"开始执行审批动作","timestamp":"2026-12-14T09:12:01"}',
 '2026-12-14 09:12:01'),
(4, 1, 1, 'APPROVAL_SUCCESS',
 '{"taskId":1,"actionId":"AP-DEMO-0001","actionType":"REFUND_MONEY","status":"SUCCESS","message":"审批动作执行成功","timestamp":"2026-12-14T09:12:02"}',
 '2026-12-14 09:12:02'),
(5, 2, 2, 'APPROVAL_PENDING',
 '{"taskId":2,"orderNo":"EC-DEMO-E1-002","actionId":"AP-DEMO-0002","actionType":"TRANSFER_STOCK","status":"PENDING","conflictType":"STOCK_VS_REFUND","conflictReason":"库存准确优先：调拨优先于退款","timestamp":"2026-12-14T09:16:00"}',
 '2026-12-14 09:16:00'),
(6, 2, 2, 'APPROVAL_APPROVED',
 '{"taskId":2,"actionId":"AP-DEMO-0002","actionType":"TRANSFER_STOCK","status":"APPROVED","message":"审批已通过","timestamp":"2026-12-14T09:17:00"}',
 '2026-12-14 09:17:00'),
(7, 2, 2, 'APPROVAL_EXECUTING',
 '{"taskId":2,"actionId":"AP-DEMO-0002","actionType":"TRANSFER_STOCK","status":"EXECUTING","message":"开始执行审批动作","timestamp":"2026-12-14T09:17:01"}',
 '2026-12-14 09:17:01'),
(8, 2, 2, 'APPROVAL_SUCCESS',
 '{"taskId":2,"actionId":"AP-DEMO-0002","actionType":"TRANSFER_STOCK","status":"SUCCESS","message":"审批动作执行成功","timestamp":"2026-12-14T09:17:02"}',
 '2026-12-14 09:17:02'),
(9, 3, 3, 'APPROVAL_PENDING',
 '{"taskId":3,"orderNo":"EC-DEMO-E2-001","actionId":"AP-DEMO-0003","actionType":"RESEND","status":"PENDING","timestamp":"2026-12-14T09:21:00"}',
 '2026-12-14 09:21:00'),
(10, 4, 4, 'ERROR',
 '{"taskId":4,"status":"FAILED","message":"Planner 执行失败：演示数据","timestamp":"2026-12-14T09:25:00"}',
 '2026-12-14 09:25:00');
