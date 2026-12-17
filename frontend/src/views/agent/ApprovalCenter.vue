<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { approveTask, listApprovals } from '../../api/approval'
import type { ApprovalResult, ApprovalVO } from '../../api/approval'

type TagType = 'primary' | 'success' | 'info' | 'warning' | 'danger'

const STATUS_OPTIONS = [
  { label: '待审批', value: 'PENDING' },
  { label: '已通过', value: 'APPROVED' },
  { label: '已拒绝', value: 'REJECTED' },
  { label: '执行中', value: 'EXECUTING' },
  { label: '执行成功', value: 'SUCCESS' },
  { label: '执行失败', value: 'FAILED' },
]

const STATUS_MAP: Record<string, { text: string; type: TagType }> = {
  PENDING: { text: '待审批', type: 'warning' },
  APPROVED: { text: '已通过', type: 'success' },
  REJECTED: { text: '已拒绝', type: 'danger' },
  EXECUTING: { text: '执行中', type: 'primary' },
  SUCCESS: { text: '执行成功', type: 'success' },
  FAILED: { text: '执行失败', type: 'danger' },
}

const ACTION_TYPE_TEXT: Record<string, string> = {
  LOCK_STOCK: '锁定库存',
  TRANSFER_STOCK: '调拨库存',
  REPLENISH_STOCK: '库存补货',
  ISSUE_COUPON: '发券补偿',
  REFUND_MONEY: '退款',
  CANCEL_ORDER: '取消订单',
  CHANGE_ADDRESS: '修改地址',
  BLOCK_ACTION: '风控阻断',
  RESEND: '重新发货',
  INTERCEPT: '物流拦截',
}

/** 审批中心仅显示需人工审批的库存/物流/资金类动作 */
const APPROVAL_ACTIONS = new Set([
  'LOCK_STOCK',
  'TRANSFER_STOCK',
  'REPLENISH_STOCK',
  'ISSUE_COUPON',
  'REFUND_MONEY',
  'CANCEL_ORDER',
  'BLOCK_ACTION',
  'RESEND',
  'INTERCEPT',
])

const route = useRoute()
const router = useRouter()

const approvals = ref<ApprovalVO[]>([])
const loading = ref(false)
const statusFilter = ref<string>('')

const taskIdFilter = computed<number | null>(() => {
  const raw = Number(route.query.taskId)
  return Number.isInteger(raw) && raw > 0 ? raw : null
})

const visibleApprovals = computed(() => {
  if (taskIdFilter.value === null) {
    return approvals.value
  }
  return approvals.value.filter((item) => item.taskId === taskIdFilter.value)
})

function clearTaskFilter() {
  router.replace({ path: '/admin/approvals' })
}

const dialogVisible = ref(false)
const current = ref<ApprovalVO | null>(null)
const deciding = ref(false)

const canDecide = computed(
  () => current.value?.status === 'PENDING' && !deciding.value,
)

async function loadApprovals() {
  loading.value = true
  try {
    const list = await listApprovals(statusFilter.value || undefined)
    approvals.value = list.filter((item) => APPROVAL_ACTIONS.has(item.actionType))
  } catch (error) {
    const message = error instanceof Error ? error.message : '加载审批列表失败'
    ElMessage.error(message)
  } finally {
    loading.value = false
  }
}

function handleFilterChange() {
  loadApprovals()
}

function openDetail(row: ApprovalVO) {
  current.value = row
  dialogVisible.value = true
}

async function handleDecision(result: ApprovalResult) {
  const approval = current.value
  if (!approval || !canDecide.value) {
    return
  }
  const label = result === 'APPROVED' ? '通过' : '拒绝'
  try {
    await ElMessageBox.confirm(`确认${label}该审批动作吗？`, '审批确认', {
      type: 'warning',
      confirmButtonText: `确认${label}`,
      cancelButtonText: '取消',
    })
  } catch {
    return
  }

  deciding.value = true
  try {
    const updated = await approveTask(approval.taskId, approval.actionId, result)
    ElMessage.success(updated.message || `审批已${label}`)
    dialogVisible.value = false
  } catch (error) {
    const message = error instanceof Error ? error.message : '审批失败'
    if (message === 'ILLEGAL_STATE_TRANSITION') {
      ElMessage.error('审批状态已变更，已刷新列表，请重新确认')
    } else {
      ElMessage.error(message)
    }
  } finally {
    deciding.value = false
    await loadApprovals()
  }
}

function formatTime(value: string | null) {
  return value ? value.replace('T', ' ').slice(0, 19) : '-'
}

onMounted(loadApprovals)
</script>

