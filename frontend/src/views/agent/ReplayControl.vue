<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { listReplayEvents } from '../../api/replay'
import type { ReplayEventVO } from '../../api/replay'

const props = defineProps<{ taskId?: number }>()

const PLAY_INTERVAL_MS = 1000
const LOAD_DEBOUNCE_MS = 400

const EVENT_TYPE_MAP: Record<string, { text: string; tone: string }> = {
  APPROVAL_PENDING: { text: '待审批', tone: 'warning' },
  APPROVAL_APPROVED: { text: '审批通过', tone: 'info' },
  APPROVAL_REJECTED: { text: '审批拒绝', tone: 'danger' },
  APPROVAL_EXECUTING: { text: '开始执行', tone: 'info' },
  APPROVAL_SUCCESS: { text: '执行成功', tone: 'success' },
  APPROVAL_FAILED: { text: '执行失败（已回滚）', tone: 'danger' },
  ERROR: { text: '异常', tone: 'danger' },
}

const events = ref<ReplayEventVO[]>([])
const currentIndex = ref(0)
const loading = ref(false)
const playing = ref(false)

const visibleEvents = computed(() => events.value.slice(0, currentIndex.value))
const atEnd = computed(() => currentIndex.value >= events.value.length)
const progressPercent = computed(() =>
  events.value.length ? Math.round((currentIndex.value / events.value.length) * 100) : 0,
)

const emptyText = computed(() => {
  if (!props.taskId || props.taskId <= 0) {
    return '请输入任务 ID'
  }
  return '该任务暂无回放事件（仅产生审批动作的异常任务有回放快照）'
})

function eventTone(eventType: string) {
  return EVENT_TYPE_MAP[eventType]?.tone ?? 'neutral'
}

let playTimer: number | undefined
let loadTimer: number | undefined

function pause() {
  playing.value = false
  if (playTimer !== undefined) {
    window.clearInterval(playTimer)
    playTimer = undefined
  }
}

function play() {
  if (!events.value.length || atEnd.value) {
    return
  }
  pause()
  playing.value = true
  playTimer = window.setInterval(() => {
    if (currentIndex.value < events.value.length) {
      currentIndex.value += 1
    }
    if (currentIndex.value >= events.value.length) {
      pause()
    }
  }, PLAY_INTERVAL_MS)
}

function togglePlay() {
  if (playing.value) {
    pause()
  } else {
    play()
  }
}

function stepForward() {
  pause()
  if (currentIndex.value < events.value.length) {
    currentIndex.value += 1
  }
}

function reset() {
  pause()
  currentIndex.value = 0
}

async function loadEvents() {
  pause()
  events.value = []
  currentIndex.value = 0
  if (!props.taskId || props.taskId <= 0) {
    return
  }
  loading.value = true
  try {
    events.value = await listReplayEvents(props.taskId)
  } catch (error) {
    const message = error instanceof Error ? error.message : '加载回放事件失败'
    ElMessage.error(message)
  } finally {
    loading.value = false
  }
}

function parsePayload(payload: string): Record<string, unknown> | null {
  try {
    const parsed = JSON.parse(payload)
    return typeof parsed === 'object' && parsed !== null
      ? (parsed as Record<string, unknown>)
      : null
  } catch {
    return null
  }
}

function prettyPayload(payload: string) {
  const parsed = parsePayload(payload)
  return parsed ? JSON.stringify(parsed, null, 2) : payload
}

function summarize(event: ReplayEventVO) {
  const payload = parsePayload(event.payload)
  const candidate = payload?.message ?? payload?.conflictReason ?? payload?.actionType
  return typeof candidate === 'string' ? candidate : '—'
}

function formatTime(value: string) {
  return value ? value.replace('T', ' ').slice(0, 19) : '-'
}

watch(
  () => props.taskId,
  () => {
    if (loadTimer !== undefined) {
      window.clearTimeout(loadTimer)
    }
    loadTimer = window.setTimeout(() => {
      loadTimer = undefined
      loadEvents()
    }, LOAD_DEBOUNCE_MS)
  },
  { immediate: true },
)

onBeforeUnmount(() => {
  pause()
  if (loadTimer !== undefined) {
    window.clearTimeout(loadTimer)
  }
})
</script>

