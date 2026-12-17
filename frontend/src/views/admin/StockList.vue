<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { adjustStock, pageStockFlows, pageStocks } from '../../api/stock'
import type { StockFlowVO, StockQuery, StockVO } from '../../api/stock'

const route = useRoute()

const BIZ_TYPE_TEXT: Record<string, string> = {
  LOCK: '预占',
  DEDUCT: '扣减',
  RELEASE: '释放',
  ADJUST: '人工调整',
  TRANSFER_ADJUST: '调拨/补入调整',
}

const initialLowStock =
  route.query.lowStock === 'true' ? 'true' : route.query.lowStock === 'false' ? 'false' : ''

const skuIdFilter = ref<number | undefined>(undefined)
const lowStockFilter = ref(initialLowStock)
const threshold = ref(10)
const records = ref<StockVO[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const loading = ref(false)

const adjustDialogVisible = ref(false)
const adjusting = ref(false)
const adjustTarget = ref<StockVO | null>(null)
const adjustForm = reactive({
  delta: 0,
  reason: '',
})

const flowDialogVisible = ref(false)
const flowLoading = ref(false)
const flowStock = ref<StockVO | null>(null)
const flowRecords = ref<StockFlowVO[]>([])
const flowTotal = ref(0)
const flowPageNum = ref(1)
const flowPageSize = ref(10)

async function loadStocks() {
  loading.value = true
  try {
    const params: StockQuery = {
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      threshold: threshold.value,
    }
    if (skuIdFilter.value !== undefined) {
      params.skuId = skuIdFilter.value
    }
    if (lowStockFilter.value !== '') {
      params.lowStock = lowStockFilter.value === 'true'
    }
    const result = await pageStocks(params)
    records.value = result.records
    total.value = result.total
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载库存列表失败')
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  pageNum.value = 1
  loadStocks()
}

function resetFilters() {
  skuIdFilter.value = undefined
  lowStockFilter.value = ''
  threshold.value = 10
  pageNum.value = 1
  loadStocks()
}

function handlePageChange(page: number) {
  pageNum.value = page
  loadStocks()
}

function handleSizeChange(size: number) {
  pageSize.value = size
  pageNum.value = 1
  loadStocks()
}

function openAdjust(row: StockVO) {
  adjustTarget.value = row
  adjustForm.delta = 0
  adjustForm.reason = ''
  adjustDialogVisible.value = true
}

async function submitAdjust() {
  const target = adjustTarget.value
  if (!target) {
    return
  }
  if (!adjustForm.delta || adjustForm.delta === 0) {
    ElMessage.warning('调整数量不能为 0')
    return
  }
  const reason = adjustForm.reason.trim()
  if (!reason) {
    ElMessage.warning('请输入调整原因')
    return
  }
  adjusting.value = true
  try {
    const updated = await adjustStock({
      skuId: target.skuId,
      delta: adjustForm.delta,
      reason,
    })
    ElMessage.success(`库存调整成功，当前可用库存：${updated.availableQty}`)
    adjustDialogVisible.value = false
    await loadStocks()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '库存调整失败')
  } finally {
    adjusting.value = false
  }
}

async function loadFlows() {
  const stock = flowStock.value
  if (!stock) {
    return
  }
  flowLoading.value = true
  try {
    const result = await pageStockFlows(stock.skuId, {
      pageNum: flowPageNum.value,
      pageSize: flowPageSize.value,
    })
    flowRecords.value = result.records
    flowTotal.value = result.total
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载库存流水失败')
  } finally {
    flowLoading.value = false
  }
}

function openFlows(row: StockVO) {
  flowStock.value = row
  flowRecords.value = []
  flowTotal.value = 0
  flowPageNum.value = 1
  flowPageSize.value = 10
  flowDialogVisible.value = true
  loadFlows()
}

function handleFlowPageChange(page: number) {
  flowPageNum.value = page
  loadFlows()
}

function handleFlowSizeChange(size: number) {
  flowPageSize.value = size
  flowPageNum.value = 1
  loadFlows()
}

function formatDelta(value: number) {
  return value > 0 ? `+${value}` : String(value)
}

function formatTime(value: string) {
  return value ? value.replace('T', ' ').slice(0, 19) : '-'
}

onMounted(loadStocks)
</script>

<template>
  <el-card shadow="never">
    <div class="filter-bar">
      <span class="filter-label">SKU ID</span>
      <el-input-number
        v-model="skuIdFilter"
        :min="1"
        :controls="false"
        placeholder="SKU ID"
        style="width: 130px"
        @keyup.enter="handleSearch"
      />
      <span class="filter-label">低库存</span>
      <el-select v-model="lowStockFilter" style="width: 130px" @change="handleSearch">
        <el-option label="全部" value="" />
        <el-option label="仅预警" value="true" />
        <el-option label="非预警" value="false" />
      </el-select>
      <span class="filter-label">阈值</span>
      <el-input-number
        v-model="threshold"
        :min="0"
        :controls="false"
        style="width: 100px"
        @change="handleSearch"
      />
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button @click="resetFilters">重置</el-button>
    </div>

    <el-table v-loading="loading" :data="records" stripe style="width: 100%">
      <el-table-column prop="skuId" label="SKU ID" width="95" />
      <el-table-column prop="skuCode" label="SKU 编码" width="115" />
      <el-table-column prop="skuName" label="SKU 名称" min-width="180" show-overflow-tooltip />
      <el-table-column prop="specName" label="规格" width="90" />
      <el-table-column prop="spuName" label="所属商品" min-width="130" show-overflow-tooltip />
      <el-table-column label="可用库存" width="105">
        <template #default="{ row }">
          <span :class="{ 'low-qty': row.lowStock }">{{ row.availableQty }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="lockedQty" label="预占库存" width="100" />
      <el-table-column prop="version" label="版本" width="75" />
      <el-table-column label="预警" width="85">
        <template #default="{ row }">
          <el-tag :type="row.lowStock ? 'danger' : 'success'" size="small">
            {{ row.lowStock ? '低库存' : '正常' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="更新时间" width="170">
        <template #default="{ row }">{{ formatTime(row.updatedAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="160" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openAdjust(row)">调整库存</el-button>
          <el-button link type="primary" @click="openFlows(row)">流水</el-button>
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

  <el-dialog v-model="adjustDialogVisible" title="调整库存" width="min(500px, 92vw)">
    <template v-if="adjustTarget">
      <el-descriptions :column="1" border class="adjust-info">
        <el-descriptions-item label="SKU">
          {{ adjustTarget.skuCode }} {{ adjustTarget.skuName }}
        </el-descriptions-item>
        <el-descriptions-item label="当前可用库存">
          {{ adjustTarget.availableQty }}
        </el-descriptions-item>
        <el-descriptions-item label="当前预占库存">
          {{ adjustTarget.lockedQty }}
        </el-descriptions-item>
      </el-descriptions>
      <el-form label-width="90px">
        <el-form-item label="调整数量" required>
          <el-input-number
            v-model="adjustForm.delta"
            :step="1"
            :precision="0"
            style="width: 100%"
          />
          <div class="form-tip">正数增加库存，负数减少库存</div>
        </el-form-item>
        <el-form-item label="调整原因" required>
          <el-input
            v-model="adjustForm.reason"
            type="textarea"
            :rows="3"
            maxlength="200"
            show-word-limit
            placeholder="请输入调整原因"
          />
        </el-form-item>
      </el-form>
    </template>
    <template #footer>
      <el-button @click="adjustDialogVisible = false">取消</el-button>
      <el-button type="primary" :loading="adjusting" @click="submitAdjust">确认调整</el-button>
    </template>
  </el-dialog>

  <el-dialog
    v-model="flowDialogVisible"
    :title="`库存流水 - ${flowStock?.skuCode ?? ''} ${flowStock?.skuName ?? ''}`"
    width="min(860px, 94vw)"
  >
    <el-table v-loading="flowLoading" :data="flowRecords" stripe style="width: 100%">
      <el-table-column prop="id" label="ID" width="70" />
      <el-table-column label="业务类型" width="130">
        <template #default="{ row }">
          {{ BIZ_TYPE_TEXT[row.bizType] ?? row.bizType }}
        </template>
      </el-table-column>
      <el-table-column label="变更数量" width="100">
        <template #default="{ row }">
          <span :class="row.changeQty >= 0 ? 'qty-up' : 'qty-down'">
            {{ formatDelta(row.changeQty) }}
          </span>
        </template>
      </el-table-column>
      <el-table-column prop="beforeQty" label="变更前" width="90" />
      <el-table-column prop="afterQty" label="变更后" width="90" />
      <el-table-column prop="orderNo" label="订单号/来源" min-width="150" show-overflow-tooltip />
      <el-table-column label="发生时间" width="170">
        <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
      </el-table-column>
    </el-table>
    <div class="pagination-bar">
      <el-pagination
        :current-page="flowPageNum"
        :page-size="flowPageSize"
        :page-sizes="[10, 20, 50]"
        :total="flowTotal"
        layout="total, sizes, prev, pager, next"
        @current-change="handleFlowPageChange"
        @size-change="handleFlowSizeChange"
      />
    </div>
    <template #footer>
      <el-button @click="flowDialogVisible = false">关闭</el-button>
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

.filter-label {
  font-size: 14px;
  color: var(--color-text-2);
}

.pagination-bar {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

.low-qty {
  color: var(--status-danger-fg);
  font-weight: 600;
}

.qty-up {
  color: var(--status-success-fg);
}

.qty-down {
  color: var(--status-danger-fg);
}

.adjust-info {
  margin-bottom: 16px;
}

.form-tip {
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.4;
  color: var(--color-text-3);
}
</style>