<template>
  <el-card shadow="never">
    <div class="filter-bar">
      <span class="filter-label">状态</span>
      <el-select
        v-model="statusFilter"
        clearable
        placeholder="全部"
        style="width: 180px"
        @change="handleFilterChange"
      >
        <el-option
          v-for="item in STATUS_OPTIONS"
          :key="item.value"
          :label="item.label"
          :value="item.value"
        />
      </el-select>
      <el-button @click="loadApprovals">刷新</el-button>
      <span v-if="taskIdFilter !== null" class="task-filter-tip">
        当前仅显示任务 #{{ taskIdFilter }} 的审批记录
        <el-button link type="primary" @click="clearTaskFilter">查看全部</el-button>
      </span>
    </div>

    <el-table v-loading="loading" :data="visibleApprovals" stripe style="width: 100%">
      <el-table-column prop="id" label="ID" width="80" />
      <el-table-column prop="taskId" label="任务ID" width="100" />
      <el-table-column label="订单号" min-width="190" show-overflow-tooltip>
        <template #default="{ row }">{{ row.orderNo || '-' }}</template>
      </el-table-column>
      <el-table-column label="动作类型" width="150">
        <template #default="{ row }">
          {{ ACTION_TYPE_TEXT[row.actionType] ?? row.actionType }}
        </template>
      </el-table-column>
      <el-table-column label="状态" width="120">
        <template #default="{ row }">
          <el-tag :type="STATUS_MAP[row.status]?.type ?? 'info'" size="small">
            {{ STATUS_MAP[row.status]?.text ?? row.status }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="创建时间" width="180">
        <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="110" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDetail(row)">
            {{ row.status === 'PENDING' ? '审批' : '查看' }}
          </el-button>
        </template>
      </el-table-column>
    </el-table>
  </el-card>

  <el-dialog v-model="dialogVisible" title="审批详情" width="min(560px, 92vw)">
    <template v-if="current">
      <div class="approval-summary">
        <div class="approval-summary-main">
          <span class="approval-action">
            {{ ACTION_TYPE_TEXT[current.actionType] ?? current.actionType }}
          </span>
          <span class="approval-order">订单号：{{ current.orderNo || '-' }}</span>
        </div>
        <el-tag :type="STATUS_MAP[current.status]?.type ?? 'info'" size="small">
          {{ STATUS_MAP[current.status]?.text ?? current.status }}
        </el-tag>
      </div>
      <el-descriptions :column="1" border>
        <el-descriptions-item label="审批ID">{{ current.id }}</el-descriptions-item>
        <el-descriptions-item label="动作ID">{{ current.actionId }}</el-descriptions-item>
        <el-descriptions-item label="任务ID">{{ current.taskId }}</el-descriptions-item>
        <el-descriptions-item label="创建时间">
          {{ formatTime(current.createdAt) }}
        </el-descriptions-item>
        <el-descriptions-item v-if="current.message" label="处理说明">
          {{ current.message }}
        </el-descriptions-item>
      </el-descriptions>
    </template>

    <template #footer>
      <div class="approval-actions">
        <el-button @click="dialogVisible = false">关闭</el-button>
        <div class="approval-decision">
          <el-button
            type="danger"
            plain
            :disabled="!canDecide"
            :loading="deciding"
            @click="handleDecision('REJECTED')"
          >
            拒绝
          </el-button>
          <el-button
            type="primary"
            :disabled="!canDecide"
            :loading="deciding"
            @click="handleDecision('APPROVED')"
          >
            通过
          </el-button>
        </div>
      </div>
    </template>
  </el-dialog>
</template>

<style scoped>
.filter-bar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px 12px;
  margin-bottom: 16px;
}

.filter-label {
  font-size: var(--text-sm);
  color: var(--color-text-3);
}

.task-filter-tip {
  font-size: var(--text-sm);
  color: var(--color-text-3);
}

.approval-summary {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px 12px;
  margin-bottom: 14px;
  padding: 12px 14px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  background: var(--color-bg-subtle);
}

.approval-summary-main {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.approval-action {
  font-size: var(--text-md);
  font-weight: 600;
  color: var(--color-text-1);
}

.approval-order {
  font-size: var(--text-sm);
  color: var(--color-text-2);
  font-variant-numeric: tabular-nums;
  overflow-wrap: anywhere;
}

.approval-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
}

.approval-decision {
  display: flex;
  gap: 8px;
}

@media (max-width: 600px) {
  .approval-actions .el-button,
  .approval-decision .el-button {
    min-height: 44px;
  }

  .approval-decision {
    flex: 1;
  }

  .approval-decision .el-button {
    flex: 1;
  }
}
</style>
