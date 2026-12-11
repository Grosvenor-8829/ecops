# 模块 03：切片3 - 多 Agent 编排与大脑

## 🎯 本切片 Task List（按顺序逐项执行）

- [ ] Task 1: [后端] 编写 Flyway V3 迁移脚本，建立 `agent_task`、`agent_step`、`tool_call_log` 三张表，字段、类型、枚举取值严格遵循下方【1. 数据库设计 (Flyway V3)】。**前置条件**：工作区已具备 Flyway 依赖与迁移目录；**产出物**：V3 迁移脚本文件（存放于约定迁移目录）。
- [ ] Task 2: [后端] 封装 `DeepSeekClient` HTTP 客户端（输入 System Prompt 与 User Prompt，返回 String），并实现 JSON 解析与校验工具，解析规则严格遵循下方【2. LLM 客户端与 JSON 约束】。**前置条件**：HTTP 客户端依赖与配置可用；**产出物**：`DeepSeekClient` 与 JSON 解析/校验工具类，并生成 docs/schemas/agent-output.json 规范文件。
- [ ] Task 3: [后端] 定义 5 个执行 Agent 的接口与具体实现。严格按照下方【3. 5 个执行 Agent 规格】执行。若工作区未提供该规格，必须先输出“缺口清单”（逐项列出缺失内容，并标注每项缺失对 Task 3 实现与验收的影响），同时停止推进，等待人类明确确认后再继续；确认前不得生成任何 Agent 实现代码。**前置条件**：规格已就绪；**产出物**：`BaseAgent` 接口与 5 个 Agent 实现类。
- [ ] Task 4: [后端] 实现编排组件（Planner、并行调度、Reviewer），严格按下方【4. 编排组件定义】执行，并明确每条降级路径的触发条件与降级后的行为。**前置条件**：Task 2、Task 3 已完成；**产出物**：Planner、Orchestrator、Reviewer 组件。
- [ ] Task 5: [后端] 提供 SSE 实时推送接口，严格遵循下方【5. SSE 实时推送接口格式】执行，事件类型只能使用该格式中已定义的类型，不得自行编造。**前置条件**：Task 4 已完成；**产出物**：`POST /api/agent/tasks` 与 `GET /api/agent/tasks/{id}/stream` 接口实现。

## ⚠️ 执行与交互规则（必须遵守）

1. **单步推进**：每次回答只推进**一个 Task**。开始前输出“▶ 开始 Task X”；完成后输出“✅ 已完成 Task X”，并逐条列出该 Task 的验收自检结果（对应本 Task 的每项要求逐项核对），然后等待人类回复“确认继续”后再推进下一个 Task。若未收到“确认继续”，不得推进任何后续 Task。
2. **越界自检与阻断**：开始编写代码前输出“未引入硬禁止项，未越界”。**若发现存在越界风险（如缺依赖、需建未定义的表、需调用未提供的接口），必须立刻停止，先逐条输出风险点（风险描述 + 影响范围），等待人类确认后再继续。**
3. **LLM 红线**：绝对禁止使用 Function Calling。LLM 只能输出纯文本（文本内部包含 JSON 字符串），由 Java 代码提取并解析该 JSON 字符串。若模型返回非纯文本或包含非 JSON 内容，按【2. LLM 客户端与 JSON 约束】的解析失败路径处理，不得自动重试调用 Function Calling。

---

## 🛠️ Part A：后端任务细节

### 1. 数据库设计 (Flyway V3)

- **`agent_task` (任务主表)**：字段为 `id`、`order_no`、`anomaly_type`、`status`（枚举：RUNNING、SUCCESS、FAILED、PENDING_MANUAL）、`result_plan`（text，最终仲裁方案）、`created_at`。
- **`agent_step` (执行步骤)**：字段为 `id`、`task_id`、`agent_name`、`status`（枚举：RUNNING、SUCCESS、FAILED、DEGRADED）、`input_context`（text）、`output_result`（text）、`cost_ms`、`created_at`。
- **`tool_call_log` (工具日志)**：字段为 `id`、`step_id`、`tool_name`、`params`（text）、`response`（text）、`created_at`。

### 2. LLM 客户端与 JSON 约束

