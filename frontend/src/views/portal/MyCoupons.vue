<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { listMyCoupons } from '../../api/portal'
import type { UserCouponVO } from '../../api/portal'

type TagType = 'primary' | 'success' | 'info' | 'warning' | 'danger'

const STATUS_MAP: Record<string, { text: string; type: TagType }> = {
  UNUSED: { text: '未使用', type: 'success' },
  USED: { text: '已使用', type: 'info' },
  EXPIRED: { text: '已过期', type: 'danger' },
}

const SOURCE_MAP: Record<string, string> = {
  AGENT_COMPENSATION: '异常补偿',
  MANUAL: '人工发放',
}

const router = useRouter()
const records = ref<UserCouponVO[]>([])
const loading = ref(false)

async function loadCoupons() {
  loading.value = true
  try {
    records.value = await listMyCoupons()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载优惠券失败')
  } finally {
    loading.value = false
  }
}

function formatTime(value: string | null) {
  return value ? value.replace('T', ' ').slice(0, 19) : '-'
}

function thresholdText(value: number | null) {
  if (value === null || value === undefined || Number(value) <= 0) {
    return '无门槛'
  }
  return `满 ¥${Number(value).toFixed(2)} 可用`
}

onMounted(loadCoupons)
</script>

<template>
  <div class="my-coupons">
    <div class="page-header">
      <h2 class="page-title">我的优惠券</h2>
      <el-button @click="loadCoupons">刷新</el-button>
    </div>

    <div v-loading="loading" class="coupon-grid">
      <el-empty v-if="!loading && !records.length" description="暂无优惠券" class="empty">
        <el-button type="primary" @click="router.push('/portal')">去逛逛</el-button>
      </el-empty>

      <div v-for="coupon in records" :key="coupon.id" class="coupon-card">
        <div class="coupon-amount">
          <span class="currency">¥</span>
          <span class="value">{{ coupon.amount === null ? '-' : Number(coupon.amount).toFixed(0) }}</span>
        </div>
        <div class="coupon-info">
          <div class="coupon-name">{{ coupon.couponName || '优惠券' }}</div>
          <div class="coupon-condition">{{ thresholdText(coupon.threshold) }}</div>
          <div class="coupon-meta">
            来源：{{ SOURCE_MAP[coupon.source] ?? coupon.source }}
            <span>领取时间：{{ formatTime(coupon.receivedAt) }}</span>
          </div>
        </div>
        <div class="coupon-status">
          <el-tag :type="STATUS_MAP[coupon.status]?.type ?? 'info'" size="small">
            {{ STATUS_MAP[coupon.status]?.text ?? coupon.status }}
          </el-tag>
          <span v-if="coupon.status === 'USED'" class="used-at">{{ formatTime(coupon.usedAt) }}</span>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.my-coupons {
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

.coupon-grid {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-height: 120px;
}

.empty {
  width: 100%;
}

.coupon-card {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 16px;
  border: 1px solid #f0d7c8;
  border-radius: 8px;
  background: #fffaf6;
  min-width: 0;
}

.coupon-amount {
  flex: 0 0 90px;
  display: flex;
  align-items: baseline;
  justify-content: center;
  color: #ff5000;
}

.currency {
  font-size: 14px;
  font-weight: 600;
}

.value {
  font-size: 32px;
  font-weight: 700;
}

.coupon-info {
  flex: 1;
  min-width: 0;
}

.coupon-name {
  font-size: 15px;
  font-weight: 600;
  color: #303133;
}

.coupon-condition {
  margin-top: 4px;
  font-size: 13px;
  color: #606266;
}

.coupon-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 12px;
  margin-top: 6px;
  font-size: 12px;
  color: #909399;
}

.coupon-status {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 6px;
}

.used-at {
  font-size: 11px;
  color: #c0c4cc;
}

@media (max-width: 600px) {
  .coupon-card {
    gap: 10px;
    padding: 12px;
  }

  .coupon-amount {
    flex-basis: 64px;
  }

  .value {
    font-size: 26px;
  }

  .coupon-meta {
    flex-direction: column;
  }
}
</style>
