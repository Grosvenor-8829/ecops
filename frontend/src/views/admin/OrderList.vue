<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  cancelAdminOrder,
  getAdminOrderDetail,
  pageAdminOrders,
  shipAdminOrder,
  simulateDeductFailAdminOrder,
} from '../../api/order'
import type { OrderDetailVO, OrderVO } from '../../api/order'
import { useAuthStore } from '../../stores/auth'

type TagType = 'primary' | 'success' | 'info' | 'warning' | 'danger'

/** -1 表示不过滤 */
const ALL_STATUS = -1

const ORDER_STATUS_OPTIONS = [
  { label: '待支付', value: 10 },
  { label: '已支付待发货', value: 20 },
  { label: '已发货', value: 30 },
  { label: '已完成', value: 40 },
  { label: '已取消', value: 50 },
  { label: '异常', value: 60 },
]

const ORDER_STATUS_MAP: Record<number, { text: string; type: TagType }> = {
  10: { text: '待支付', type: 'warning' },
  20: { text: '已支付待发货', type: 'primary' },
  30: { text: '已发货', type: 'info' },
  40: { text: '已完成', type: 'success' },
  50: { text: '已取消', type: 'info' },
  60: { text: '异常', type: 'danger' },
}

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

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()

const initialRawStatus = Number(route.query.status)
const initialStatus = ORDER_STATUS_OPTIONS.some((item) => item.value === initialRawStatus)
  ? initialRawStatus
  : ALL_STATUS

const orderNo = ref('')
const statusFilter = ref<number>(initialStatus)
const pageNum = ref(1)
const pageSize = ref(10)
const total = ref(0)
const records = ref<OrderVO[]>([])
const loading = ref(false)

const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref<OrderDetailVO | null>(null)
const actionLoadingId = ref<number | null>(null)

async function loadOrders() {
  loading.value = true
  try {
    const result = await pageAdminOrders({
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      status: statusFilter.value === ALL_STATUS ? undefined : statusFilter.value,
      orderNo: orderNo.value.trim() || undefined,
    })
    records.value = result.records
    total.value = result.total
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载订单列表失败')
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  pageNum.value = 1
  loadOrders()
}

function resetFilters() {
  orderNo.value = ''
  statusFilter.value = ALL_STATUS
  pageNum.value = 1
  loadOrders()
}

function handlePageChange(page: number) {
  pageNum.value = page
  loadOrders()
}

function handleSizeChange(size: number) {
  pageSize.value = size
  pageNum.value = 1
  loadOrders()
}

async function loadDetail(id: number) {
  detailLoading.value = true
  try {
    detail.value = await getAdminOrderDetail(id)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载订单详情失败')
  } finally {
    detailLoading.value = false
  }
}

function openDetail(row: OrderVO) {
  detail.value = null
  detailVisible.value = true
  loadDetail(row.id)
}

function refreshDetailIfOpen(id: number) {
  if (detailVisible.value && detail.value?.id === id) {
    loadDetail(id)
  }
}

async function handleShip(row: OrderVO) {
  try {
    await ElMessageBox.confirm(
      `确认对订单「${row.orderNo}」执行发货吗？`,
      '发货确认',
      {
        type: 'warning',
        confirmButtonText: '确认发货',
        cancelButtonText: '取消',
      },
    )
  } catch {
    return
  }
  actionLoadingId.value = row.id
  try {
    await shipAdminOrder(row.id)
    ElMessage.success('订单已发货')
    await loadOrders()
    refreshDetailIfOpen(row.id)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '发货失败')
  } finally {
    actionLoadingId.value = null
  }
}

async function handleCancel(row: OrderVO) {
  try {
    await ElMessageBox.confirm(
      `确认取消订单「${row.orderNo}」吗？存在预占库存时会释放并写入 RELEASE 流水。`,
      '取消订单确认',
      {
        type: 'warning',
        confirmButtonText: '确认取消',
        cancelButtonText: '返回',
      },
    )
  } catch {
    return
  }
  actionLoadingId.value = row.id
  try {
    await cancelAdminOrder(row.id)
    ElMessage.success('订单已取消')
    await loadOrders()
    refreshDetailIfOpen(row.id)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '取消订单失败')
  } finally {
    actionLoadingId.value = null
  }
}

function goAnomaly(anomalyId: number) {
  detailVisible.value = false
  router.push(`/admin/anomalies/${anomalyId}`)
}

