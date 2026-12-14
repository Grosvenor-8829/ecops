# 模块 04：切片4 - 审批闭环与回放

## 🎯 本切片 Task List（按顺序逐项执行）

- [ ] Task 1: [后端] 编写 Flyway V4 迁移脚本，创建 `agent_approval`、`run_snapshot`、`run_snapshot_event` 三张表。需含主键、时间戳、`agent_approval.action_id` 唯一约束。
- [ ] Task 2: [后端] 实现冲突仲裁逻辑和审批执行器。产出 `Reviewer` 和 `ApprovalService`。
- [ ] Task 3: [后端] 提供快照事件回放 API，支持按任务ID查询 `run_snapshot_event` 列表。
- [ ] Task 4: [前端] 开发审批中心页面 `src/views/agent/ApprovalCenter.vue`。
- [ ] Task 5: [前端] 开发 Agent 时间线看板 `TaskTimeline.vue` 及回放控制条 `ReplayControl.vue`。

## ⚠️ 执行与交互规则

1. 单步推进；完成后等待确认。
2. 编写前输出“未引入硬禁止项，未越界”；发现越界立即停止。
3. 过度设计红线：禁止 SpEL、禁止 Spring StateMachine；规则用纯 Java，状态校验用枚举和 if。

## 🛠️ Part A：后端任务

### 1. 数据库设计（Flyway V4）

- `agent_approval`：`id`, `action_id`(唯一约束，用于幂等), `task_id`, `action_type`, `status`(PENDING, APPROVED, REJECTED, EXECUTING, SUCCESS, FAILED), `created_at`。
- `run_snapshot`：`id`, `task_id`, `created_at`。
- `run_snapshot_event`：`id`, `snapshot_id`, `task_id`, `event_type`, `payload`(text，含状态快照), `created_at`。

### 2. 审批与执行逻辑

- `Reviewer`：接收 Agent 结果，纯 Java 判断；发生冲突按代码规则生成 `agent_approval` 待审批记录；多个规则命中按显式顺序。
  - **人工审批口径**：`ISSUE_COUPON` 属于资金/补偿类写操作，进入人工审批；`REPLY_USER`、`GENERATE_COPY`、`SUGGEST_*` 不进入审批；`ProductOpsAgent` 建议优先级最低，不得覆盖资金安全、库存准确、履约时效、客户体验类结论，不生成待审批写操作。
- `ApprovalService`：
  - 幂等：利用 `action_id` 唯一约束；并发重复审批捕获唯一键冲突，查询并返回首次结果，不得重复写库。
  - 事务与回滚：写操作同一事务；失败回滚并标记 FAILED，落 `run_snapshot_event` 记录失败原因。
  - 状态流转：`PENDING_APPROVAL → APPROVED/REJECTED → EXECUTING → SUCCESS/FAILED`；非法流转返回错误码 `ILLEGAL_STATE_TRANSITION` 和 HTTP 409，并记录事件。
- 切片7扩展动作：`ISSUE_COUPON`（进入人工审批）、`TRANSFER_STOCK`、`REPLENISH_STOCK`、`CANCEL_ORDER`、`CHANGE_ADDRESS`、`REFUND_MONEY`；`BLOCK_ACTION` 只记录；`REPLY_USER`、`GENERATE_COPY`、`SUGGEST_*` 不进入审批，其中 ProductOps 的 `SUGGEST_*`/`GENERATE_COPY` 不进入审批执行。

### 3. 验收命令

- 前置：任务进入待审批且存在 actionId。
- `curl -X POST http://localhost:8080/api/agent/tasks/{id}/approve -d '{"actionId":"xxx","result":"APPROVED"}'`
- 预期：库存/订单/券真实变化；`run_snapshot_event` 新增；重复 actionId 不二次变化。

---

## 🎨 Part B：前端任务

### 1. 页面开发

- `src/views/agent/TaskTimeline.vue`：EventSource 连接 SSE；监听 `step`、`done`、`error`；时间线卡片展示 Agent 名称、耗时、JSON 折叠面板。
- `src/views/agent/ApprovalCenter.vue`：审批列表、弹窗、通过/拒绝，调用审批 API。
- `src/views/agent/ReplayControl.vue`：播放/暂停/单步，数据源切换为 `run_snapshot_event` 列表。
- 逐个输出组件；先给 `TaskTimeline.vue`，确认后再给下一个。

### 2. 验收命令

- 触发任务后时间线实时追加卡片，延迟 ≤500ms。
- 审批后状态更新且时间线出现新事件。
- 回放事件顺序与 `run_snapshot_event` 一致，可暂停/继续/单步。
