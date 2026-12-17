<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { listMyCoupons } from '../../api/portal'
import type { UserCouponVO } from '../../api/portal'
import AccountShell from '../../components/AccountShell.vue'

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
  <AccountShell>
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
  </AccountShell>
</template>

<style scoped>
.my-coupons {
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

.coupon-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
  min-height: 120px;
}

.empty {
  grid-column: 1 / -1;
  width: 100%;
}

.coupon-card {
  display: flex;
  align-items: center;
  gap: 16px;
  min-width: 0;
  padding: 16px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-bg-surface);
}

.coupon-amount {
  flex: 0 0 92px;
  display: flex;
  align-items: baseline;
  justify-content: center;
  align-self: stretch;
  padding: 12px 8px;
  border-radius: var(--radius-sm);
  background: var(--portal-brand-soft);
  color: var(--portal-brand-ink);
  font-variant-numeric: tabular-nums;
}

.currency {
  font-size: var(--text-base);
  font-weight: 600;
}

.value {
  font-size: 32px;
  line-height: 1.1;
  font-weight: 700;
}

.coupon-info {
  flex: 1;
  min-width: 0;
}

.coupon-name {
  font-size: var(--text-md);
  font-weight: 600;
  color: var(--color-text-1);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.coupon-condition {
  margin-top: 4px;
  font-size: var(--text-sm);
  color: var(--color-text-2);
}

.coupon-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 12px;
  margin-top: 6px;
  font-size: var(--text-sm);
  color: var(--color-text-3);
  overflow-wrap: anywhere;
}

.coupon-status {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  flex-shrink: 0;
  gap: 6px;
}

.used-at {
  font-size: var(--text-xs);
  color: var(--color-text-3);
  font-variant-numeric: tabular-nums;
}

@media (max-width: 900px) {
  .coupon-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 600px) {
  .page-header .el-button {
    min-height: 44px;
  }

  .coupon-card {
    gap: 10px;
    padding: 12px;
  }

  .coupon-amount {
    flex-basis: 68px;
    padding: 10px 4px;
  }

  .value {
    font-size: 24px;
  }

  .coupon-meta {
    flex-direction: column;
    gap: 2px;
  }
}
</style>