async function handleSimulateDeductFail(row: OrderVO) {
  try {
    await ElMessageBox.confirm(
      `确认对订单「${row.orderNo}」模拟“支付成功但库存扣减失败”并触发 E1 吗？`,
      '模拟扣减失败确认',
      {
        type: 'warning',
        confirmButtonText: '确认模拟',
        cancelButtonText: '取消',
      },
    )
  } catch {
    return
  }
  actionLoadingId.value = row.id
  try {
    const updated = await simulateDeductFailAdminOrder(row.id)
    detail.value = updated
    ElMessage.success('已模拟库存扣减失败并生成 E1 异常')
    await loadOrders()
    refreshDetailIfOpen(row.id)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '模拟扣减失败操作失败')
  } finally {
    actionLoadingId.value = null
  }
}

function formatTime(value: string | null) {
  return value ? value.replace('T', ' ').slice(0, 19) : '-'
}

function formatPrice(value: number | null) {
  return value === null || value === undefined ? '-' : `¥${Number(value).toFixed(2)}`
}

onMounted(loadOrders)
</script>

<template>
  <el-card shadow="never">
    <div class="filter-bar">
      <el-input
        v-model="orderNo"
        placeholder="订单号"
        clearable
        style="width: 220px"
        @keyup.enter="handleSearch"
        @clear="handleSearch"
      />
      <el-select v-model="statusFilter" style="width: 160px" @change="handleSearch">
        <el-option label="全部状态" :value="ALL_STATUS" />
        <el-option
          v-for="item in ORDER_STATUS_OPTIONS"
          :key="item.value"
          :label="item.label"
          :value="item.value"
        />
      </el-select>
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button @click="resetFilters">重置</el-button>
      <el-button @click="loadOrders">刷新</el-button>
    </div>

    <el-table v-loading="loading" :data="records" stripe style="width: 100%">
      <el-table-column prop="id" label="ID" width="70" />
      <el-table-column prop="orderNo" label="订单号" min-width="190" show-overflow-tooltip />
      <el-table-column prop="userId" label="用户ID" width="85" />
      <el-table-column label="订单金额" width="110">
        <template #default="{ row }">{{ formatPrice(row.totalAmount) }}</template>
      </el-table-column>
      <el-table-column label="状态" width="125">
        <template #default="{ row }">
          <el-tag :type="ORDER_STATUS_MAP[row.status]?.type ?? 'info'" size="small">
            {{ ORDER_STATUS_MAP[row.status]?.text ?? row.statusName }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="receiverName" label="收货人" width="90" />
      <el-table-column prop="receiverPhone" label="收货电话" width="130" />
      <el-table-column label="支付时间" width="170">
        <template #default="{ row }">{{ formatTime(row.paidAt) }}</template>
      </el-table-column>
      <el-table-column label="创建时间" width="170">
        <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="200" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDetail(row)">详情</el-button>
          <el-button
            v-if="row.status === 20"
            link
            type="success"
            :loading="actionLoadingId === row.id"
            @click="handleShip(row)"
          >
            发货
          </el-button>
          <el-button
            v-if="row.status === 10 || row.status === 20"
            link
            type="danger"
            :loading="actionLoadingId === row.id"
            @click="handleCancel(row)"
          >
            取消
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

  <el-dialog v-model="detailVisible" title="订单详情" width="min(880px, 94vw)">
    <div v-loading="detailLoading" class="detail-body">
      <template v-if="detail">
        <el-descriptions :column="2" border>
          <el-descriptions-item label="订单ID">{{ detail.id }}</el-descriptions-item>
          <el-descriptions-item label="订单号">{{ detail.orderNo }}</el-descriptions-item>
          <el-descriptions-item label="状态">
            <el-tag :type="ORDER_STATUS_MAP[detail.status]?.type ?? 'info'" size="small">
              {{ ORDER_STATUS_MAP[detail.status]?.text ?? detail.statusName }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="订单金额">
            {{ formatPrice(detail.totalAmount) }}
          </el-descriptions-item>
          <el-descriptions-item label="用户ID">{{ detail.userId ?? '-' }}</el-descriptions-item>
          <el-descriptions-item label="支付时间">{{ formatTime(detail.paidAt) }}</el-descriptions-item>
          <el-descriptions-item label="收货人">{{ detail.receiverName || '-' }}</el-descriptions-item>
          <el-descriptions-item label="收货电话">{{ detail.receiverPhone || '-' }}</el-descriptions-item>
          <el-descriptions-item label="收货地址" :span="2">
            {{ detail.receiverAddress || '-' }}
          </el-descriptions-item>
          <el-descriptions-item label="创建时间">
            {{ formatTime(detail.createdAt) }}
          </el-descriptions-item>
          <el-descriptions-item label="更新时间">
            {{ formatTime(detail.updatedAt) }}
          </el-descriptions-item>
        </el-descriptions>

        <el-divider content-position="left">订单明细</el-divider>
        <el-table :data="detail.items" size="small" stripe>
          <el-table-column prop="skuId" label="SKU ID" width="90" />
          <el-table-column prop="skuCode" label="SKU 编码" width="120" />
          <el-table-column prop="skuName" label="SKU 名称" min-width="170" />
          <el-table-column prop="specName" label="规格" width="90" />
          <el-table-column prop="quantity" label="数量" width="70" />
          <el-table-column label="单价" width="95">
            <template #default="{ row }">{{ formatPrice(row.price) }}</template>
          </el-table-column>
          <el-table-column label="小计" width="100">
            <template #default="{ row }">{{ formatPrice(row.totalPrice) }}</template>
          </el-table-column>
        </el-table>

        <el-divider content-position="left">支付流水</el-divider>
        <el-table :data="detail.payments" size="small" stripe empty-text="暂无支付流水">
          <el-table-column prop="payNo" label="支付流水号" min-width="180" />
          <el-table-column prop="status" label="状态" width="100" />
          <el-table-column label="金额" width="100">
            <template #default="{ row }">{{ formatPrice(row.amount) }}</template>
          </el-table-column>
          <el-table-column label="创建时间" width="170">
            <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
          </el-table-column>
        </el-table>

        <el-divider content-position="left">物流轨迹</el-divider>
        <el-descriptions v-if="detail.logistics" :column="2" border>
          <el-descriptions-item label="物流状态">{{ detail.logistics.status }}</el-descriptions-item>
          <el-descriptions-item label="最新轨迹时间">
            {{ formatTime(detail.logistics.lastTrackAt) }}
          </el-descriptions-item>
        </el-descriptions>
        <div v-else class="empty-tip">暂无物流信息</div>

        <el-divider content-position="left">异常摘要</el-divider>
        <el-table
          v-if="detail.anomalies.length"
          :data="detail.anomalies"
          size="small"
          stripe
        >
          <el-table-column prop="id" label="异常ID" width="85" />
          <el-table-column label="异常类型" width="150">
            <template #default="{ row }">
              {{ ANOMALY_TYPE_TEXT[row.anomalyType] ?? row.anomalyType }}
            </template>
          </el-table-column>
          <el-table-column label="处理状态" width="110">
            <template #default="{ row }">
              <el-tag :type="ANOMALY_STATUS_MAP[row.status]?.type ?? 'info'" size="small">
                {{ ANOMALY_STATUS_MAP[row.status]?.text ?? row.status }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="检出时间" width="170">
            <template #default="{ row }">{{ formatTime(row.detectTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="110">
            <template #default="{ row }">
              <el-button link type="primary" @click="goAnomaly(row.id)">查看异常</el-button>
            </template>
          </el-table-column>
        </el-table>
        <div v-else class="empty-tip">暂无异常记录</div>
      </template>
    </div>

    <template #footer>
      <el-button @click="detailVisible = false">关闭</el-button>
      <el-button
        v-if="detail && detail.status === 10 && authStore.isStaff"
        type="warning"
        :loading="actionLoadingId === detail.id"
        @click="handleSimulateDeductFail(detail)"
      >
        模拟扣减失败(E1)
      </el-button>
      <el-button
        v-if="detail && detail.status === 20"
        type="success"
        :loading="actionLoadingId === detail.id"
        @click="handleShip(detail)"
      >
        发货
      </el-button>
      <el-button
        v-if="detail && (detail.status === 10 || detail.status === 20)"
        type="danger"
        :loading="actionLoadingId === detail.id"
        @click="handleCancel(detail)"
      >
        取消订单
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

.detail-body {
  min-height: 120px;
}

.empty-tip {
  padding: 8px 0;
  font-size: 13px;
  color: var(--color-text-3);
}
</style>
