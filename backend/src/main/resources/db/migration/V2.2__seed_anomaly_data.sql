-- =====================================================================
-- ECops 切片6/2：演示异常种子数据
-- V2.2__seed_anomaly_data.sql
--
-- 说明：
--   1. 全部引用 V2.1__seed_base_data.sql 中的固定演示订单号，共 8 条；
--      覆盖 E1~E5（E1/E2/E5 各 2 条，E3/E4 各 1 条），状态均为 0 未处理。
--   2. 与 AnomalyDetector 判定条件自洽，不引用 V2.3 批量订单。
--   3. 由 scripts/generate-seed.js 确定性生成后静态提交。
-- =====================================================================

INSERT INTO order_anomaly (order_no, anomaly_type, status, detect_time) VALUES
('EC-DEMO-E1-001', 'E1', 0, NOW()),
('EC-DEMO-E1-002', 'E1', 0, NOW()),
('EC-DEMO-E2-001', 'E2', 0, NOW()),
('EC-DEMO-E2-002', 'E2', 0, NOW()),
('EC-DEMO-E3-001', 'E3', 0, NOW()),
('EC-DEMO-E4-001', 'E4', 0, NOW()),
('EC-DEMO-E5-001', 'E5', 0, NOW()),
('EC-DEMO-E5-002', 'E5', 0, NOW());
