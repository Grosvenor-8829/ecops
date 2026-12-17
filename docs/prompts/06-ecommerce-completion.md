# 模块 06：切片6 - 电商后台底盘接口与真实数据

## 🎯 本切片 Task List（按顺序逐项执行）

- [ ] Task 1: [后端] 实现分类、SPU、SKU 管理接口（分页、搜索、新增、编辑、上下架、软删除、SKU 规格属性维护）。
- [ ] Task 2: [后端] 实现库存管理接口（列表、预警、调整、流水查询）。
- [ ] Task 3: [后端] 实现优惠券最小闭环接口（模板查询/新增、发券、我的优惠券）。
- [ ] Task 4: [后端] 实现工作台真实统计接口 `GET /api/admin/dashboard/stats`。
- [ ] Task 5: [后端/脚本] 校验/补齐种子数据：分类、SPU、SKU（含 `spec_attrs`）、订单、异常、流水、优惠券、地址、购物车、消息、Agent 任务/审批/回放。
- [ ] Task 6: [前端] 开发商品管理、分类管理、库存管理页面，工作台接入真实统计。
- [ ] Task 7: [后端] 实现后台手动消息管理接口：接收用户列表、定向/群发消息、发送记录分页。
- [ ] Task 8: [前端] 开发后台消息管理页面 `src/views/admin/MessageManage.vue`，并在 V6 RBAC 种子中新增“消息管理”菜单授权 ADMIN/OPERATOR。

## ⚠️ 执行与交互规则

1. 单步推进；开始前输出“未引入硬禁止项，未越界”。
2. 表结构已在 V2 建好，本切片**不得再新建 V6 建 category/spu/sku/coupon/cart/message 表**；如确需补字段，先停下说明并等待确认。
3. 不引入品牌、标签、首页装修、AI 配置页、文件上传、完整售后、多仓调拨引擎。
4. 种子数据遵循结构与数据分离；不在运行时随机生成。RBAC 演示种子 `V6__seed_auth_rbac.sql` 允许在本地原地新增“消息管理”菜单并清库重建。

## 🛠️ Part A：后端任务

### 1. 分类/SPU/SKU 接口

- 分类：`GET /api/admin/categories`、`POST /api/admin/categories`、`PUT /api/admin/categories/{id}`、`DELETE /api/admin/categories/{id}`。
- SPU：`GET /api/admin/spus?pageNum&pageSize&keyword&categoryId&status`；`POST`、`PUT /{id}`、`DELETE /{id}`、`PUT /{id}/status`。
- SKU：`GET /api/admin/skus?spuId&pageNum&pageSize`；`POST`、`PUT /{id}`、`DELETE /{id}`、`PUT /{id}/status`。
- **SKU 规格属性**：SKU 管理接口与页面需返回并支持手动编辑 `specAttrs`（JSON 数组，动态增删，校验最多 10 项，种子每 SKU 5 项，属性名不可重复）；SKU 列表展示属性摘要。
- 返回统一 `Result`，分页 `PageResult`；软删除用 `is_deleted`。

### 2. 库存管理接口

- `GET /api/admin/stocks?pageNum&pageSize&skuId&lowStock`
- `GET /api/admin/stocks/{skuId}/flows?pageNum&pageSize`
- `POST /api/admin/stocks/adjust`：`{skuId, delta, reason}`；写 `stock_flow`，`biz_type=ADJUST`，记录 `before_qty/after_qty`，乐观锁，写 `operation_log`。
- 低库存阈值默认 10，可查询参数传入；不做多仓。

### 3. 优惠券最小闭环

- `GET /api/admin/coupon-templates`
- `POST /api/admin/coupon-templates`
- `POST /api/admin/coupons/issue`：`{userId, couponTemplateId, source}`；写 `user_coupon`，更新 `issued_qty`，写审计，并写 COUPON 消息。
- `GET /api/portal/coupons/my`：当前用户 `user_coupon`。

### 4. 工作台真实统计