- `DeepSeekClient`：输入 System Prompt 和 User Prompt，返回 String。
- **JSON 输出格式要求（必须在 Prompt 中限制）**：
  LLM 必须返回如下格式的纯文本（使用 ```json 包裹）：
  ```json
  {
    "action": "LOCK_STOCK",
    "params": { "skuId": 1001, "qty": 1 },
    "reason": "库存不足，建议调拨"
  }
  ```
  **正例**：上述即合法返回；**反例**（应走解析失败路径）：缺失 `action` 字段、`params` 非对象、JSON 前混入非包裹说明性文字以外的多余结构。
- **解析与校验规则**：Java 侧提取首个 JSON 对象；解析失败时记录原始文本到 `agent_step.output_result`，并将状态记为 `DEGRADED`，返回兜底模板（如：`{"action":"MANUAL_CHECK","reason":"LLM解析失败"}`）。

### 3. 5 个执行 Agent 规格

所有 Agent 实现统一接口 `BaseAgent`，方法为 `AgentResult execute(AgentContext context)`。AgentResult 结构包含 `action`, `params`, `reason`, `confidence`。

- **`OrderAgent`**：工具（查订单状态、明细）。输出动作：CANCEL_ORDER, CHANGE_ADDRESS。
- **`InventoryAgent`**：工具（查可用库存、查流水）。输出动作：LOCK_STOCK, TRANSFER_STOCK。
- **`LogisticsAgent`**：工具（查轨迹、查时效）。输出动作：RESEND, INTERCEPT。
- **`RiskAgent`**：工具（查支付流水、风控规则）。输出动作：REFUND_MONEY, BLOCK_ACTION。
- **`ServiceAgent`**：工具（查工单、补偿规则）。输出动作：ISSUE_COUPON, REPLY_USER。

### 4. 编排组件详细定义（DAG 调度）

必须严格实现以下三个组件，并明确降级逻辑：

- **`Planner` (规划器)**
  - **输入**：异常单 (order_no, anomaly_type)。
  - **输出**：需要调用的 Agent 列表。
  - **异常路径**：若无法识别异常类型，默认返回全量 5 个 Agent 并标记人工介入。
- **`Orchestrator` (并行调度器)**
  - **输入**：Planner 提供的 Agent 列表。
  - **输出**：使用 `CompletableFuture.allOf()` 并行执行，收集所有 `AgentResult`。
  - **异常路径**：若某个 Agent 超时/失败，捕获异常，生成 `DEGRADED` 状态，不阻断其他 Agent。
- **`Reviewer` (仲裁器)**
  - **输入**：所有 `AgentResult` 集合。
  - **输出**：最终方案，写入 `agent_task.result_plan`。
  - **异常路径**：若发生规则无法解决的冲突，输出 `PENDING_MANUAL` 状态。

### 5. SSE 实时推送接口格式（强制要求）

- **`POST /api/agent/tasks`**：触发协同。返回 `taskId`。
- **`GET /api/agent/tasks/{id}/stream`** (SSE)：
  - **事件类型 (event)**：必须包含 `step`, `done`, `error`。
  - **数据格式 (data)**：必须为合法 JSON，字段结构固定。
  - **示例**：

    ```text
    event: step
    data: {"taskId": 1, "stepId": null, "agentName": "Planner", "content": "匹配到模板E1", "status": "SUCCESS", "timestamp": 1699999999}

    event: step
    data: {"taskId": 1, "stepId": 2, "agentName": "OrderAgent", "content": "查询完毕", "status": "SUCCESS", "timestamp": 1699999999}

    event: done
    data: {"taskId": 1, "status": "SUCCESS", "message": "任务完成", "timestamp": 1699999999}
    ```

---

## 🧪 验收命令（硬性断言标准）

**硬断言（必须通过）**

1. `cd backend && mvn clean compile`：编译通过。
2. **单测验收**：编写 `OrchestratorTest`，模拟传入 E1 异常订单。
   - `agent_step` 表应插入至少 4 条执行记录。
   - `agent_task.result_plan` 字段不为空。
   - 模拟 LLM 返回格式错误，断言对应 Agent 状态为 `DEGRADED`，且任务未中断。
3. **接口验收**：使用 `curl -N http://localhost:8080/api/agent/tasks/1/stream`。
   - 至少收到 1 条 `event: step` 数据，最后收到一条 `event: done` 数据，且在 `done` 后连接自动关闭；若在合理超时时间内未收到 `done` 或连接未关闭，则判定为失败。

**建议检查项（非硬断言）**

- SSE 数据字段完整性与时间戳合理性。
- 各 Agent 降级路径的日志可追溯性。

**失败判定与回退路径**：任一硬断言未通过即视为该 Task 验收失败；应停止推进，输出失败点与影响范围，等待人类确认后再修复。
