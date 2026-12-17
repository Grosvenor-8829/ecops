<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { createOperationDiagnosis, pageAgentTasks } from '../../api/agent'
import type { AgentTaskVO } from '../../api/agent'

type TagType = 'primary' | 'success' | 'info' | 'warning' | 'danger'

const STATUS_OPTIONS = [
  { label: '执行中', value: 'RUNNING' },
  { label: '成功', value: 'SUCCESS' },
  { label: '失败', value: 'FAILED' },
  { label: '待人工审批', value: 'PENDING_MANUAL' },
]

const TASK_STATUS_MAP: Record<string, { text: string; type: TagType }> = {
  RUNNING: { text: '执行中', type: 'primary' },
  SUCCESS: { text: '成功', type: 'success' },
  FAILED: { text: '失败', type: 'danger' },
  PENDING_MANUAL: { text: '待人工审批', type: 'warning' },
}

const ANOMALY_TYPE_TEXT: Record<string, string> = {
  E1: 'E1 扣减失败',
  E2: 'E2 发货超时',
  E3: 'E3 物流停滞',
  E4: 'E4 地址异常',
  E5: 'E5 退款未回滚',
  T5: 'T5 运营诊断',
}

const router = useRouter()

const statusFilter = ref('')
const orderNo = ref('')
const pageNum = ref(1)
const pageSize = ref(10)
const total = ref(0)
const records = ref<AgentTaskVO[]>([])
const loading = ref(false)

const diagnosisDialogVisible = ref(false)
const submitting = ref(false)
const diagnosisForm = reactive({
  goal: '',
  scope: '',
})

