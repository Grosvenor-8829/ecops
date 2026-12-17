<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { pageMyOrders, payPortalOrder } from '../../api/portal'
import type { OrderVO } from '../../api/order'
import AccountShell from '../../components/AccountShell.vue'

const ORDER_STATUS_MAP: Record<number, { text: string; tone: string }> = {
  10: { text: '待支付', tone: 'warning' },
  20: { text: '已支付待发货', tone: 'info' },
  30: { text: '已发货', tone: 'info' },
  40: { text: '已完成', tone: 'success' },
  50: { text: '已取消', tone: 'neutral' },
  60: { text: '异常', tone: 'danger' },
}

const route = useRoute()
const router = useRouter()

const statusFilters: { value: number | null; label: string }[] = [
  { value: null, label: '全部' },
  { value: 10, label: '待付款' },
  { value: 20, label: '待发货' },
  { value: 30, label: '已发货' },
  { value: 40, label: '已完成' },
  { value: 50, label: '已取消' },
  { value: 60, label: '异常' },
]

const records = ref<OrderVO[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const loading = ref(false)
const payingId = ref<number | null>(null)
const statusFilter = ref<number | null>(null)

function parseStatus(value: unknown): number | null {
  if (typeof value !== 'string') {
    return null
  }
  const parsed = Number(value)
  if (!Number.isInteger(parsed) || parsed <= 0) {
    return null
  }
  return statusFilters.some((item) => item.value === parsed) ? parsed : null
}

function selectStatus(status: number | null) {
  if (statusFilter.value === status) {
    return
  }
  router.replace({
    path: '/portal/orders',
    query: status === null ? {} : { status: String(status) },
  })
}

async function loadOrders() {
  loading.value = true
  try {
    const result = await pageMyOrders({
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      status: statusFilter.value ?? undefined,
    })
    records.value = result.records
    total.value = result.total
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载我的订单失败')
  } finally {
    loading.value = false
  }
}

function handlePageChange(page: number) {
  pageNum.value = page
  loadOrders()
}

async function handlePay(order: OrderVO) {
  try {
    await ElMessageBox.confirm(
      `确认支付订单「${order.orderNo}」，金额 ¥${Number(order.totalAmount).toFixed(2)} 吗？`,
      'Mock 支付确认',
      { type: 'warning', confirmButtonText: '确认支付', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  payingId.value = order.id
  try {
    await payPortalOrder(order.id)
    ElMessage.success('支付成功')
    window.dispatchEvent(new CustomEvent('ecops:unread-updated'))
    await loadOrders()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '支付失败')
  } finally {
    payingId.value = null
  }
}

function formatTime(value: string | null) {
  return value ? value.replace('T', ' ').slice(0, 19) : '-'
}

function formatPrice(value: number) {
  return `¥${Number(value).toFixed(2)}`
}

watch(
  () => route.query.status,
  (value) => {
    statusFilter.value = parseStatus(value)
    pageNum.value = 1
    loadOrders()
  },
)

onMounted(() => {
  statusFilter.value = parseStatus(route.query.status)
  loadOrders()
})
</script>

<template>
  <AccountShell>
  <div class="my-orders">
    <div class="page-header">
      <h2 class="page-title">我的订单</h2>
      <el-button @click="loadOrders">刷新</el-button>
    </div>

    <div class="status-filter" role="tablist" aria-label="订单状态筛选">
      <button
        v-for="item in statusFilters"
        :key="item.label"
        type="button"
        class="status-chip"
        :class="{ 'is-active': statusFilter === item.value }"
        @click="selectStatus(item.value)"
      >
        {{ item.label }}
      </button>
    </div>

    <div v-loading="loading" class="order-list">
      <el-empty
        v-if="!loading && !records.length"
        :description="statusFilter === null ? '暂无订单' : '当前状态下暂无订单'"
      >
        <el-button type="primary" @click="router.push('/portal')">去逛逛</el-button>
      </el-empty>

      <el-card v-for="order in records" :key="order.id" shadow="never" class="order-card">
        <div class="order-top">
          <span class="order-no">订单号：{{ order.orderNo }}</span>
          <span
            class="status-badge"
            :class="`is-${ORDER_STATUS_MAP[order.status]?.tone ?? 'neutral'}`"
          >
            {{ ORDER_STATUS_MAP[order.status]?.text ?? order.statusName }}
          </span>
        </div>
        <div class="order-info">
          <div><span class="label">订单金额：</span><span class="amount">{{ formatPrice(order.totalAmount) }}</span></div>
          <div><span class="label">收货人：</span>{{ order.receiverName || '-' }} / {{ order.receiverPhone || '-' }}</div>
          <div class="address"><span class="label">收货地址：</span>{{ order.receiverAddress || '-' }}</div>
          <div><span class="label">下单时间：</span>{{ formatTime(order.createdAt) }}</div>
          <div v-if="order.paidAt"><span class="label">支付时间：</span>{{ formatTime(order.paidAt) }}</div>
        </div>
        <div v-if="order.status === 10" class="order-actions">
          <el-button
            type="primary"
            :loading="payingId === order.id"
            @click="handlePay(order)"
          >
            Mock 支付
          </el-button>
        </div>
      </el-card>
    </div>

    <div v-if="total > pageSize" class="pagination-bar">
      <el-pagination
        :current-page="pageNum"
        :page-size="pageSize"
        :total="total"
        layout="prev, pager, next"
        small
        @current-change="handlePageChange"
      />
    </div>
  </div>
  </AccountShell>
</template>

<style scoped>
.my-orders {
  min-width: 0;
}

.page-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
}

.page-title {
  margin: 0;
  font-size: var(--text-xl);
  font-weight: 700;
  color: var(--color-text-1);
}

.status-filter {
  display: flex;
  gap: 8px;
  margin-bottom: 14px;
  overflow-x: auto;
  scrollbar-width: none;
}

.status-filter::-webkit-scrollbar {
  display: none;
}

.status-chip {
  flex-shrink: 0;
  min-height: 36px;
  padding: 0 14px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-pill);
  background: var(--color-bg-surface);
  font-size: var(--text-sm);
  font-weight: 500;
  color: var(--color-text-2);
  cursor: pointer;
  transition:
    color var(--dur-fast) var(--ease-out),
    border-color var(--dur-fast) var(--ease-out),
    background-color var(--dur-fast) var(--ease-out);
}

.status-chip:hover {
  color: var(--portal-brand-ink);
  border-color: var(--portal-brand-border);
}

.status-chip.is-active {
  border-color: var(--portal-brand);
  background: var(--portal-brand-soft);
  color: var(--portal-brand-ink);
  font-weight: 600;
}

.order-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-height: 120px;
}

