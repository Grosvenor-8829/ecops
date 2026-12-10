-- =====================================================================
-- ECops 切片2：测试种子数据
-- V3__seed_test_data.sql
--
-- 说明：
--   1. V2 已在环境中执行过，直接修改 V2 会触发 Flyway 校验和（Checksum）冲突，
--      因此种子数据单独放入本 V3 脚本，V2 保持不变。
--   2. 使用 ON DUPLICATE KEY UPDATE：仓库中可能存在手工插入的同 ID 数据，
--      重复执行时按本脚本值重置，保证任意环境执行结果一致。
--   3. 注意：本脚本会把 sku 1001 的库存重置为 available_qty=100 / locked_qty=0，
--      已存在的测试订单（如 order 9/10/11）的预占数不会保留。
-- =====================================================================

-- SKU：id=1001，演示商品，单价 99.00
INSERT INTO sku (id, sku_name, price)
VALUES (1001, '演示商品', 99.00)
ON DUPLICATE KEY UPDATE sku_name = VALUES(sku_name),
                        price    = VALUES(price);

-- 库存：sku 1001 可用 100，预占 0
INSERT INTO stock (sku_id, available_qty, locked_qty, version)
VALUES (1001, 100, 0, 0)
ON DUPLICATE KEY UPDATE available_qty = VALUES(available_qty),
                        locked_qty    = VALUES(locked_qty),
                        version       = VALUES(version);
