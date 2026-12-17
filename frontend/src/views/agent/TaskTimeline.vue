<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import ReplayControl from './ReplayControl.vue'

type ConnectionState = 'idle' | 'connecting' | 'connected' | 'done' | 'error'

/** SSE step 事件固定字段（切片3契约，不扩展） */
interface StepEvent {
  taskId: number
  stepId: number | null
  agentName: string
  content: string
  status: string
  /** epoch 秒 */
  timestamp: number
}

/** SSE done / error 事件固定字段 */
interface TerminalEvent {
  taskId: number
  status: string
  message: string
  timestamp: number
}

interface TimelineStep extends StepEvent {
  /** 相对上一条事件的到达间隔（客户端测量，毫秒） */
  elapsedMs: number | null
  /** content 若能解析为 JSON，则保存格式化后的文本 */
  json: string | null
}

const STEP_STATUS_MAP: Record<string, { text: string; tone: string }> = {
  RUNNING: { text: '执行中', tone: 'info' },
  SUCCESS: { text: '成功', tone: 'success' },
  FAILED: { text: '失败', tone: 'danger' },
  DEGRADED: { text: '降级', tone: 'warning' },
}

/** 6 个执行 Agent + 2 个编排角色展示名称映射 */
const AGENT_NAME_TEXT: Record<string, string> = {
  Planner: 'Planner · 规划器',
  OrderAgent: 'OrderAgent · 订单执行',
  InventoryAgent: 'InventoryAgent · 库存执行',
  LogisticsAgent: 'LogisticsAgent · 物流执行',
  RiskAgent: 'RiskAgent · 风控执行',
  ServiceAgent: 'ServiceAgent · 客服执行',
  ProductOpsAgent: 'ProductOpsAgent · 商品运营（只读建议）',
  Reviewer: 'Reviewer · 仲裁器',
}

const CONNECTION_TEXT: Record<ConnectionState, string> = {
  idle: '未连接',
  connecting: '连接中',
  connected: '已连接',
  done: '已完成',
  error: '连接异常',
}

const CONNECTION_TONE: Record<ConnectionState, string> = {
  idle: 'neutral',
  connecting: 'warning',
  connected: 'info',
  done: 'info',
  error: 'danger',
}

type ViewMode = 'live' | 'replay'

const route = useRoute()
const router = useRouter()
/**
 * 模式由路由决定：/admin/replay 固定回放，/admin/tasks/timeline 固定实时。
 * 切换按钮时同步 router.replace，使 URL、菜单高亮、面包屑与面板保持一致。
 */
const mode = computed<ViewMode>({
  get: () => (route.path === '/admin/replay' ? 'replay' : 'live'),
  set: (value: ViewMode) => {
    const target = value === 'replay' ? '/admin/replay' : '/admin/tasks/timeline'
    if (route.path === target) {
      return
    }
    const query = taskId.value ? { taskId: String(taskId.value) } : {}
    router.replace({ path: target, query })
  },
})
const taskId = ref<number | undefined>()
const state = ref<ConnectionState>('idle')
const steps = ref<TimelineStep[]>([])
const terminal = ref<(TerminalEvent & { kind: 'done' | 'error' }) | null>(null)

let source: EventSource | null = null
let lastArrival = 0
let retryCount = 0

const MAX_RETRY = 3

function stepTone(status: string) {
  return STEP_STATUS_MAP[status]?.tone ?? 'neutral'
}

/** content 整体或其中的 ```json 代码块能否解析为 JSON，能则返回格式化文本 */
function extractJson(content: string): string | null {
  const fenced = content.match(/```json\s*([\s\S]*?)```/i)
  const candidates = fenced?.[1] ? [content, fenced[1]] : [content]
  for (const candidate of candidates) {
    try {
      return JSON.stringify(JSON.parse(candidate), null, 2)
    } catch {
      // 继续尝试下一个候选
    }
  }
  return null
}

