-- =====================================================================
-- ECops 切片5：实验导出演示数据
-- V5.1__seed_experiment_data.sql
--
-- 说明：沿用 V2.1 / V2.2 的“结构数据分离”约定；
--       为 CSV 导出硬断言提供可直接访问的 demo-2026 批次。
--       其中一行故意留空 task_name/duration_ms/token_cost，
--       用于验证导出时字段缺失以空字符串占位。
-- =====================================================================

INSERT INTO experiment_run (batch, task_id, task_name, duration_ms, token_cost, status, created_at)
VALUES ('demo-2026', 1, 'E1 库存扣减失败协同', 1280, 3560, 'SUCCESS', '2026-12-13 10:00:00'),
       ('demo-2026', 2, 'E1 调拨与退款冲突仲裁', 1540, 4120, 'SUCCESS', '2026-12-13 10:05:00'),
       ('demo-2026', 3, 'E2 发货超时补发', 980, 2870, 'PENDING_MANUAL', '2026-12-13 10:10:00'),
       ('demo-2026', 4, NULL, NULL, NULL, 'FAILED', '2026-12-13 10:15:00');
