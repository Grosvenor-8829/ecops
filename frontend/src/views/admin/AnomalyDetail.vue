<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { createAnomalyAgentTask, getAnomalyDetail } from '../../api/anomaly'
import type { AnomalyDetailVO } from '../../api/anomaly'

type TagType = 'primary' | 'success' | 'info' | 'warning' | 'danger'

const ANOMALY_TYPE_TEXT: Record<string, string> = {
  E1: 'E1 扣减失败',
  E2: 'E2 发货超时',
  E3: 'E3 物流停滞',
  E4: 'E4 地址异常',
  E5: 'E5 退款未回滚',
}

const ANOMALY_STATUS_MAP: Record<number, { text: string; type: TagType }> = {
  0: { text: '未处理', type: 'danger' },
  1: { text: '处理中', type: 'primary' },
  2: { text: '已解决', type: 'success' },
}

const ORDER_STATUS_MAP: Record<number, { text: string; type: TagType }> = {
  10: { text: '待支付', type: 'warning' },
  20: { text: '已支付待发货', type: 'primary' },
  30: { text: '已发货', type: 'info' },
  40: { text: '已完成', type: 'success' },
  50: { text: '已取消', type: 'info' },
  60: { text: '异常', type: 'danger' },
}

const TASK_STATUS_MAP: Record<string, { text: string; type: TagType }> = {
  RUNNING: { text: '执行中', type: 'primary' },
  SUCCESS: { text: '成功', type: 'success' },
  FAILED: { text: '失败', type: 'danger' },
  PENDING_MANUAL: { text: '待人工审批', type: 'warning' },
}

const route = useRoute()
const router = useRouter()

const anomalyId = computed(() => Number(route.params.id))
const detail = ref<AnomalyDetailVO | null>(null)
const loading = ref(false)
const creating = ref(false)

async function loadDetail() {
  const id = anomalyId.value
  if (!Number.isInteger(id) || id <= 0) {
    ElMessage.error('异常 ID 不合法')
    return
  }
  loading.value = true
  try {
    detail.value = await getAnomalyDetail(id)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载异常详情失败')
  } finally {
    loading.value = false
  }
}

async function handleCreateAgentTask() {
  const current = detail.value
  if (!current || current.status !== 0) {
    return
  }
  try {
    await ElMessageBox.confirm(
      `确认按异常类型 ${ANOMALY_TYPE_TEXT[current.anomalyType] ?? current.anomalyType} 发起 Agent 任务吗？`,
      '发起 Agent 任务',
      {
        type: 'warning',
        confirmButtonText: '确认发起',
        cancelButtonText: '取消',
      },
    )
  } catch {
    return
  }
  creating.value = true
  try {
    const taskId = await createAnomalyAgentTask(current.anomalyId)
    ElMessage.success(`Agent 任务已创建，任务ID：${taskId}`)
    await loadDetail()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '发起 Agent 任务失败')
  } finally {
    creating.value = false
  }
}

function goTimeline(taskId: number) {
  router.push({ path: '/admin/tasks/timeline', query: { taskId: String(taskId) } })
}

function goReplay(taskId: number) {
  router.push({ path: '/admin/replay', query: { taskId: String(taskId) } })
}

function goApprovals(taskId: number) {
  router.push({ path: '/admin/approvals', query: { taskId: String(taskId) } })
}

function formatTime(value: string | null) {
  return value ? value.replace('T', ' ').slice(0, 19) : '-'
}

function formatPrice(value: number | null) {
  return value === null || value === undefined ? '-' : `¥${Number(value).toFixed(2)}`
}

watch(
  () => route.params.id,
  () => {
    loadDetail()
  },
)

onMounted(loadDetail)
</script>

