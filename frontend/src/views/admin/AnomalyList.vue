<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { pageAnomalies } from '../../api/anomaly'
import type { AnomalyVO } from '../../api/anomaly'

const router = useRouter()

/** E1~E5 异常类型展示文案 */
const ANOMALY_TYPE_TEXT: Record<string, string> = {
  E1: 'E1 扣减失败',
  E2: 'E2 发货超时',
  E3: 'E3 物流停滞',
  E4: 'E4 地址异常',
  E5: 'E5 退款未回滚',
}

/** 状态展示文案与标签颜色 */
const STATUS_MAP: Record<number, { text: string; type: 'danger' | 'primary' | 'success' }> = {
  0: { text: '未处理', type: 'danger' },
  1: { text: '处理中', type: 'primary' },
  2: { text: '已解决', type: 'success' },
}

/** -1 表示不过滤 */
const ALL_STATUS = -1

const records = ref<AnomalyVO[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const statusFilter = ref<number>(ALL_STATUS)
const loading = ref(false)

async function loadAnomalies() {
  loading.value = true
  try {
    const result = await pageAnomalies({
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      status: statusFilter.value === ALL_STATUS ? undefined : statusFilter.value,
    })
    records.value = result.records
    total.value = result.total
  } catch (error) {
    const message = error instanceof Error ? error.message : '加载异常列表失败'
    ElMessage.error(message)
  } finally {
    loading.value = false
  }
}

function handleFilterChange() {
  pageNum.value = 1
  loadAnomalies()
}

function handlePageChange(page: number) {
  pageNum.value = page
  loadAnomalies()
}

function handleSizeChange(size: number) {
  pageSize.value = size
  pageNum.value = 1
  loadAnomalies()
}

function formatTime(value: string | null) {
  return value ? value.replace('T', ' ').slice(0, 19) : '-'
}

function goDetail(anomalyId: number) {
  router.push(`/admin/anomalies/${anomalyId}`)
}

onMounted(loadAnomalies)
</script>

<template>
  <el-card shadow="never">
    <div class="filter-bar">
      <span class="filter-label">状态</span>
      <el-select v-model="statusFilter" style="width: 160px" @change="handleFilterChange">
        <el-option label="全部" :value="ALL_STATUS" />
        <el-option label="未处理" :value="0" />
        <el-option label="处理中" :value="1" />
        <el-option label="已解决" :value="2" />
      </el-select>
    </div>

    <el-table v-loading="loading" :data="records" stripe style="width: 100%">
      <el-table-column prop="anomalyId" label="ID" width="80" />
      <el-table-column prop="orderNo" label="订单号" min-width="210" show-overflow-tooltip />
      <el-table-column label="异常类型" width="160">
        <template #default="{ row }">
          {{ ANOMALY_TYPE_TEXT[row.anomalyType] ?? row.anomalyType }}
        </template>
      </el-table-column>
      <el-table-column label="检出时间" width="180">
        <template #default="{ row }">{{ formatTime(row.detectTime) }}</template>
      </el-table-column>
      <el-table-column label="状态" width="110">
        <template #default="{ row }">
          <el-tag :type="STATUS_MAP[row.status]?.type ?? 'info'" size="small">
            {{ STATUS_MAP[row.status]?.text ?? row.status }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="110" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="goDetail(row.anomalyId)">详情</el-button>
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
</template>

<style scoped>
.filter-bar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 16px;
}

.filter-label {
  font-size: 14px;
  color: var(--color-text-2);
}

.pagination-bar {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
</style>
