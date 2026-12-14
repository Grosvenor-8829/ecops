# 模块 07：切片7 - 订单管理与 Agent 协同闭环

## 🎯 本切片 Task List

- [ ] Task 1: [后端] 后台订单管理接口：列表、详情、发货、取消。
- [ ] Task 2: [后端] 异常详情与“发起 Agent 任务”接口；Agent 任务分页列表。
- [ ] Task 3: [后端] 扩展 ProductOpsAgent 的 T5 运营诊断模板与接口；只建议不写库。
- [ ] Task 4: [后端] 扩展 ApprovalService 执行动作：发券、库存补入/调拨、取消订单、改地址、退款模拟、风控阻断。
- [ ] Task 5: [前端] 订单管理页、异常详情页、Agent 任务列表、ProductOps 运营诊断入口；串联时间线/审批/回放。

## ⚠️ 执行与交互规则

1. 单步推进；开始前输出“未引入硬禁止项，未越界”。
2. 已执行 V1~V6 不回改；如确需新字段先停下确认。
3. ProductOpsAgent 基础类已在切片3；本切片只扩展 T5 模板/接口/前端，不重复新增类。
4. ProductOpsAgent 只输出建议/草稿；不得自动改价、上下架、发券、改库存。

## 🛠️ Part A：后端任务

### 1. 订单管理

- `GET /api/admin/orders?pageNum&pageSize&status&orderNo`
- `GET /api/admin/orders/{id}`：订单、明细、支付、物流、异常摘要。
- `POST /api/admin/orders/{id}/ship`：仅状态 20 可发货；状态改 30，写 `logistics_track`（SHIPPED/IN_TRANSIT，last_track_at=now），写 `operation_log`。
- `POST /api/admin/orders/{id}/cancel`：仅待支付/待发货可取消；释放预占，写 `stock_flow` RELEASE；写 `operation_log`。

### 2. 异常与 Agent 任务

- `GET /api/admin/anomalies/{id}`：异常详情、订单摘要、关联任务。
- `POST /api/admin/anomalies/{id}/agent-task`：按异常类型创建 Agent 任务，返回 `taskId`；异常状态 0→1。
- `GET /api/agent/tasks?pageNum&pageSize&status&orderNo`：任务列表。
- 复用现有 `POST /api/agent/tasks`、SSE、审批、回放接口。

### 3. ProductOpsAgent 与 T5

- ProductOpsAgent 允许动作：`SUGGEST_LISTING`、`SUGGEST_PRICE`、`REPLENISH_STOCK`、`SUGGEST_COUPON`、`SUGGEST_CATEGORY`、`GENERATE_COPY`。
- 只输出建议/草稿，不写库；`action` 不在允许集合则 `DEGRADED`。
- Planner 的 T5 运营诊断模板：ProductOps、Inventory、Order、Service；独立接口：
  - `POST /api/agent/operation-diagnosis`，请求 `{goal, scope}`，返回 `taskId`；可复用 SSE。
  - 不写入 `order_anomaly`，不进入 E1~E5 异常列表。
- Reviewer：ProductOps 建议优先级最低，不得覆盖资金/库存/履约/客户体验结论；建议类动作不生成待审批写操作，只返回建议卡片。

### 4. ApprovalService 执行动作扩展

审批通过后按 `action_type` 执行，均需幂等与事务：

- `ISSUE_COUPON`：写 `user_coupon`，更新 `coupon_template.issued_qty`。
- `TRANSFER_STOCK`/`REPLENISH_STOCK`：单仓简化，增加 `available_qty` 或调整锁定，写 `stock_flow`（TRANSFER_ADJUST/ADJUST），记录前后值。
- `CANCEL_ORDER`：订单状态 50，释放预占，写 RELEASE 流水。
- `CHANGE_ADDRESS`：改订单收货人/电话/地址。
- `REFUND_MONEY`：写 `refund_record` 模拟 SUCCESS；不接真实支付；E5 可补库存回滚。
- `BLOCK_ACTION`：只记录阻断，不写业务数据。
- ProductOps 的 `SUGGEST_*` 不进入审批执行；如需执行由后台 CRUD/人工发起。

### 5. 种子补充

- `agent_def` 已含 `ProductOpsAgent`；准备一条 T5 运营诊断演示数据；保留 E1~E5 强异常。

## 🎨 Part B：前端任务

- `src/views/admin/OrderList.vue`：订单分页、状态筛选、详情弹窗、发货/取消按钮。
- `src/views/admin/AnomalyDetail.vue`：异常详情 + “发起 Agent 任务”按钮 + 关联任务/时间线入口。
- `src/views/agent/TaskList.vue`：Agent 任务列表、状态筛选、新建“运营诊断”入口。
- ProductOps 建议以只读卡片展示，不显示审批通过按钮；可显示“转后台操作”提示。
- 时间线 Agent 名称映射新增 `ProductOpsAgent`；审批中心只显示需审批的库存/物流/资金动作。

## 🧪 验收

1. 后台订单可列表、发货、取消，状态与流水变化正确。
2. 异常详情点击“发起 Agent 任务”后生成任务，SSE 时间线显示 6+2 中对应 Agent。
3. T5 运营诊断返回 ProductOps 建议，不产生库存/订单/优惠券写操作。
4. 审批通过 `ISSUE_COUPON` 后 `user_coupon` 新增记录；审批通过库存动作后 `stock`/`stock_flow` 变化；重复 actionId 不重复执行。
5. 回放事件顺序与 `run_snapshot_event` 一致。
