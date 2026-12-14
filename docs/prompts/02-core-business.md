# 模块 02：切片2 - 电商核心与异常发现

## 🎯 本切片 Task List（按顺序逐项执行）

- [ ] Task 1: [后端] 编写 Flyway V2 迁移脚本，建立分类、SPU、SKU、订单、库存、异常、物流、支付、退款、优惠券等基础表。
- [ ] Task 2: [后端] 在 `OrderService` 中实现库存“预占-扣减-释放”三段式逻辑，同步写 `stock_flow`。
- [ ] Task 3: [后端] 编写纯 Java 类 `AnomalyDetector`，实现 E1~E5 判定，并落库 `order_anomaly`。
- [ ] Task 4: [后端] 暴露前台下单、后台异常列表 API。
- [ ] Task 5: [前端] 开发 `src/views/portal/OrderConfirm.vue` 前台下单页，适配移动端。
- [ ] Task 6: [前端] 开发 `src/views/admin/AnomalyList.vue` 后台异常列表页。

## ⚠️ 执行与交互规则

1. 每次只推进一个 Task；完成后停下等待确认。
2. 先 Part A 后端，再 Part B 前端。
3. 每个 Task 开始前输出“未引入硬禁止项，未越界”。
4. 表名、字段名、类型、索引严格按下方数据字典生成，不得自行扩展枚举值。

---

## 🛠️ Part A：后端任务

### 1. 数据库设计 (Flyway V2)

每张表统一包含审计字段：`created_at` datetime 非空、`updated_at` datetime 非空、`created_by` bigint 可空、`updated_by` bigint 可空、`is_deleted` tinyint 默认0。

#### 商品域

- **`category`**：`id`, `parent_id`(bigint 默认0), `name`, `sort`(int), `status`(tinyint: 1启用,0禁用)。索引 `idx_category_parent_id`。
- **`spu`**：`id`, `category_id`, `spu_name`, `subtitle`, `description`(text), `status`(tinyint: 0下架,1上架), `cover_placeholder`(varchar，静态占位标识，不做文件上传)。索引 `idx_spu_category_id`, `idx_spu_status`。
- **`sku`**：`id`, `spu_id`, `sku_code`, `sku_name`, `spec_name`, `price`(decimal(12,2)), `status`(tinyint: 0下架,1上架)。约束 `uk_sku_code`；索引 `idx_sku_spu_id`。

#### 订单与库存域

- **`order`**：`id`, `order_no`(唯一), `user_id`, `total_amount`(decimal(12,2)), `status`(tinyint: 10待支付,20已支付待发货,30已发货,40已完成,50已取消,60异常), `paid_at`, `receiver_name`, `receiver_phone`, `receiver_address`。索引 `idx_order_no`, `idx_order_user_id`, `idx_order_status`。
- **`order_item`**：`id`, `order_id`, `sku_id`, `quantity`, `price`, `total_price`。
- **`stock`**：`id`, `sku_id`(唯一), `available_qty`, `locked_qty`, `version`(乐观锁)。约束 `uk_stock_sku_id`。
- **`stock_flow`**：`id`, `sku_id`, `order_no`, `biz_type`(varchar: LOCK/DEDUCT/RELEASE/ADJUST/TRANSFER_ADJUST), `change_qty`, `before_qty`, `after_qty`。

#### 异常与外部记录

- **`order_anomaly`**：`id`, `order_no`, `anomaly_type`(varchar(8): E1/E2/E3/E4/E5), `status`(tinyint: 0未处理,1处理中,2已解决), `detect_time`。
- **`logistics_track`**：`id`, `order_no`(唯一), `status`(varchar), `last_track_at`(datetime)。索引 `idx_logistics_order_no`。
- **`payment_record`**：`id`, `order_no`, `pay_no`, `status`(varchar: SUCCESS/FAIL), `amount`(decimal(12,2)), `created_at`。
- **`refund_record`**：`id`, `order_no`, `refund_no`, `status`(varchar: SUCCESS/FAIL), `amount`(decimal(12,2)), `created_at`。

