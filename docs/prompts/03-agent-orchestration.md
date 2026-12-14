# 模块 03：切片3 - 多 Agent 编排与大脑

## 🎯 本切片 Task List（按顺序逐项执行）

- [ ] Task 1: [后端] 编写 Flyway V3 迁移脚本，建立 `agent_task`、`agent_step`、`tool_call_log` 三张表。
- [ ] Task 2: [后端] 封装 `DeepSeekClient` HTTP 客户端，实现 JSON 解析与校验工具，并生成 `docs/schemas/agent-output.json`。
- [ ] Task 3: [后端] 定义执行 Agent 接口与实现：已存在 5 个执行 Agent 保留；新增 `ProductOpsAgent` 基础实现（若工作区尚无该类）。产出 `BaseAgent` 与 6 个执行 Agent。
- [ ] Task 4: [后端] 实现编排组件 Planner、Orchestrator、Reviewer，并定义 T5 运营诊断模板（接口/前端在切片7实现）。
- [ ] Task 5: [后端] 提供 SSE 实时推送接口，事件类型固定 `step`、`done`、`error`。

## ⚠️ 执行与交互规则

1. 单步推进；完成后等待“确认继续”。
2. 开始前输出“未引入硬禁止项，未越界”；发现越界风险立即停止。
3. 绝对禁止 Function Calling；LLM 只输出纯文本 JSON，由 Java 解析。
4. 已执行 V3 不回改；新增 ProductOps 相关代码可在本切片补基础类，T5 接口在切片7扩展。

## 🛠️ Part A：后端任务细节

### 1. 数据库设计 (Flyway V3)

- `agent_task`：`id`, `order_no`, `anomaly_type`, `status`（RUNNING、SUCCESS、FAILED、PENDING_MANUAL）, `result_plan`, `created_at`。
- `agent_step`：`id`, `task_id`, `agent_name`, `status`（RUNNING、SUCCESS、FAILED、DEGRADED）, `input_context`, `output_result`, `cost_ms`, `created_at`。
- `tool_call_log`：`id`, `step_id`, `tool_name`, `params`, `response`, `created_at`。

### 2. LLM 客户端与 JSON 约束

LLM 返回纯文本，内部包含：

```json
{
  "action": "LOCK_STOCK",
  "params": { "skuId": 1001, "qty": 1 },
  "reason": "库存不足，建议调拨"
}
```

解析失败：记录原始文本到 `agent_step.output_result`，状态记 `DEGRADED`，返回兜底 `{"action":"MANUAL_CHECK","reason":"LLM解析失败"}`。

### 3. 6 个执行 Agent 规格

统一接口 `BaseAgent.execute(AgentContext)`，返回 `AgentResult(action, params, reason, confidence)`。

- `OrderAgent`：查订单状态/明细/收货信息；动作 `CANCEL_ORDER`、`CHANGE_ADDRESS`。
- `InventoryAgent`：查库存/流水/低库存；动作 `LOCK_STOCK`、`TRANSFER_STOCK`、`REPLENISH_STOCK`（建议）。
- `LogisticsAgent`：查物流轨迹/时效；动作 `RESEND`、`INTERCEPT`。
- `RiskAgent`：查支付/退款/风控规则；动作 `REFUND_MONEY`、`BLOCK_ACTION`。
- `ServiceAgent`：查异常/补偿规则/优惠券模板；动作 `ISSUE_COUPON`、`REPLY_USER`。
- `ProductOpsAgent`：查 SPU/SKU/分类/销量/库存/优惠券模板；动作 `SUGGEST_LISTING`、`SUGGEST_PRICE`、`REPLENISH_STOCK`、`SUGGEST_COUPON`、`SUGGEST_CATEGORY`、`GENERATE_COPY`；只输出建议/草稿，不写库。

**审批范围口径**：
- `ISSUE_COUPON` 属于资金/补偿类写操作，**进入人工审批**；
- `REPLY_USER`、`GENERATE_COPY`、`SUGGEST_*` **不进入审批**；
- `ProductOpsAgent` 的建议优先级最低，不得覆盖资金安全、库存准确、履约时效、客户体验类结论，不生成待审批写操作。

### 4. 编排组件（DAG）

- `Planner`：根据 `anomaly_type` 选模板；无法识别返回全量 6 个并标记人工。
  - T1 E1：Order、Inventory、Risk、Service
  - T2 E2/E3：Order、Inventory、Logistics、Service
  - T3 E5：Order、Risk、Inventory、Service
  - T4 全量会诊：6 个执行 Agent
  - T5 运营诊断（非异常）：ProductOps、Inventory、Order、Service；接口在切片7实现。
- `Orchestrator`：`CompletableFuture.allOf()` 并行；单 Agent 失败/超时生成 `DEGRADED`，不阻断。
- `Reviewer`：按规则仲裁；优先级：资金安全 > 库存准确 > 履约时效 > 客户体验 > 运营建议。ProductOps 建议优先级最低，不得覆盖前四类结论，不生成待审批写操作。`ISSUE_COUPON` 进入人工审批；`REPLY_USER`、`GENERATE_COPY`、`SUGGEST_*` 不进入审批；规则无法解决输出 `PENDING_MANUAL`。

### 5. SSE 格式

- `POST /api/agent/tasks` 返回 `taskId`。
- `GET /api/agent/tasks/{id}/stream`：
  - 事件 `step`、`done`、`error`。
  - `step` data：`{"taskId":1,"stepId":null,"agentName":"Planner","content":"...","status":"SUCCESS","timestamp":1699999999}`
  - `done` data：`{"taskId":1,"status":"SUCCESS","message":"任务完成","timestamp":1699999999}`
  - 致命错误发送 `event: error`，随后 `completeWithError`。

## 🧪 验收命令（硬断言）

1. `cd backend && mvn clean compile` 通过。
2. `OrchestratorTest`：E1 至少 4 条 `agent_step`；`agent_task.result_plan` 非空；LLM 格式错误时对应 Agent `DEGRADED` 且任务不中断。
3. `curl -N http://localhost:8080/api/agent/tasks/1/stream`：至少 1 条 `step`，最后 `done` 后关闭。
4. ProductOpsAgent 基础单测通过；T5 运营诊断接口验收在切片7执行。