async function loadTasks() {
  loading.value = true
  try {
    const result = await pageAgentTasks({
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      status: statusFilter.value || undefined,
      orderNo: orderNo.value.trim() || undefined,
    })
    records.value = result.records
    total.value = result.total
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载 Agent 任务失败')
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  pageNum.value = 1
  loadTasks()
}

function resetFilters() {
  statusFilter.value = ''
  orderNo.value = ''
  pageNum.value = 1
  loadTasks()
}

function handlePageChange(page: number) {
  pageNum.value = page
  loadTasks()
}

function handleSizeChange(size: number) {
  pageSize.value = size
  pageNum.value = 1
  loadTasks()
}

function openDiagnosisDialog() {
  diagnosisForm.goal = ''
  diagnosisForm.scope = ''
  diagnosisDialogVisible.value = true
}

async function submitDiagnosis() {
  const goal = diagnosisForm.goal.trim()
  if (!goal) {
    ElMessage.warning('请输入运营诊断目标')
    return
  }
  const scope = diagnosisForm.scope.trim()
  submitting.value = true
  try {
    const taskId = await createOperationDiagnosis({
      goal,
      scope: scope || undefined,
    })
    ElMessage.success(`运营诊断任务已创建，taskId=${taskId}`)
    diagnosisDialogVisible.value = false
    await loadTasks()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '创建运营诊断任务失败')
  } finally {
    submitting.value = false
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

function goProducts() {
  router.push('/admin/products')
}

function goStocks() {
  router.push('/admin/stocks')
}

function formatTime(value: string | null) {
  return value ? value.replace('T', ' ').slice(0, 19) : '-'
}

onMounted(loadTasks)
</script>

<template>
  <el-card shadow="never">
    <div class="filter-bar">
      <el-input
        v-model="orderNo"
        placeholder="订单号（运营诊断为 OPERATION）"
        clearable
        style="width: 240px"
        @keyup.enter="handleSearch"
        @clear="handleSearch"
      />
      <el-select v-model="statusFilter" clearable placeholder="全部状态" style="width: 150px" @change="handleSearch">
        <el-option
          v-for="item in STATUS_OPTIONS"
          :key="item.value"
          :label="item.label"
          :value="item.value"
        />
      </el-select>
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button @click="resetFilters">重置</el-button>
      <el-button type="primary" @click="openDiagnosisDialog">新建运营诊断</el-button>
    </div>

    <el-table v-loading="loading" :data="records" stripe style="width: 100%">
      <el-table-column type="expand">
        <template #default="{ row }">
          <div class="plan-panel">
            <div class="plan-header">
              <span class="plan-title">最终方案 / 仲裁结果</span>
              <el-tag v-if="row.anomalyType === 'T5'" type="info" size="small">
                ProductOps 只读建议
              </el-tag>
            </div>
            <pre class="plan-pre">{{ row.resultPlan || '暂无方案内容' }}</pre>
            <p v-if="row.anomalyType === 'T5'" class="readonly-tip">
              ProductOps 建议仅供运营参考，不进入审批执行；如需执行请转后台操作：
              <el-button link type="primary" @click="goProducts">商品管理</el-button>
              <el-button link type="primary" @click="goStocks">库存管理</el-button>
            </p>
          </div>
        </template>
      </el-table-column>
      <el-table-column prop="id" label="任务ID" width="90" />
      <el-table-column prop="orderNo" label="订单号" min-width="190" show-overflow-tooltip />
      <el-table-column label="异常类型" width="150">
        <template #default="{ row }">
          {{ ANOMALY_TYPE_TEXT[row.anomalyType] ?? row.anomalyType }}
        </template>
      </el-table-column>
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
      <el-table-column label="操作" width="250" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="goTimeline(row.id)">时间线</el-button>
          <el-button
            v-if="row.anomalyType !== 'T5'"
            link
            type="primary"
            @click="goReplay(row.id)"
          >
            回放
          </el-button>
          <el-tooltip
            v-else
            content="运营诊断任务不产生审批回放快照，请查看时间线"
            placement="top"
          >
            <span>
              <el-button link type="info" disabled>无回放</el-button>
            </span>
          </el-tooltip>
          <el-button
            v-if="row.anomalyType !== 'T5'"
            link
            type="primary"
            @click="goApprovals(row.id)"
          >
            审批
          </el-button>
          <el-button
            v-if="row.anomalyType === 'T5'"
            link
            type="info"
            disabled
          >
            无需审批
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="pagination-bar">
      <el-pagination
        :current-page="pageNum"
        :page-size="pageSize"
        :page-sizes="[10, 20, 50]"
        :total="total"
        layout="total, sizes, prev, pager, next, jumper"
        @current-change="handlePageChange"
        @size-change="handleSizeChange"
      />
    </div>
  </el-card>

  <el-dialog v-model="diagnosisDialogVisible" title="新建运营诊断（T5）" width="min(520px, 92vw)">
    <el-form label-width="90px">
      <el-form-item label="运营目标" required>
        <el-input
          v-model="diagnosisForm.goal"
          maxlength="200"
          show-word-limit
          placeholder="如：提升数码品类销量"
        />
      </el-form-item>
      <el-form-item label="诊断范围">
        <el-input
          v-model="diagnosisForm.scope"
          maxlength="100"
          show-word-limit
          placeholder="如：数码影音；留空表示全店"
        />
      </el-form-item>
    </el-form>
    <p class="diagnosis-tip">
      运营诊断由 ProductOpsAgent 输出只读建议/草稿，不写订单、库存、优惠券，不进入审批。
    </p>
    <template #footer>
      <el-button @click="diagnosisDialogVisible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="submitDiagnosis">
        开始诊断
      </el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.filter-bar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  margin-bottom: 16px;
}

.pagination-bar {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

.plan-panel {
  padding: 8px 16px 12px 48px;
}

.plan-header {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 6px;
}

.plan-title {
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

.readonly-tip {
  margin: 8px 0 0;
  font-size: 12px;
  color: var(--color-text-3);
}

.diagnosis-tip {
  margin: 0 0 8px 90px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--color-text-3);
}
</style>