- `GET /api/admin/dashboard/stats` 返回：
  - `salesTrend` 近 7 日销售额
  - `orderStatusDistribution` 各状态订单数
  - `lowStockTop10` 库存预警 TOP10
  - `agentTaskCompletionRate` Agent 任务完成率
- 全部真实查询，不允许 mock。

### 5. 后台手动消息管理（并入）

- **接收用户列表**：`GET /api/admin/messages/recipients`，返回启用普通 USER 用户列表（ADMIN/OPERATOR 可用）。
- **发送消息**：`POST /api/admin/messages`
  - 支持 `userIds` 定向发送或 `sendToAllUsers=true` 群发普通用户；
  - 校验标题 ≤100、内容 ≤500、类型 ORDER/COUPON/SYSTEM、跳转路径需以 `/` 开头；
  - 限制单次接收用户 ≤500；
  - 写 `user_message`（`biz_type=MANUAL`），写 `operation_log`（module=MESSAGE, action=SEND）。
- **发送记录**：`GET /api/admin/messages?pageNum&pageSize`，分页查询手动发送记录（`biz_type=MANUAL`），附带接收用户昵称/用户名与已读状态。
- 权限：复用 `/api/admin/**` 的 ADMIN/OPERATOR 拦截，普通 USER 访问返回 403。
- 菜单：`V6__seed_auth_rbac.sql` 新增“消息管理”菜单（`/admin/messages`）并授权给 ADMIN、OPERATOR；改动后清库重建 `ecops_dev`。

### 6. 种子数据校验/补齐（最终）

- `V2.1__seed_base_data.sql`：分类 10、SPU 70~80、SKU 100~160（全部 `spec_attrs` 非空，种子每 SKU 5 项，最多 10 项）、stock、优惠券模板 3~5、`agent_def` 含 6 执行 + 2 编排、4 条演示地址、2 条购物车（user id=1）、演示消息若干（ORDER/COUPON/SYSTEM，含未读/已读）。
- `V2.2__seed_anomaly_data.sql`：E1~E5 强异常各 1~2 笔，保留 5~8 笔。
- `V2.3__seed_orders.sql` 或生成器：订单 200~250 笔，近 6 个月，状态分布合理；订单明细引用真实 SKU；金额与价格一致。
- 固定随机种子；生成后导出 SQL；演示前可清库重跑。

## 🎨 Part B：前端任务

- `src/views/admin/ProductList.vue`：SPU 列表 + 分类筛选 + 搜索 + 新增/编辑/上下架/删除；展开查看 SKU，SKU 弹窗支持编辑 `specAttrs`（动态增删、≤10 项、属性名不可重复）。
- `src/views/admin/CategoryList.vue`：分类列表/树，新增/编辑/删除。
- `src/views/admin/StockList.vue`：库存列表、低库存筛选、库存调整弹窗、流水查看。
- `src/views/admin/Workbench.vue`：4 个 ECharts 调 `/api/admin/dashboard/stats`，删除 mock。
- `src/views/admin/MessageManage.vue`：`/admin/messages`，选择指定用户/全部普通用户、消息类型、标题、内容、可选跳转路径；下方展示手动发送记录与已读状态。
- 菜单保留：工作台、商品管理、分类管理、库存管理、订单管理、异常订单、Agent 任务、审批中心、回放、用户权限、**消息管理**；不加入品牌/标签/首页装修/AI 配置。

## 🧪 验收命令

1. `cd backend && mvn clean compile` 通过；确认商品/购物车/消息等表在 V2，无新增建表脚本。
2. `curl http://localhost:8080/api/admin/dashboard/stats` 返回 code=0，四类数据非空。
3. 数据库统计：分类 10、SPU 70~80、SKU 100~160（`spec_attrs` 全部非空）、订单 200~250、地址 4、购物车 2、演示消息存在。
4. `GET /api/admin/messages/recipients` 返回普通用户；`POST /api/admin/messages` 定向/群发成功并写 `operation_log`；`GET /api/admin/messages` 可查发送记录与已读状态；user 访问返回 403。
5. `cd frontend && npm run build` 通过；商品/分类/库存/工作台/消息管理可访问，工作台无 mock 注释。