<template>
  <div class="replay-control">
    <section class="replay-toolbar">
      <div class="replay-actions">
        <el-button :disabled="!events.length" @click="reset">重置</el-button>
        <el-button :disabled="!events.length || atEnd" @click="stepForward">单步</el-button>
        <el-button
          type="primary"
          :disabled="!events.length || atEnd"
          @click="togglePlay"
        >
          {{ playing ? '暂停' : '播放' }}
        </el-button>
      </div>
      <div class="replay-progress-wrap">
        <div
          class="replay-progress-track"
          role="progressbar"
          aria-label="回放进度"
          :aria-valuemin="0"
          :aria-valuemax="events.length"
          :aria-valuenow="currentIndex"
        >
          <div class="replay-progress-fill" :style="{ width: `${progressPercent}%` }"></div>
        </div>
        <span class="replay-progress-text">进度 {{ currentIndex }} / {{ events.length }}</span>
      </div>
    </section>

    <div v-loading="loading" class="replay-body">
      <div v-if="!loading && !events.length" class="state-panel">
        <span class="state-icon" aria-hidden="true">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
            <path d="M4 12a8 8 0 1 0 2.4-5.7" />
            <path d="M4 4v4h4" />
            <path d="m10.5 9 4 3-4 3V9Z" />
          </svg>
        </span>
        <h2 class="state-title">{{ (props.taskId ?? 0) > 0 ? '暂无可回放事件' : '请输入任务 ID' }}</h2>
        <p class="state-desc">{{ emptyText }}</p>
      </div>

      <div v-else-if="!loading && currentIndex === 0" class="state-panel">
        <span class="state-icon" aria-hidden="true">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
            <circle cx="12" cy="12" r="9" />
            <path d="m10 8.5 5 3.5-5 3.5v-7Z" />
          </svg>
        </span>
        <h2 class="state-title">共 {{ events.length }} 条回放事件</h2>
        <p class="state-desc">点击「播放」或「单步」开始回放审批与执行过程。</p>
      </div>

      <ol v-else class="event-list">
        <li
          v-for="event in visibleEvents"
          :key="event.id"
          class="event-item"
          :class="`is-${eventTone(event.eventType)}`"
        >
          <span class="event-rail" aria-hidden="true"><span class="event-dot"></span></span>
          <article class="event-card">
            <div class="event-header">
              <div class="event-title-row">
                <span class="status-badge" :class="`is-${eventTone(event.eventType)}`">
                  {{ EVENT_TYPE_MAP[event.eventType]?.text ?? event.eventType }}
                </span>
                <span class="event-id">#{{ event.id }}</span>
              </div>
              <span class="event-time">{{ formatTime(event.createdAt) }}</span>
            </div>
            <p class="event-summary">{{ summarize(event) }}</p>
            <details class="event-payload">
              <summary class="event-payload-head">
                <span>payload 快照</span>
                <svg class="event-payload-arrow" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                  <path d="m6 9 6 6 6-6" />
                </svg>
              </summary>
              <pre class="json-pre">{{ prettyPayload(event.payload) }}</pre>
            </details>
          </article>
        </li>
      </ol>
    </div>
  </div>
</template>

<style scoped>
.replay-control {
  min-width: 0;
}

.replay-toolbar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px 16px;
  margin-bottom: 16px;
  padding: 12px 16px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-bg-surface);
}

.replay-actions {
  display: inline-flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.replay-progress-wrap {
  display: flex;
  align-items: center;
  flex: 1;
  min-width: 180px;
  gap: 10px;
}

.replay-progress-track {
  flex: 1;
  height: 6px;
  overflow: hidden;
  border-radius: var(--radius-pill);
  background: var(--color-bg-subtle);
}

.replay-progress-fill {
  height: 100%;
  border-radius: var(--radius-pill);
  background: var(--admin-accent);
  transition: width var(--dur-base) var(--ease-out);
}

.replay-progress-text {
  flex-shrink: 0;
  font-size: var(--text-sm);
  color: var(--color-text-2);
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.replay-body {
  min-height: 200px;
}

.event-list {
  list-style: none;
  margin: 0;
  padding: 0;
}

.event-item {
  display: flex;
  align-items: stretch;
  gap: 12px;
  min-width: 0;
}

.event-rail {
  position: relative;
  flex: 0 0 16px;
  width: 16px;
  display: flex;
  justify-content: center;
  padding-top: 18px;
}

.event-rail::after {
  content: '';
  position: absolute;
  top: 34px;
  bottom: -8px;
  left: 50%;
  width: 1px;
  background: var(--color-border);
  transform: translateX(-50%);
}

.event-item:last-child .event-rail::after {
  display: none;
}

.event-dot {
  position: relative;
  z-index: 1;
  width: 10px;
  height: 10px;
  border-radius: 50%;
  border: 2px solid var(--color-border-strong);
  background: var(--color-bg-surface);
}

.event-item.is-info .event-dot {
  border-color: var(--status-info-fg);
  background: var(--status-info-fg);
}

.event-item.is-success .event-dot {
  border-color: var(--status-success-fg);
  background: var(--status-success-fg);
}

.event-item.is-warning .event-dot {
  border-color: var(--status-warning-fg);
  background: var(--status-warning-fg);
}

.event-item.is-danger .event-dot {
  border-color: var(--status-danger-fg);
  background: var(--status-danger-fg);
}

.event-card {
  flex: 1;
  min-width: 0;
  margin-bottom: 12px;
  padding: 12px 14px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-bg-surface);
}

.event-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 6px 12px;
}

.event-title-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  min-width: 0;
}

.event-id {
  font-size: var(--text-xs);
  color: var(--color-text-3);
  font-variant-numeric: tabular-nums;
}

.event-time {
  font-size: var(--text-xs);
  color: var(--color-text-3);
  font-variant-numeric: tabular-nums;
}

.event-summary {
  margin: 8px 0 0;
  font-size: var(--text-base);
  line-height: 1.6;
  color: var(--color-text-2);
  overflow-wrap: anywhere;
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

.event-payload {
  margin-top: 10px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  background: var(--color-bg-subtle);
}

.event-payload-head {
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

.event-payload-head::-webkit-details-marker {
  display: none;
}

.event-payload-arrow {
  width: 16px;
  height: 16px;
  color: var(--color-text-3);
  transition: transform var(--dur-base) var(--ease-out);
}

.event-payload[open] .event-payload-arrow {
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
  max-width: 420px;
  margin: 6px 0 0;
  font-size: var(--text-base);
  line-height: 1.6;
  color: var(--color-text-3);
  overflow-wrap: anywhere;
}

@media (max-width: 767px) {
  .replay-toolbar {
    padding: 12px;
  }

  .replay-progress-wrap {
    flex-basis: 100%;
  }

  .event-item {
    gap: 8px;
  }

  .event-card {
    padding: 10px 12px;
  }

  .event-rail {
    flex-basis: 12px;
    width: 12px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .replay-progress-fill,
  .event-payload-arrow {
    transition: none;
  }
}
</style>
