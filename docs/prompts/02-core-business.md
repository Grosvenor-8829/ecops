# 模块 02：切片2 - 电商核心与异常发现

## 🎯 本切片 Task List（按顺序逐项执行）

- [ ] Task 1: [后端] 编写 Flyway V2 迁移脚本，建立 `order`、`order_item`、`stock`、`stock_flow`、`order_anomaly` 五张表，字段、类型、索引、约束严格按下方“数据字典”生成。
- [ ] Task 2: [后端] 在 `OrderService` 中实现库存“预占-扣减-释放”三段式逻辑，每段必须同步写入 `stock_flow` 流水记录（biz_type 分别为 LOCK/DEDUCT/RELEASE）。
- [ ] Task 3: [后端] 编写纯 Java 类 `AnomalyDetector`，实现 E1~E5 五项判定规则，每项判定结果必须持久化到 `order_anomaly` 表，不得调用 LLM，不得抛出未捕获异常。
- [ ] Task 4: [后端] 按下方“API 接口契约”暴露 `POST /api/portal/orders` 与 `GET /api/admin/anomalies` 两个接口并完成实现。
- [ ] Task 5: [前端] 开发 `src/views/portal/OrderConfirm.vue` 前台下单页，适配移动端（`<768px` 商品卡片垂直排列，底部结算栏 fixed 定位）。
- [ ] Task 6: [前端] 开发 `src/views/admin/AnomalyList.vue` 后台异常列表页，使用 `el-table` 展示、`el-select` 状态筛选、`el-pagination` 分页。

## ⚠️ 执行与交互规则（必须遵守）

1. **单步推进**：每次回答只推进**一个 Task**。完成当前 Task 后，输出“✅ 已完成 Task X”，并**停下等待人类确认**后方可继续下一个 Task。**若当前 Task 涉及未在本提示词中定义的文件或数据表（如 `logistics_track` 表），必须先向人类确认，不得自行创建。**
2. **先后端，后前端**：先完成 Part A（后端，Task 1~4），再完成 Part B（前端，Task 5~6）。不得跨 Part 交错推进。
3. **越界自检**：在开始每个 Task 的代码编写前，先输出固定语句“未引入硬禁止项，未越界”，再进入编码。
4. **范围锁定**：只修改/创建本提示词列出的文件；表名、字段名、字段类型、索引名、约束名必须严格按下方“数据字典”生成，不得增删核心字段，不得自行扩展枚举值。

---

## 🛠️ Part A：后端任务（对应 Task 1~4）

### 1. 数据库设计 (Flyway V2)

建表需严格包含以下核心字段，且每张表统一包含审计字段：`created_at`(datetime, 非空), `updated_at`(datetime, 非空), `created_by`(bigint, 可空), `updated_by`(bigint, 可空), `is_deleted`(tinyint, 默认0)。

- **`order` (订单)**：
  - 字段：`id`, `order_no`(唯一), `user_id`, `total_amount`(decimal 12,2), `status`(tinyint 枚举: 10待支付, 20已支付待发货, 30已发货, 40已完成, 50已取消, 60异常), `paid_at`。
  - 索引：`idx_order_no`, `idx_user_id`, `idx_status`。
- **`order_item` (明细)**：
  - 字段：`id`, `order_id`, `sku_id`, `quantity`, `price`(下单时价格), `total_price`。
- **`stock` (库存)**：
  - 字段：`id`, `sku_id`(唯一), `available_qty`(可用), `locked_qty`(预占), `version`(乐观锁)。
  - 约束：`uk_sku_id`。
- **`stock_flow` (流水)**：
  - 字段：`id`, `sku_id`, `order_no`, `biz_type`(枚举: LOCK-预占, DEDUCT-扣减, RELEASE-释放), `change_qty`, `before_qty`, `after_qty`。
- **`order_anomaly` (异常记录)**：
  - 字段：`id`, `order_no`, `anomaly_type`(varchar(8): 枚举值 E1=扣减失败, E2=发货超时, E3=物流停滞, E4=地址异常, E5=退款未回滚), `status`(tinyint: 0未处理, 1处理中, 2已解决), `detect_time`。
- **`logistics_track` (物流轨迹)**：
  - 字段：`id`, `order_no`(唯一), `status`(varchar), `last_track_at`(datetime)。
  - 索引：`idx_order_no`。

### 2. 核心业务逻辑