<template>
  <el-card v-loading="loading" shadow="never">
    <div class="toolbar">
      <el-button @click="router.back()">返回</el-button>
      <el-button
        type="primary"
        :disabled="!detail || detail.status !== 0"
        :loading="creating"
        @click="handleCreateAgentTask"
      >
        发起 Agent 任务
      </el-button>
      <span v-if="detail && detail.status !== 0" class="toolbar-tip">
        仅未处理异常可发起 Agent 任务
      </span>
    </div>

    <template v-if="detail">
      <el-descriptions :column="2" border>
        <el-descriptions-item label="异常ID">{{ detail.anomalyId }}</el-descriptions-item>
        <el-descriptions-item label="异常类型">
          {{ ANOMALY_TYPE_TEXT[detail.anomalyType] ?? detail.anomalyType }}
        </el-descriptions-item>
        <el-descriptions-item label="订单号">{{ detail.orderNo }}</el-descriptions-item>
        <el-descriptions-item label="处理状态">
          <el-tag :type="ANOMALY_STATUS_MAP[detail.status]?.type ?? 'info'" size="small">
            {{ ANOMALY_STATUS_MAP[detail.status]?.text ?? detail.status }}
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="检出时间">{{ formatTime(detail.detectTime) }}</el-descriptions-item>
        <el-descriptions-item label="更新时间">{{ formatTime(detail.updatedAt) }}</el-descriptions-item>
      </el-descriptions>

      <el-divider content-position="left">订单摘要</el-divider>
      <el-descriptions v-if="detail.order" :column="2" border>
        <el-descriptions-item label="订单ID">{{ detail.order.id }}</el-descriptions-item>
        <el-descriptions-item label="订单状态">
          <el-tag :type="ORDER_STATUS_MAP[detail.order.status]?.type ?? 'info'" size="small">
            {{ ORDER_STATUS_MAP[detail.order.status]?.text ?? detail.order.statusName }}
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="订单金额">
          {{ formatPrice(detail.order.totalAmount) }}
        </el-descriptions-item>
        <el-descriptions-item label="用户ID">{{ detail.order.userId ?? '-' }}</el-descriptions-item>
        <el-descriptions-item label="收货人">{{ detail.order.receiverName || '-' }}</el-descriptions-item>
        <el-descriptions-item label="收货电话">{{ detail.order.receiverPhone || '-' }}</el-descriptions-item>
        <el-descriptions-item label="收货地址" :span="2">
          {{ detail.order.receiverAddress || '-' }}
        </el-descriptions-item>
        <el-descriptions-item label="支付时间">
          {{ formatTime(detail.order.paidAt) }}
        </el-descriptions-item>
        <el-descriptions-item label="创建时间">
          {{ formatTime(detail.order.createdAt) }}
        </el-descriptions-item>
      </el-descriptions>
      <div v-else class="empty-tip">未找到对应订单</div>

      <el-divider content-position="left">关联 Agent 任务</el-divider>
      <el-table :data="detail.relatedTasks" stripe empty-text="暂无关联任务">
        <el-table-column type="expand">
          <template #default="{ row }">
            <div class="plan-panel">
              <div class="plan-title">最终方案 / 仲裁结果</div>
              <pre class="plan-pre">{{ row.resultPlan || '暂无方案内容' }}</pre>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="id" label="任务ID" width="90" />
        <el-table-column prop="anomalyType" label="异常类型" width="110" />
        <el-table-column label="状态" width="130">
          <template #default="{ row }">
            <el-tag :type="TASK_STATUS_MAP[row.status]?.type ?? 'info'" size="small">
              {{ TASK_STATUS_MAP[row.status]?.text ?? row.status }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="180">
          <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="230" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="goTimeline(row.id)">时间线</el-button>
            <el-button link type="primary" @click="goReplay(row.id)">回放</el-button>
            <el-button link type="primary" @click="goApprovals(row.id)">审批</el-button>
          </template>
        </el-table-column>
      </el-table>
    </template>
  </el-card>
</template>

<style scoped>
.toolbar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  margin-bottom: 16px;
}

.toolbar-tip {
  font-size: 13px;
  color: var(--color-text-3);
}

.empty-tip {
  padding: 8px 0;
  font-size: 13px;
  color: var(--color-text-3);
}

.plan-panel {
  padding: 8px 16px 12px 48px;
}

.plan-title {
  margin-bottom: 6px;
  font-size: 13px;
  font-weight: 600;
  color: var(--color-text-1);
}

.plan-pre {
  margin: 0;
  padding: 10px 12px;
  border-radius: 6px;
  background: var(--color-bg-subtle);
  font-size: 12px;
  line-height: 1.6;
  color: var(--color-text-1);
  white-space: pre-wrap;
  word-break: break-word;
}
</style>