.order-card {
  min-width: 0;
  border-radius: var(--radius-md);
}

.order-card :deep(.el-card__body) {
  padding: 16px;
}

.order-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--color-border);
}

.order-no {
  min-width: 0;
  font-size: var(--text-sm);
  color: var(--color-text-2);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-variant-numeric: tabular-nums;
}

.status-badge {
  flex-shrink: 0;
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

.order-info {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px 24px;
  padding-top: 12px;
  font-size: var(--text-sm);
  line-height: 1.55;
  color: var(--color-text-2);
  overflow-wrap: anywhere;
}

.order-info .address {
  grid-column: 1 / -1;
}

.label {
  color: var(--color-text-3);
}

.amount {
  font-size: var(--text-lg);
  font-weight: 700;
  color: var(--portal-brand-ink);
  font-variant-numeric: tabular-nums;
}

.order-actions {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}

.order-actions :deep(.el-button) {
  min-height: 40px;
}

.pagination-bar {
  display: flex;
  justify-content: center;
  margin-top: 18px;
  max-width: 100%;
  overflow-x: auto;
}

@media (max-width: 600px) {
  .page-header .el-button {
    min-height: 44px;
  }

  .order-info {
    display: flex;
    flex-direction: column;
    gap: 6px;
  }

  .status-chip {
    min-height: 44px;
  }

  .order-card :deep(.el-card__body) {
    padding: 12px;
  }

  .order-actions :deep(.el-button) {
    min-height: 44px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .status-chip {
    transition: none;
  }
}
</style>