- **`OrderService`（库存三段式）**：
  - 下单：扣减 `available_qty`，增加 `locked_qty`（记录 LOCK 流水）。
  - 支付回调：扣减 `locked_qty`（记录 DEDUCT 流水）。
  - 超时释放：扣减 `locked_qty`，增加 `available_qty`（记录 RELEASE 流水）。
  - 三段操作均需使用 `stock.version` 乐观锁保证并发安全，且流水 `before_qty`/`after_qty` 必须记录变更前后可用库存值。
- **`AnomalyDetector`（纯 Java 规则）**：
  - `E1 (扣减失败)`：`payment.status = SUCCESS` 且 `stock 扣减时异常/库存不足` 且 `order.status IN (20)`。
  - `E2 (发货超时)`：`order.status IN (20)` 且 `now - order.paid_at > 48h`。
  - `E3 (物流停滞)`：物流状态为运输中，且 `now - last_track_at > 72h`。所需物流轨迹数据来源：`logistics_track` 表（字段：`id`, `order_no`, `status`, `last_track_at`），若该表未在本提示词中定义，必须先向人类确认后方可创建。
  - `E4 (地址异常)`：地址为空，或手机号不合法。
  - `E5 (退款未回滚)`：`refund.status = SUCCESS` 且 `stock_flow` 无对应回滚流水，且已过 10 分钟。
  - **要求**：每项判定必须写入 `order_anomaly` 表，不得抛出未捕获异常，不得调 LLM。

### 3. API 接口契约

- **`POST /api/portal/orders`**
  - 请求体：`{ "skuId": 1001(Long,必填), "quantity": 1(Integer,必填), "addressId": 1(Long,必填) }`
  - **实现要求**：Controller 层需通过 Sa-Token (`StpUtil.getLoginIdAsLong()`) 获取当前登录用户 ID，并存入 `order.user_id`。若测试阶段无登录态，允许缺省 mock 为 `1L`。
- **`GET /api/admin/anomalies`**
  - 请求参数：`pageNum` (默认1), `pageSize` (默认10), `status` (可选)。
  - 响应：`Result<PageResult<AnomalyVO>>`，`AnomalyVO` 包含 `anomalyId, orderNo, anomalyType, detectTime, status`。

### 4. 验收命令

- `cd backend && mvn test -Dtest=AnomalyDetectorTest`：需包含单测，覆盖 E1 场景，预期编译并测试通过。
- 用 curl 发起请求测试下单：`curl -X POST http://localhost:8080/api/portal/orders -H "Content-Type: application/json" -d '{"skuId":1001,"quantity":1,"addressId":1}'`：预期返回 `code=0`，并在数据库 `stock_flow` 看到 LOCK 记录。

---

## 🎨 Part B：前端任务（对应 Task 5~6）

### 1. 接口契约交接

- 请严格按照上述 Part A 的 API 契约，在 `src/api/order.ts` 和 `src/api/anomaly.ts` 中定义 TypeScript 接口和 Axios 请求方法（函数命名、入参类型、返回类型须与契约字段一一对应）。

### 2. 页面开发

- **`src/views/portal/OrderConfirm.vue`**：
  - 功能：展示商品信息、数量选择器、提交订单按钮。
  - 要求：必须使用 CSS 媒体查询（如 `<768px`），确保手机端商品卡片垂直排列，底部结算栏 fixed 定位。调用下单 API，成功后跳转/提示。
- **`src/views/admin/AnomalyList.vue`**：
  - 功能：使用 `el-table` 展示异常订单列表，包含异常类型、订单号、时间。
  - 要求：顶部带有 `el-select` 状态筛选器，使用 `el-pagination` 进行分页；筛选或翻页时需重新调用 `GET /api/admin/anomalies` 并正确传递 `pageNum`、`pageSize`、`status` 参数。

### 3. 验收命令

- `cd frontend && npm run build`：预期构建成功。
- 启动前端页面，检查手机模式（宽度 `<768px`）下的下单页布局（商品卡片垂直排列、底部结算栏 fixed）；检查后台异常列表能否请求并渲染数据，筛选与分页功能可正常触发请求。

---

## 📌 数据库脚本补充说明

补充说明：为遵循数据与结构分离原则，测试数据单独建脚本：V2.1__seed_test_data.sql 和 V2.2__seed_anomaly_data.sql。