function formatTimestamp(timestamp: number) {
  if (!timestamp) {
    return '-'
  }
  const date = new Date(timestamp * 1000)
  const pad = (value: number) => String(value).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} `
    + `${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`
}

function closeSource() {
  if (source) {
    source.close()
    source = null
  }
}

function handleStep(event: Event) {
  const message = event as MessageEvent
  let data: StepEvent
  try {
    data = JSON.parse(message.data) as StepEvent
  } catch {
    return
  }
  const now = performance.now()
  const elapsedMs = lastArrival === 0 ? null : Math.round(now - lastArrival)
  lastArrival = now
  steps.value.push({
    ...data,
    elapsedMs,
    json: extractJson(data.content),
  })
}

function handleTerminal(event: Event, kind: 'done' | 'error') {
  const message = event as MessageEvent
  try {
    const data = JSON.parse(message.data) as TerminalEvent
    terminal.value = { ...data, kind }
  } catch {
    terminal.value = {
      taskId: taskId.value ?? 0,
      status: kind === 'done' ? 'SUCCESS' : 'FAILED',
      message: message.data,
      timestamp: Math.floor(Date.now() / 1000),
      kind,
    }
  }
  state.value = kind === 'done' ? 'done' : 'error'
  closeSource()
}

function handleConnectionError(event: Event) {
  // 服务端发送的 event: error 也是 MessageEvent，需要与连接错误区分
  if (event instanceof MessageEvent && event.data) {
    handleTerminal(event, 'error')
    return
  }
  retryCount += 1
  if (retryCount >= MAX_RETRY) {
    closeSource()
    state.value = 'error'
    ElMessage.error('SSE 连接失败，请确认任务 ID 存在且后端已启动')
    return
  }
  state.value = 'connecting'
}

function connect() {
  if (!taskId.value || taskId.value <= 0) {
    ElMessage.warning('请输入有效的任务 ID')
    return
  }
  closeSource()
  steps.value = []
  terminal.value = null
  lastArrival = 0
  retryCount = 0
  state.value = 'connecting'

  const es = new EventSource(`/api/agent/tasks/${taskId.value}/stream`)
  source = es

  es.onopen = () => {
    if (source !== es) {
      return
    }
    retryCount = 0
    state.value = 'connected'
  }
  es.addEventListener('step', handleStep)
  es.addEventListener('done', (event) => handleTerminal(event, 'done'))
  es.addEventListener('error', handleConnectionError)
}

function disconnect() {
  closeSource()
  state.value = 'idle'
}

function resetLiveState() {
  closeSource()
  steps.value = []
  terminal.value = null
  lastArrival = 0
  retryCount = 0
  state.value = 'idle'
}

function applyRouteState() {
  const fromQuery = Number(route.query.taskId)
  const hasQueryTaskId = Number.isInteger(fromQuery) && fromQuery > 0
  resetLiveState()
  if (hasQueryTaskId) {
    taskId.value = fromQuery
  }
  if (mode.value === 'live' && taskId.value) {
    connect()
  }
}

watch(
  () => route.fullPath,
  () => {
    applyRouteState()
  },
)

onMounted(() => {
  applyRouteState()
})

onBeforeUnmount(() => {
  closeSource()
})
</script>

<template>
  <div class="timeline-page">
    <section class="timeline-toolbar-card">
      <div class="toolbar">
        <div class="mode-switch" role="tablist" aria-label="查看模式">
          <button
            type="button"
            role="tab"
            class="mode-btn"
            :class="{ 'is-active': mode === 'live' }"
            :aria-selected="mode === 'live'"
            @click="mode = 'live'"
          >
            实时
          </button>
          <button
            type="button"
            role="tab"
            class="mode-btn"
            :class="{ 'is-active': mode === 'replay' }"
            :aria-selected="mode === 'replay'"
            @click="mode = 'replay'"
          >
            回放
          </button>
        </div>
        <label class="toolbar-field">
          <span class="toolbar-label">任务 ID</span>
          <el-input-number
            v-model="taskId"
            :min="1"
            :controls="false"
            placeholder="请输入任务ID"
            class="task-input"
          />
        </label>
        <template v-if="mode === 'live'">
          <el-button type="primary" :disabled="state === 'connecting'" @click="connect">
            连接
          </el-button>
          <el-button :disabled="state === 'idle'" @click="disconnect">断开</el-button>
          <span class="status-badge" :class="`is-${CONNECTION_TONE[state]}`">
            {{ CONNECTION_TEXT[state] }}
          </span>
        </template>
      </div>
    </section>

    <template v-if="mode === 'live'">
      <ol v-if="steps.length || terminal" class="step-list">
        <li
          v-for="(step, index) in steps"
          :key="`${step.stepId ?? 'null'}-${index}`"
          class="step-item"
          :class="`is-${stepTone(step.status)}`"
        >
          <span class="step-rail" aria-hidden="true"><span class="step-dot"></span></span>
          <article class="step-card">
            <div class="step-header">
              <div class="step-title-row">
                <span class="step-agent">{{ AGENT_NAME_TEXT[step.agentName] ?? step.agentName }}</span>
                <span class="status-badge" :class="`is-${stepTone(step.status)}`">
                  {{ STEP_STATUS_MAP[step.status]?.text ?? step.status }}
                </span>
                <span v-if="step.agentName === 'ProductOpsAgent'" class="role-badge">只读建议</span>
              </div>
              <div class="step-meta">
                <span class="step-time">{{ formatTimestamp(step.timestamp) }}</span>
                <span class="step-elapsed">
                  {{ step.elapsedMs === null ? '首条事件' : `距上一步 ${step.elapsedMs}ms` }}
                </span>
              </div>
            </div>
            <p class="step-content">{{ step.content }}</p>
            <p
              v-if="step.agentName === 'ProductOpsAgent' && step.status === 'SUCCESS'"
              class="readonly-tip"
            >
              ProductOpsAgent 仅输出建议/草稿，不进入审批执行；如需执行请前往商品管理/库存管理进行后台操作。
            </p>
            <details v-if="step.json" class="step-json">
              <summary class="step-json-head">
                <span>工具调用 / JSON 数据</span>
                <svg class="step-json-arrow" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                  <path d="m6 9 6 6 6-6" />
                </svg>
              </summary>
              <pre class="json-pre">{{ step.json }}</pre>
            </details>
          </article>
        </li>

        <li
          v-if="terminal"
          class="step-item"
          :class="terminal.kind === 'done' ? 'is-success' : 'is-danger'"
        >
          <span class="step-rail" aria-hidden="true"><span class="step-dot"></span></span>
          <article class="step-card terminal-card">
            <div class="step-header">
              <div class="step-title-row">
                <span class="step-agent">
                  {{ terminal.kind === 'done' ? '任务结束' : '任务异常' }}
                </span>
                <span
                  class="status-badge"
                  :class="terminal.kind === 'done' ? 'is-success' : 'is-danger'"
                >
                  {{ terminal.status }}
                </span>
              </div>
              <div class="step-meta">
                <span class="step-time">{{ formatTimestamp(terminal.timestamp) }}</span>
              </div>
            </div>
            <p class="step-content">{{ terminal.message }}</p>
          </article>
        </li>
      </ol>

      <div v-else class="state-panel">
        <span class="state-icon" aria-hidden="true">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
            <circle cx="12" cy="12" r="9" />
            <path d="M12 7.5V12l3 2" />
          </svg>
        </span>
        <h2 class="state-title">暂无事件</h2>
        <p class="state-desc">输入任务 ID 后点击「连接」，即可实时查看 Agent 执行步骤。</p>
      </div>
    </template>

    <ReplayControl v-else :task-id="taskId" />
  </div>
</template>

<style scoped>
.timeline-page {
  min-width: 0;
}

.timeline-toolbar-card {
  margin-bottom: 16px;
  padding: 12px 16px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-bg-surface);
}

.toolbar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px 12px;
}

.mode-switch {
  display: inline-flex;
  padding: 2px;
  border-radius: var(--radius-sm);
  background: var(--color-bg-subtle);
  border: 1px solid var(--color-border);
}

.mode-btn {
  min-height: 30px;
  padding: 0 14px;
  border: none;
  border-radius: 6px;
  background: transparent;
  font-size: var(--text-sm);
  font-weight: 500;
  color: var(--color-text-2);
  cursor: pointer;
  transition:
    background-color var(--dur-fast) var(--ease-out),
    color var(--dur-fast) var(--ease-out);
}

.mode-btn.is-active {
  background: var(--color-bg-surface);
  color: var(--admin-accent);
  font-weight: 600;
  box-shadow: var(--shadow-sm);
}

.toolbar-field {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}

.toolbar-label {
  font-size: var(--text-sm);
  color: var(--color-text-2);
  white-space: nowrap;
}

.task-input {
  width: 160px;
}

.status-badge {
  display: inline-flex;
  align-items: center;
  height: 22px;
  padding: 0 8px;
  border: 1px solid transparent;
  border-radius: var(--radius-xs);
  font-size: var(--text-xs);
  font-weight: 600;
  white-space: nowrap;
}

.status-badge.is-warning {
  color: var(--status-warning-fg);
  background: var(--status-warning-bg);
  border-color: var(--status-warning-border);
}

.status-badge.is-info {
  color: var(--status-info-fg);
  background: var(--status-info-bg);
  border-color: var(--status-info-border);
}

.status-badge.is-success {
  color: var(--status-success-fg);
  background: var(--status-success-bg);
  border-color: var(--status-success-border);
}

.status-badge.is-danger {
  color: var(--status-danger-fg);
  background: var(--status-danger-bg);
  border-color: var(--status-danger-border);
}

.status-badge.is-neutral {
  color: var(--status-neutral-fg);
  background: var(--status-neutral-bg);
  border-color: var(--status-neutral-border);
}

/* ---------- 时间线 ---------- */
.step-list {
  list-style: none;
  margin: 0;
  padding: 0;
}

.step-item {
  display: flex;
  align-items: stretch;
  gap: 12px;
  min-width: 0;
}

.step-rail {
  position: relative;
  flex: 0 0 16px;
  width: 16px;
  display: flex;
  justify-content: center;
  padding-top: 18px;
}

.step-rail::after {
  content: '';
  position: absolute;
  top: 34px;
  bottom: -8px;
  left: 50%;
  width: 1px;
  background: var(--color-border);
  transform: translateX(-50%);
}

.step-item:last-child .step-rail::after {
  display: none;
}

.step-dot {
  position: relative;
  z-index: 1;
  width: 10px;
  height: 10px;
  border-radius: 50%;
  border: 2px solid var(--color-border-strong);
  background: var(--color-bg-surface);
}

.step-item.is-info .step-dot {
  border-color: var(--status-info-fg);
  background: var(--status-info-fg);
}

.step-item.is-success .step-dot {
  border-color: var(--status-success-fg);
  background: var(--status-success-fg);
}

.step-item.is-warning .step-dot {
  border-color: var(--status-warning-fg);
  background: var(--status-warning-fg);
}

.step-item.is-danger .step-dot {
  border-color: var(--status-danger-fg);
  background: var(--status-danger-fg);
}

.step-card {
  flex: 1;
  min-width: 0;
  margin-bottom: 12px;
  padding: 12px 14px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-bg-surface);
}

.step-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 6px 12px;
}

.step-title-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  min-width: 0;
}

.step-agent {
  font-size: var(--text-base);
  font-weight: 600;
  color: var(--color-text-1);
  overflow-wrap: anywhere;
}

.role-badge {
  display: inline-flex;
  align-items: center;
  height: 22px;
  padding: 0 8px;
  border-radius: var(--radius-xs);
  background: var(--status-neutral-bg);
  color: var(--status-neutral-fg);
  font-size: var(--text-xs);
  font-weight: 500;
  white-space: nowrap;
}

.step-meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 4px 10px;
  font-size: var(--text-xs);
  color: var(--color-text-3);
  font-variant-numeric: tabular-nums;
}

.step-content {
  margin: 8px 0 0;
  font-size: var(--text-base);
  line-height: 1.65;
  color: var(--color-text-2);
  white-space: pre-wrap;
  word-break: break-word;
  overflow-wrap: anywhere;
}

.readonly-tip {
  margin: 8px 0 0;
  font-size: var(--text-sm);
  line-height: 1.6;
  color: var(--color-text-3);
}

.step-json {
  margin-top: 10px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  background: var(--color-bg-subtle);
}

.step-json-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  min-height: 36px;
  padding: 0 10px;
  list-style: none;
  font-size: var(--text-sm);
  font-weight: 600;
  color: var(--color-text-2);
  cursor: pointer;
}

.step-json-head::-webkit-details-marker {
  display: none;
}

.step-json-arrow {
  width: 16px;
  height: 16px;
  color: var(--color-text-3);
  transition: transform var(--dur-base) var(--ease-out);
}

.step-json[open] .step-json-arrow {
  transform: rotate(180deg);
}

.json-pre {
  margin: 0;
  padding: 10px 12px;
  border-top: 1px solid var(--color-border);
  background: var(--color-bg-surface);
  font-size: var(--text-xs);
  line-height: 1.65;
  color: var(--color-text-1);
  overflow-x: auto;
  white-space: pre;
}

.terminal-card {
  border-color: var(--color-border);
}

.step-item.is-success .terminal-card {
  border-color: var(--status-success-border);
  background: var(--status-success-bg);
}

.step-item.is-danger .terminal-card {
  border-color: var(--status-danger-border);
  background: var(--status-danger-bg);
}

/* ---------- 空状态 ---------- */
.state-panel {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  min-height: 220px;
  padding: 32px 16px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-bg-surface);
  text-align: center;
}

.state-icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 48px;
  height: 48px;
  margin-bottom: 12px;
  border-radius: 50%;
  background: var(--color-bg-subtle);
  color: var(--color-text-3);
}

.state-icon svg {
  width: 24px;
  height: 24px;
}

.state-title {
  margin: 0;
  font-size: var(--text-lg);
  font-weight: 600;
  color: var(--color-text-1);
}

.state-desc {
  margin: 6px 0 0;
  font-size: var(--text-base);
  color: var(--color-text-3);
}

@media (max-width: 767px) {
  .timeline-toolbar-card {
    padding: 12px;
  }

  .task-input {
    width: 130px;
  }

  .mode-btn {
    min-height: 40px;
    padding: 0 16px;
  }

  .step-item {
    gap: 8px;
  }

  .step-card {
    padding: 10px 12px;
  }

  .step-rail {
    flex-basis: 12px;
    width: 12px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .mode-btn,
  .step-json-arrow {
    transition: none;
  }
}
</style>
