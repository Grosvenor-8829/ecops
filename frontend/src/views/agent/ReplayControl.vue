<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { listReplayEvents } from '../../api/replay'
import type { ReplayEventVO } from '../../api/replay'

type TagType = 'primary' | 'success' | 'info' | 'warning' | 'danger'

const props = defineProps<{ taskId?: number }>()

const PLAY_INTERVAL_MS = 1000
const LOAD_DEBOUNCE_MS = 400

const EVENT_TYPE_MAP: Record<string, { text: string; type: TagType }> = {
  APPROVAL_PENDING: { text: '待审批', type: 'warning' },
  APPROVAL_APPROVED: { text: '审批通过', type: 'primary' },
  APPROVAL_REJECTED: { text: '审批拒绝', type: 'danger' },
  APPROVAL_EXECUTING: { text: '开始执行', type: 'warning' },
  APPROVAL_SUCCESS: { text: '执行成功', type: 'success' },
  APPROVAL_FAILED: { text: '执行失败（已回滚）', type: 'danger' },
  ERROR: { text: '异常', type: 'danger' },
}

const events = ref<ReplayEventVO[]>([])
const currentIndex = ref(0)
const loading = ref(false)
const playing = ref(false)

const visibleEvents = computed(() => events.value.slice(0, currentIndex.value))
const atEnd = computed(() => currentIndex.value >= events.value.length)

const emptyText = computed(() => {
  if (!props.taskId || props.taskId <= 0) {
    return '请输入任务 ID'
  }
  return '该任务暂无回放事件（仅产生审批动作的异常任务有回放快照）'
})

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
    <div class="replay-bar">
      <el-button :disabled="!events.length" @click="reset">重置</el-button>
      <el-button :disabled="!events.length || atEnd" @click="stepForward">单步</el-button>
      <el-button
        type="primary"
        :disabled="!events.length || atEnd"
        @click="togglePlay"
      >
        {{ playing ? '暂停' : '播放' }}
      </el-button>
      <span class="replay-progress">进度 {{ currentIndex }} / {{ events.length }}</span>
    </div>

    <div v-loading="loading" class="replay-body">
      <el-empty v-if="!loading && !events.length" :description="emptyText" />
      <el-empty
        v-else-if="!loading && currentIndex === 0"
        description="点击「播放」或「单步」开始回放"
      />
      <el-timeline v-else>
        <el-timeline-item
          v-for="(event, index) in visibleEvents"
          :key="event.id"
          :timestamp="formatTime(event.createdAt)"
          :type="EVENT_TYPE_MAP[event.eventType]?.type ?? 'info'"
          placement="top"
        >
          <el-card shadow="never" class="event-card">
            <div class="event-header">
              <span class="event-type">
                {{ EVENT_TYPE_MAP[event.eventType]?.text ?? event.eventType }}
              </span>
              <el-tag
                :type="EVENT_TYPE_MAP[event.eventType]?.type ?? 'info'"
                size="small"
              >
                #{{ event.id }}
              </el-tag>
              <span class="event-summary">{{ summarize(event) }}</span>
            </div>
            <el-collapse class="event-payload">
              <el-collapse-item title="payload 快照" :name="String(index)">
                <pre class="json-pre">{{ prettyPayload(event.payload) }}</pre>
              </el-collapse-item>
            </el-collapse>
          </el-card>
        </el-timeline-item>
      </el-timeline>
    </div>
  </div>
</template>

<style scoped>
.replay-bar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 20px;
}

.replay-progress {
  margin-left: 8px;
  font-size: 13px;
  color: #606266;
}

.replay-body {
  min-height: 200px;
}

.event-card {
  max-width: 900px;
}

.event-header {
  display: flex;
  align-items: center;
  gap: 10px;
}

.event-type {
  font-size: 15px;
  font-weight: 600;
  color: #303133;
}

.event-summary {
  max-width: 55%;
  margin-left: auto;
  font-size: 13px;
  color: #909399;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.event-payload {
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
</style>
