# 模块 06：切片6 - 电商后台底盘接口与真实数据

## 🎯 本切片 Task List（按顺序逐项执行）

- [ ] Task 1: [后端] 实现分类、SPU、SKU 管理接口（分页、搜索、新增、编辑、上下架、软删除）。
- [ ] Task 2: [后端] 实现库存管理接口（列表、预警、调整、流水查询）。
- [ ] Task 3: [后端] 实现优惠券最小闭环接口（模板查询/新增、发券、我的优惠券）。
- [ ] Task 4: [后端] 实现工作台真实统计接口 `GET /api/admin/dashboard/stats`。
- [ ] Task 5: [后端/脚本] 校验/补齐种子数据：分类 10、SPU 70~80、SKU 100~160、订单 200~250、异常、流水、优惠券、Agent 任务/审批/回放。
- [ ] Task 6: [前端] 开发商品管理、分类管理、库存管理页面，工作台接入真实统计。

## ⚠️ 执行与交互规则

1. 单步推进；开始前输出“未引入硬禁止项，未越界”。
2. 表结构已在 V2 建好，本切片**不得再新建 V6 建 category/spu/sku/coupon 表**；如确需补字段，先停下说明并等待确认。
3. 不引入品牌、标签、首页装修、AI 配置页、文件上传、完整售后、多仓调拨引擎。
4. 种子数据遵循结构与数据分离；不在运行时随机生成。

## 🛠️ Part A：后端任务

### 1. 分类/SPU/SKU 接口

- 分类：`GET /api/admin/categories`、`POST /api/admin/categories`、`PUT /api/admin/categories/{id}`、`DELETE /api/admin/categories/{id}`。
- SPU：`GET /api/admin/spus?pageNum&pageSize&keyword&categoryId&status`；`POST`、`PUT /{id}`、`DELETE /{id}`、`PUT /{id}/status`。
- SKU：`GET /api/admin/skus?spuId&pageNum&pageSize`；`POST`、`PUT /{id}`、`DELETE /{id}`、`PUT /{id}/status`。
- 返回统一 `Result`，分页 `PageResult`；软删除用 `is_deleted`。

### 2. 库存管理接口

- `GET /api/admin/stocks?pageNum&pageSize&skuId&lowStock`
- `GET /api/admin/stocks/{skuId}/flows?pageNum&pageSize`
- `POST /api/admin/stocks/adjust`：`{skuId, delta, reason}`；写 `stock_flow`，`biz_type=ADJUST`，记录 `before_qty/after_qty`，乐观锁，写 `operation_log`。
- 低库存阈值默认 10，可查询参数传入；不做多仓。

### 3. 优惠券最小闭环

- `GET /api/admin/coupon-templates`
- `POST /api/admin/coupon-templates`
- `POST /api/admin/coupons/issue`：`{userId, couponTemplateId, source}`；写 `user_coupon`，更新 `issued_qty`，写审计。
- `GET /api/portal/coupons/my`：当前用户 `user_coupon`。

### 4. 工作台真实统计

- `GET /api/admin/dashboard/stats` 返回：
  - `salesTrend` 近 7 日销售额
  - `orderStatusDistribution` 各状态订单数
  - `lowStockTop10` 库存预警 TOP10
  - `agentTaskCompletionRate` Agent 任务完成率
- 全部真实查询，不允许 mock。

### 5. 种子数据校验/补齐

- `V2.1__seed_base_data.sql`：分类 10、SPU 70~80、SKU 100~160、stock、优惠券模板 3~5、agent_def 含 6 执行 Agent。
- `V2.2__seed_anomaly_data.sql`：E1~E5 强异常各 1~2 笔，保留 5~8 笔。
- `V2.3__seed_orders.sql` 或生成器：订单 200~250 笔，近 6 个月，状态分布合理；订单明细引用真实 SKU；金额与价格一致。
- 固定随机种子；生成后导出 SQL；演示前可清库重跑。

## 🎨 Part B：前端任务

- `src/views/admin/ProductList.vue`：SPU 列表 + 分类筛选 + 搜索 + 新增/编辑/上下架/删除；展开查看 SKU。
- `src/views/admin/CategoryList.vue`：分类列表/树，新增/编辑/删除。
- `src/views/admin/StockList.vue`：库存列表、低库存筛选、库存调整弹窗、流水查看。
- `src/views/admin/Workbench.vue`：4 个 ECharts 调 `/api/admin/dashboard/stats`，删除 mock。
- 菜单只保留：工作台、商品管理、分类管理、库存管理、订单管理、异常订单、Agent 任务、审批中心、回放、用户权限；不加入品牌/标签/首页装修/AI 配置。

## 🧪 验收命令

1. `cd backend && mvn clean compile` 通过；确认无新增建表脚本（V2 已含表）。
2. `curl http://localhost:8080/api/admin/dashboard/stats` 返回 code=0，四类数据非空。
3. 数据库统计：分类 10、SPU 70~80、SKU 100~160、订单 200~250。
4. `cd frontend && npm run build` 通过；商品/分类/库存/工作台可访问，工作台无 mock 注释。
