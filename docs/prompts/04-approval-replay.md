# 模块 04：切片4 - 审批闭环与回放

## 🎯 本切片 Task List（按顺序逐项执行）

- [ ] Task 1: [后端] 编写 Flyway V4 迁移脚本，创建 `agent_approval`、`run_snapshot`、`run_snapshot_event` 三张表。需包含主键、时间戳，以及 `agent_approval.action_id` 的唯一约束。
- [ ] Task 2: [后端] 实现冲突仲裁逻辑和审批执行器。产出 `Reviewer` 类（纯 Java 代码规则检测）和 `ApprovalService` 类（负责审批执行及幂等控制）。
- [ ] Task 3: [后端] 提供快照事件回放 API，支持按任务ID查询 `run_snapshot_event` 列表。
- [ ] Task 4: [前端] 开发审批中心页面 `src/views/agent/ApprovalCenter.vue`。
- [ ] Task 5: [前端] 开发 Agent 时间线看板 `src/views/agent/TaskTimeline.vue`（接收 SSE）及回放控制条 `src/views/agent/ReplayControl.vue`。

## ⚠️ 执行与交互规则（必须遵守）

1. **单步推进**：每次回答只推进**一个 Task**。开始前输出“▶ 开始 Task X”；完成后输出“✅ 已完成 Task X”及验收自检结果，等待人类回复“确认继续”后再推进下一个 Task。
2. **越界自检与阻断**：开始编写代码前输出“未引入硬禁止项，未越界”。若发现越界风险，立刻停止并等待人类确认。
3. **过度设计红线**：禁止引入 SpEL 表达式、禁止引入 Spring StateMachine 等状态机框架。规则匹配用纯 Java（if-else 或策略模式），状态校验用枚举和 if 判断。

---

## 🛠️ Part A：后端任务（发给后端）

### 1. 数据库设计（Flyway V4）

- **`agent_approval`**：`id`, `action_id`(唯一约束, 用于幂等), `task_id`, `action_type`, `status`(PENDING, APPROVED, REJECTED, EXECUTING, SUCCESS, FAILED), `created_at`。
- **`run_snapshot`**：`id`, `task_id`, `created_at`。
- **`run_snapshot_event`**：`id`, `snapshot_id`, `task_id`, `event_type`, `payload`(text, 含状态快照), `created_at`。

### 2. 审批与执行逻辑

- **`Reviewer` (冲突检测)**：接收 5 个 Agent 结果，用纯 Java `if-else` 判断。若发生冲突（如调拨与退款），按代码规则生成一条 `agent_approval` 待审批记录。若有多个规则命中，按代码中的显式顺序决定优先级。
- **`ApprovalService` (执行与幂等)**：
  - 幂等控制：审批执行必须利用 `action_id` 数据库唯一约束实现。如果并发重复审批（同一 actionId 并发到达），捕获唯一键冲突异常，查询并返回首次执行结果，不得产生重复写库。
  - 事务与回滚：审批通过后的写操作（如调拨库存）必须在同一事务内完成。失败时回滚已变更数据，将审批状态标记为 FAILED，并落 `run_snapshot_event` 记录失败原因。
  - 状态流转校验：必须显式校验状态流转：`PENDING_APPROVAL → APPROVED / REJECTED → EXECUTING → SUCCESS / FAILED`。非法流转必须拒绝，返回统一错误码 `ILLEGAL_STATE_TRANSITION` 及 HTTP 409，并记录事件。禁止使用 Spring StateMachine，用枚举和 `if` 校验即可。

### 3. 验收命令

- **前置条件**：任务已进入待审批状态且存在对应 actionId。
- **动作**：`curl -X POST http://localhost:8080/api/agent/tasks/{id}/approve -d '{"actionId":"xxx", "result":"APPROVED"}'`
- **预期断言**：
  - 数据库中库存真实发生变化（比对变更前后值，变化量必须与审批动作数量一致）。
  - `run_snapshot_event` 表新增对应事件记录。
  - 重复发送相同 `actionId` 的请求，库存不会二次变化，接口返回首次结果。

---

## 🎨 Part B：前端任务（发给前端）

### 1. 页面开发

- **`src/views/agent/TaskTimeline.vue`**：
  - 核心演示页面。通过 `EventSource` 连接切片3定义的 SSE 接口。
  - **事件监听**：监听切片3定义的 `step`、`done`、`error` 事件，而非重新定义。
  - **渲染**：用时间线组件实时追加卡片（展示 Agent 名称、耗时、JSON 折叠面板）。
- **`src/views/agent/ApprovalCenter.vue`**：审批中心列表，弹窗展示待审批动作，调用审批 API。
- **`src/views/agent/ReplayControl.vue`**：回放控制条（播放/暂停/单步），数据源从 SSE 切换为 `run_snapshot_event` 列表。
- **请注意：请逐个输出组件代码。先给 `TaskTimeline.vue`，等待用户明确回复“继续”后再输出下一个组件。**

### 2. 验收命令

- 触发任务后，前端时间线应实时追加卡片，追加延迟不超过 500ms。
- 点击审批后，流程状态更新且时间线出现新事件。
- 点击回放，事件顺序与 `run_snapshot_event` 记录一致，且可暂停/继续/单步。
