# 模块 02：切片2 - 电商核心与异常发现

## 🎯 本切片 Task List（按顺序逐项执行）

- [ ] Task 1: [后端] 编写 Flyway V2 迁移脚本，建立分类、SPU、SKU、订单、库存、异常、物流、支付、退款、优惠券、操作日志、地址簿、购物车、消息等基础表。
- [ ] Task 2: [后端] 在 `OrderService` 中实现库存“预占-扣减-释放”三段式逻辑，同步写 `stock_flow`；支持单商品与多商品合并下单。
- [ ] Task 3: [后端] 编写纯 Java 类 `AnomalyDetector`，实现 E1~E5 判定，并落库 `order_anomaly`。
- [ ] Task 4: [后端] 暴露前台下单、后台异常列表 API。
- [ ] Task 5: [前端] 开发 `src/views/portal/OrderConfirm.vue` 前台下单/确认订单页，适配移动端与多商品模式。
- [ ] Task 6: [前端] 开发 `src/views/admin/AnomalyList.vue` 后台异常列表页。

## ⚠️ 执行与交互规则

1. 每次只推进一个 Task；完成后停下等待确认。
2. 先 Part A 后端，再 Part B 前端。
3. 每个 Task 开始前输出“未引入硬禁止项，未越界”。
4. 表名、字段名、类型、索引严格按下方数据字典生成，不得自行扩展枚举值。
5. 本地单人开发库允许原地修改 V2/V2.1 并清库重建；修改后必须执行 `DROP DATABASE ecops_dev` 重建并由 Flyway 全量重跑。

---

## 🛠️ Part A：后端任务

### 1. 数据库设计 (Flyway V2，最终整合版)

每张表统一包含审计字段：`created_at` datetime 非空、`updated_at` datetime 非空、`created_by` bigint 可空、`updated_by` bigint 可空、`is_deleted` tinyint 默认0。

#### 商品域

- **`category`**：`id`, `parent_id`(bigint 默认0), `name`, `sort`(int), `status`(tinyint: 1启用,0禁用)。索引 `idx_category_parent_id`。
- **`spu`**：`id`, `category_id`, `spu_name`, `subtitle`, `description`(text), `status`(tinyint: 0下架,1上架), `cover_placeholder`(varchar，静态占位标识，不做文件上传)。索引 `idx_spu_category_id`, `idx_spu_status`。
- **`sku`**：`id`, `spu_id`, `sku_code`, `sku_name`, `spec_name`, `price`(decimal(12,2)), `status`(tinyint: 0下架,1上架), `spec_attrs`(TEXT，规格属性 JSON 数组，种子每 SKU 5 项，最多 10 项)。约束 `uk_sku_code`；索引 `idx_sku_spu_id`。

#### 订单与库存域

- **`order`**：`id`, `order_no`(唯一), `user_id`, `total_amount`(decimal(12,2)), `status`(tinyint: 10待支付,20已支付待发货,30已发货,40已完成,50已取消,60异常), `paid_at`, `receiver_name`, `receiver_phone`, `receiver_address`。唯一约束 `uk_order_no`；索引 `idx_order_user_id`, `idx_order_status`。
- **`order_item`**：`id`, `order_id`, `sku_id`, `quantity`, `price`, `total_price`。
- **`stock`**：`id`, `sku_id`(唯一), `available_qty`, `locked_qty`, `version`(乐观锁)。约束 `uk_stock_sku_id`。
- **`stock_flow`**：`id`, `sku_id`, `order_no`, `biz_type`(varchar: LOCK/DEDUCT/RELEASE/ADJUST/TRANSFER_ADJUST), `change_qty`, `before_qty`, `after_qty`。

#### 异常与外部记录

- **`order_anomaly`**：`id`, `order_no`, `anomaly_type`(varchar(8): E1/E2/E3/E4/E5), `status`(tinyint: 0未处理,1处理中,2已解决), `detect_time`。
- **`logistics_track`**：`id`, `order_no`(唯一), `status`(varchar), `last_track_at`(datetime)。唯一约束 `uk_logistics_order_no`。
- **`payment_record`**：`id`, `order_no`, `pay_no`, `status`(varchar: SUCCESS/FAIL), `amount`(decimal(12,2)), `created_at` + 审计字段。
- **`refund_record`**：`id`, `order_no`, `refund_no`, `status`(varchar: SUCCESS/FAIL), `amount`(decimal(12,2)), `created_at` + 审计字段。

#### 优惠券最小表

- **`coupon_template`**：`id`, `name`, `amount`, `threshold`, `total_qty`, `issued_qty`, `status`。
- **`user_coupon`**：`id`, `user_id`, `coupon_template_id`, `status`(UNUSED/USED/EXPIRED), `source`(AGENT_COMPENSATION/MANUAL), `received_at`, `used_at`。

#### 操作日志

- **`operation_log`**（最小字段集例外：仅 `created_at`，不要求完整审计字段 `updated_at/created_by/updated_by/is_deleted`）：`id`, `user_id`(bigint 可空), `username`(varchar), `module`(varchar), `action`(varchar), `biz_id`(varchar), `detail`(text), `ip`(varchar), `created_at`(datetime 非空默认 CURRENT_TIMESTAMP)。索引 `idx_operation_log_created_at`。

#### 地址簿

- **`user_address`**：`id`, `user_id`, `receiver_name`, `receiver_phone`, `receiver_address`, `is_default`(tinyint(1) 默认0) + 审计字段。索引 `idx_user_address_user_id`。
- 地址簿只用于个人中心维护与下单预填；订单仍保存 `receiver_*` 快照，历史订单不受地址簿修改影响。

#### 购物车