#### 优惠券最小表（并入 V2）

- **`coupon_template`**：`id`, `name`, `amount`, `threshold`, `total_qty`, `issued_qty`, `status`。
- **`user_coupon`**：`id`, `user_id`, `coupon_template_id`, `status`(UNUSED/USED/EXPIRED), `source`(AGENT_COMPENSATION/MANUAL), `received_at`, `used_at`。

### 2. 核心业务逻辑

- **`OrderService`（库存三段式）**：
  - 下单：扣 `available_qty`，增 `locked_qty`，写 LOCK 流水。
  - 支付成功：扣 `locked_qty`，写 DEDUCT 流水；扣减失败则触发 E1，订单置 60 异常。
  - 支付失败/超时：扣 `locked_qty`，增 `available_qty`，写 RELEASE 流水。
  - 三段使用 `stock.version` 乐观锁，流水记录 `before_qty/after_qty`。
- **`AnomalyDetector`（纯 Java）**：
  - E1：支付成功且库存扣减失败且订单状态待发货。
  - E2：待发货且 `now - paid_at > 48h`。
  - E3：物流运输中且 `now - last_track_at > 72h`。
  - E4：地址为空或手机号不合法。
  - E5：退款成功且无回滚流水且超过 10 分钟。
  - 写入 `order_anomaly`，不调用 LLM，不抛出未捕获异常。

### 3. API 接口契约

- `POST /api/portal/orders`
  - 请求体：`{ "skuId": 1001, "quantity": 1, "receiverName": "张三", "receiverPhone": "13800138000", "receiverAddress": "xxx" }`
  - 响应：`Result<Long>`。
  - 用户 ID 从 Sa-Token 获取，开发阶段无登录态可 mock 为 1L。
- `GET /api/admin/anomalies`
  - 参数：`pageNum`, `pageSize`, `status`。
  - 响应：`Result<PageResult<AnomalyVO>>`，`AnomalyVO` 包含 `anomalyId, orderNo, anomalyType, detectTime, status`。

### 4. 验收命令

- `cd backend && mvn test -Dtest=AnomalyDetectorTest`：覆盖 E1，预期通过。
- `curl -X POST http://localhost:8080/api/portal/orders -H "Content-Type: application/json" -d '{"skuId":1001,"quantity":1,"receiverName":"张三","receiverPhone":"13800138000","receiverAddress":"测试地址"}'`：预期 `code=0`，`stock_flow` 出现 LOCK。

---

## 🎨 Part B：前端任务

### 1. 接口契约交接

在 `src/api/order.ts`、`src/api/anomaly.ts` 中按上述契约定义 TypeScript 接口和 Axios 方法。

### 2. 页面开发

- `src/views/portal/OrderConfirm.vue`：展示商品信息、数量、收货人/手机号/地址；`<768px` 商品卡片垂直排列，底部结算栏 fixed；调用下单 API。
- `src/views/admin/AnomalyList.vue`：`el-table` 展示异常列表，`el-select` 状态筛选，`el-pagination` 分页；筛选/翻页传 `pageNum/pageSize/status`。

### 3. 验收命令

- `cd frontend && npm run build` 成功。
- 手机视口 `<768px` 检查下单页；后台异常列表可筛选、翻页。

---

## 📌 种子数据脚本说明

结构与数据分离：

- `V2.1__seed_base_data.sql`：分类 10、SPU 70~80、SKU 100~160、演示 SKU 1001 对应 SPU、stock 初始库存、优惠券模板 3~5、agent_def（含 ProductOpsAgent）。
- `V2.2__seed_anomaly_data.sql`：E1~E5 强异常各 1~2 笔，保留 5~8 笔现场演示异常。
- `V2.3__seed_orders.sql` 或用生成器导出 SQL：订单 200~250 笔，近 6 个月，状态分布合理。
- 不在运行时随机生成。
