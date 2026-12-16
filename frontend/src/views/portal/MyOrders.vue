<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { pageMyOrders, payPortalOrder } from '../../api/portal'
import type { OrderVO } from '../../api/order'

type TagType = 'primary' | 'success' | 'info' | 'warning' | 'danger'

const ORDER_STATUS_MAP: Record<number, { text: string; type: TagType }> = {
  10: { text: '待支付', type: 'warning' },
  20: { text: '已支付待发货', type: 'primary' },
  30: { text: '已发货', type: 'info' },
  40: { text: '已完成', type: 'success' },
  50: { text: '已取消', type: 'info' },
  60: { text: '异常', type: 'danger' },
}

const router = useRouter()

const records = ref<OrderVO[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const loading = ref(false)
const payingId = ref<number | null>(null)

async function loadOrders() {
  loading.value = true
  try {
    const result = await pageMyOrders({ pageNum: pageNum.value, pageSize: pageSize.value })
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

onMounted(loadOrders)
</script>

<template>
  <div class="my-orders">
    <div class="page-header">
      <h2 class="page-title">我的订单</h2>
      <el-button @click="loadOrders">刷新</el-button>
    </div>

    <div v-loading="loading" class="order-list">
      <el-empty v-if="!loading && !records.length" description="暂无订单">
        <el-button type="primary" @click="router.push('/portal')">去逛逛</el-button>
      </el-empty>

      <el-card v-for="order in records" :key="order.id" shadow="never" class="order-card">
        <div class="order-top">
          <span class="order-no">订单号：{{ order.orderNo }}</span>
          <el-tag :type="ORDER_STATUS_MAP[order.status]?.type ?? 'info'" size="small">
            {{ ORDER_STATUS_MAP[order.status]?.text ?? order.statusName }}
          </el-tag>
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
</template>

<style scoped>
.my-orders {
  min-width: 0;
  --el-color-primary: #ff5000;
  --el-color-primary-light-3: #ff7a33;
  --el-color-primary-light-5: #ffa366;
  --el-color-primary-light-7: #ffc199;
  --el-color-primary-light-8: #ffd1b3;
  --el-color-primary-light-9: #fff0e6;
  --el-color-primary-dark-2: #cc4000;
}

.page-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 14px;
}

.page-title {
  margin: 0;
  font-size: 18px;
  color: #303133;
}

.order-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-height: 120px;
}

.order-card {
  min-width: 0;
}

.order-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding-bottom: 10px;
  border-bottom: 1px solid #f0f2f5;
}

.order-no {
  font-size: 13px;
  color: #606266;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.order-info {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding-top: 10px;
  font-size: 13px;
  line-height: 1.5;
  color: #606266;
  word-break: break-word;
}

.label {
  color: #909399;
}

.amount {
  font-size: 16px;
  font-weight: 700;
  color: #ff5000;
}

.order-actions {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}

.pagination-bar {
  display: flex;
  justify-content: center;
  margin-top: 18px;
  max-width: 100%;
  overflow-x: auto;
}
</style>