- **`cart_item`**：`id`, `user_id`, `sku_id`, `quantity`(int) + 审计字段、`is_deleted`。索引 `idx_cart_item_user_id`、`idx_cart_item_sku_id`。
- 同用户同 SKU 有效记录合并累加数量，单条上限 99；不加物理外键。

#### 消息中心

- **`user_message`**：`id`, `user_id`, `title`, `content`, `message_type`(ORDER/COUPON/SYSTEM), `biz_type`(ORDER/COUPON/SYSTEM/MANUAL 等), `biz_id`, `target_path`, `is_read`(tinyint(1) 默认0), `read_at`(datetime 可空) + 审计字段、`is_deleted`。索引 `idx_user_message_user_id`、`idx_user_message_type`、`idx_user_message_is_read`。

### 2. 核心业务逻辑

- **`OrderService`（库存三段式）**：
  - 单商品下单：扣 `available_qty`，增 `locked_qty`，写 LOCK 流水。
  - 多商品下单：重复 `skuId` 的 `items` 先合并数量，再按 `skuId` 升序排序后校验上架并按序逐项预占库存，避免并发死锁；任一失败事务整体回滚（自动撤销已写入的 LOCK 流水与库存变更，不额外写 RELEASE 流水）。
  - 支付成功：扣 `locked_qty`，写 DEDUCT 流水；多商品逐项扣减，任一失败整个支付事务回滚（不置 60、不自动落 E1）；E1 由模拟扣减失败演示开关或 `AnomalyDetector` 产生（仍按 `order_no` 粒度）。
  - 支付失败/超时：扣 `locked_qty`，增 `available_qty`，写 RELEASE 流水。
  - 三段使用 `stock.version` 乐观锁，流水记录 `before_qty/after_qty`。
- **`AnomalyDetector`（纯 Java）**：
  - E1：支付成功且库存扣减失败且订单状态待发货。
  - E2：待发货且 `now - paid_at > 48h`。
  - E3：物流运输中且 `now - last_track_at > 72h`。
  - E4：地址为空或手机号不合法。
  - E5：退款成功且无回滚流水且超过 10 分钟。
  - 写入 `order_anomaly`，不调用 LLM，不抛出未捕获异常；同一 `order_no + anomaly_type` 未解决状态只允许一条。

### 3. API 接口契约

- **`POST /api/portal/orders`**
  - 兼容立即购买单商品：`{ "skuId": 1001, "quantity": 1, "receiverName": "张三", "receiverPhone": "13800138000", "receiverAddress": "xxx" }`
  - 支持购物车多商品：`{ "items": [{"skuId": 1001, "quantity": 2}, {"skuId": 1002, "quantity": 1}], "cartItemIds": [11, 12], "receiverName": "张三", "receiverPhone": "13800138000", "receiverAddress": "xxx" }`
  - 响应：`Result<Long>`（返回 orderId）。
  - 用户 ID 从 Sa-Token 获取；未登录返回 401。
  - 后端按 SKU 价格计算金额，禁止信任前端价格。
  - `items` 中重复 `skuId` 合并数量后再校验上架与库存。
  - 传 `cartItemIds` 时，必须全部属于当前用户且未删除，否则整单失败；校验通过后同一事务内软删除已结算购物车条目。
- **`GET /api/admin/anomalies`**
  - 参数：`pageNum`, `pageSize`, `status`。
  - 响应：`Result<PageResult<AnomalyVO>>`，`AnomalyVO` 包含 `anomalyId, orderNo, anomalyType, detectTime, status`。

### 4. 验收命令

- `cd backend && mvn test -Dtest=AnomalyDetectorTest`：覆盖 E1，预期通过。
- 单商品下单 curl 预期 `code=0`，`stock_flow` 出现 LOCK。
- 多商品下单 curl 预期生成一笔订单 + 多条 `order_item`；库存不足时整体回滚，无半成品订单/流水。

---

## 🎨 Part B：前端任务

### 1. 接口契约交接

在 `src/api/order.ts`、`src/api/anomaly.ts` 等中按上述契约定义 TypeScript 接口和 Axios 方法。

### 2. 页面开发

- `src/views/portal/OrderConfirm.vue`：
  - 立即购买模式：展示单个商品、数量、收货人/手机号/地址。
  - 购物车结算模式（`from=cart&cartItemIds=...`）：展示多商品明细与合计，支持地址簿选择预填，提交 `items + cartItemIds`。
  - `<768px` 商品卡片垂直排列，底部结算栏 fixed。
- `src/views/admin/AnomalyList.vue`：`el-table` 展示异常列表，`el-select` 状态筛选，`el-pagination` 分页；筛选/翻页传 `pageNum/pageSize/status`。

### 3. 验收命令

- `cd frontend && npm run build` 成功。
- 手机视口 `<768px` 检查下单页与多商品确认订单；后台异常列表可筛选、翻页。

---

## 📌 种子数据脚本说明（最终）

结构与数据分离；本地允许原地修改并清库重建：

- `V2.1__seed_base_data.sql` + `scripts/generate-seed.js`：分类 10、SPU 70~80、SKU 100~160（150 条 `spec_attrs` 非空，种子每 SKU 5 项）、演示 SKU 1001、stock 初始库存（含低库存预警数据）、优惠券模板 3~5、`agent_def`（含 6 执行 + 2 编排）、固定演示订单 8 笔及配套明细/支付/流水/物流/退款、4 条演示地址、2 条购物车（user id=1，不同 SKU/数量）、演示消息若干（ORDER/COUPON/SYSTEM，含未读/已读）。
- `V2.2__seed_anomaly_data.sql`：E1~E5 强异常共 5~8 笔，引用固定演示订单。
- `V2.3__seed_orders.sql` 或生成器：批量订单 200~250 笔，近 6 个月，状态分布合理，不制造 E1~E5 误报。
- 不在运行时随机生成。
