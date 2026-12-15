<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import ReplayControl from './ReplayControl.vue'

type TagType = 'primary' | 'success' | 'warning' | 'danger' | 'info'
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

const STEP_STATUS_MAP: Record<string, { text: string; type: TagType }> = {
  RUNNING: { text: '执行中', type: 'primary' },
  SUCCESS: { text: '成功', type: 'success' },
  FAILED: { text: '失败', type: 'danger' },
  DEGRADED: { text: '降级', type: 'warning' },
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

const CONNECTION_TYPE: Record<ConnectionState, TagType> = {
  idle: 'info',
  connecting: 'warning',
  connected: 'success',
  done: 'info',
  error: 'danger',
}

type ViewMode = 'live' | 'replay'

const route = useRoute()
const router = useRouter()
/**
 * 模式由路由决定：/admin/replay 固定回放，/admin/tasks/timeline 固定实时。
 * 切换 radio 时同步 router.replace，使 URL、菜单高亮、面包屑与面板保持一致。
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
  <el-card shadow="never">
    <div class="toolbar">
      <el-radio-group v-model="mode">
        <el-radio-button value="live">实时</el-radio-button>
        <el-radio-button value="replay">回放</el-radio-button>
      </el-radio-group>
      <span class="toolbar-label">任务 ID</span>
      <el-input-number
        v-model="taskId"
        :min="1"
        :controls="false"
        placeholder="请输入任务ID"
        style="width: 180px"
      />
      <template v-if="mode === 'live'">
        <el-button type="primary" :disabled="state === 'connecting'" @click="connect">
          连接
        </el-button>
        <el-button :disabled="state === 'idle'" @click="disconnect">断开</el-button>
        <el-tag :type="CONNECTION_TYPE[state]" size="small">
          {{ CONNECTION_TEXT[state] }}
        </el-tag>
      </template>
    </div>

    <template v-if="mode === 'live'">
      <el-timeline v-if="steps.length || terminal" class="timeline">
      <el-timeline-item
        v-for="(step, index) in steps"
        :key="`${step.stepId ?? 'null'}-${index}`"
        :timestamp="formatTimestamp(step.timestamp)"
        :type="STEP_STATUS_MAP[step.status]?.type ?? 'info'"
        placement="top"
      >
        <el-card shadow="never" class="step-card">
          <div class="step-header">
            <span class="step-agent">{{ AGENT_NAME_TEXT[step.agentName] ?? step.agentName }}</span>
            <el-tag :type="STEP_STATUS_MAP[step.status]?.type ?? 'info'" size="small">
              {{ STEP_STATUS_MAP[step.status]?.text ?? step.status }}
            </el-tag>
            <el-tag v-if="step.agentName === 'ProductOpsAgent'" type="info" size="small">
              只读建议
            </el-tag>
            <span class="step-elapsed">
              {{ step.elapsedMs === null ? '首条事件' : `距上一步 ${step.elapsedMs}ms` }}
            </span>
          </div>
          <p class="step-content">{{ step.content }}</p>
          <p
            v-if="step.agentName === 'ProductOpsAgent' && step.status === 'SUCCESS'"
            class="readonly-tip"
          >
            ProductOpsAgent 仅输出建议/草稿，不进入审批执行；如需执行请前往商品管理/库存管理进行后台操作。
          </p>
          <el-collapse v-if="step.json" class="step-json">
            <el-collapse-item title="JSON 数据" :name="String(index)">
              <pre class="json-pre">{{ step.json }}</pre>
            </el-collapse-item>
          </el-collapse>
        </el-card>
      </el-timeline-item>

      <el-timeline-item
        v-if="terminal"
        :timestamp="formatTimestamp(terminal.timestamp)"
        :type="terminal.kind === 'done' ? 'success' : 'danger'"
        placement="top"
      >
        <el-card shadow="never" class="step-card terminal-card">
          <div class="step-header">
            <span class="step-agent">
              {{ terminal.kind === 'done' ? '任务结束' : '任务异常' }}
            </span>
            <el-tag :type="terminal.kind === 'done' ? 'success' : 'danger'" size="small">
              {{ terminal.status }}
            </el-tag>
          </div>
          <p class="step-content">{{ terminal.message }}</p>
        </el-card>
      </el-timeline-item>
    </el-timeline>

      <el-empty v-else description="暂无事件，输入任务 ID 后点击「连接」" />
    </template>

    <ReplayControl v-else :task-id="taskId" />
  </el-card>
</template>

<style scoped>
.toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 20px;
}

.toolbar-label {
  font-size: 14px;
  color: #606266;
}

.timeline {
  padding-left: 4px;
}

.step-card {
  max-width: 900px;
}

.step-header {
  display: flex;
  align-items: center;
  gap: 10px;
}

.step-agent {
  font-size: 15px;
  font-weight: 600;
  color: #303133;
}

.step-elapsed {
  margin-left: auto;
  font-size: 12px;
  color: #909399;
  white-space: nowrap;
}

.step-content {
  margin: 10px 0 0;
  font-size: 14px;
  line-height: 1.6;
  color: #606266;
  white-space: pre-wrap;
  word-break: break-word;
}

.readonly-tip {
  margin: 8px 0 0;
  font-size: 12px;
  color: #909399;
}

.step-json {
  margin-top: 8px;
}

.json-pre {
  margin: 0;
  padding: 10px 12px;
  border-radius: 6px;
  background: #f5f7fa;
  font-size: 12px;
  line-height: 1.6;
  color: #303133;
  overflow-x: auto;
}

.terminal-card {
  border-left: 3px solid #67c23a;
}
</style>
