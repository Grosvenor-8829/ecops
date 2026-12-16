<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getPortalProductDetail } from '../../api/portal'
import type { PortalProductDetailVO } from '../../api/portal'
import { useAuthStore } from '../../stores/auth'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()

const detail = ref<PortalProductDetailVO | null>(null)
const selectedSkuId = ref<number | null>(null)
const quantity = ref(1)
const loading = ref(false)

const selectedSku = computed(() =>
  detail.value?.skus.find((sku) => sku.id === selectedSkuId.value) ?? null,
)

async function loadDetail() {
  const spuId = Number(route.params.spuId)
  if (!Number.isInteger(spuId) || spuId <= 0) {
    ElMessage.error('商品 ID 不合法')
    return
  }
  loading.value = true
  try {
    detail.value = await getPortalProductDetail(spuId)
    selectedSkuId.value = detail.value.skus[0]?.id ?? null
    quantity.value = 1
  } catch (error) {
    detail.value = null
    ElMessage.error(error instanceof Error ? error.message : '加载商品详情失败')
  } finally {
    loading.value = false
  }
}

function buyNow() {
  if (!detail.value || !selectedSku.value) {
    ElMessage.warning('请先选择商品规格')
    return
  }
  const query = {
    spuId: String(detail.value.id),
    skuId: String(selectedSku.value.id),
    quantity: String(quantity.value),
  }
  const target = router.resolve({ path: '/portal/order/confirm', query }).fullPath
  if (!authStore.isLoggedIn) {
    ElMessage.warning('请先登录后再下单')
    router.push({ path: '/login', query: { redirect: target } })
    return
  }
  router.push({ path: '/portal/order/confirm', query })
}

function formatPrice(value: number | null | undefined) {
  return value === null || value === undefined ? '-' : `¥${Number(value).toFixed(2)}`
}

watch(() => route.params.spuId, loadDetail)
onMounted(loadDetail)
</script>

<template>
  <div v-loading="loading" class="detail-page">
    <div class="detail-nav">
      <el-button link type="primary" @click="router.push('/portal')">← 返回商品列表</el-button>
    </div>

    <template v-if="detail">
      <div class="detail-top">
        <div class="detail-cover">{{ detail.coverPlaceholder || '商品' }}</div>
        <div class="detail-info">
          <h2 class="detail-name">{{ detail.spuName }}</h2>
          <p v-if="detail.subtitle" class="detail-subtitle">{{ detail.subtitle }}</p>
          <p class="detail-meta">分类：{{ detail.categoryName || '-' }}</p>
          <p class="detail-description">{{ detail.description || '暂无商品描述' }}</p>
          <div class="detail-price">{{ formatPrice(selectedSku?.price ?? detail.minPrice) }}</div>
        </div>
      </div>

      <el-card shadow="never" class="sku-card">
        <template #header>
          <span class="section-title">选择规格</span>
        </template>
        <el-empty v-if="!detail.skus.length" description="暂无上架 SKU" />
        <div v-else class="sku-list">
          <button
            v-for="sku in detail.skus"
            :key="sku.id"
            type="button"
            class="sku-item"
            :class="{ 'is-active': selectedSkuId === sku.id }"
            @click="selectedSkuId = sku.id"
          >
            <span class="sku-spec">{{ sku.specName || sku.skuName }}</span>
            <span class="sku-price">{{ formatPrice(sku.price) }}</span>
          </button>
        </div>

        <div v-if="detail.skus.length" class="quantity-row">
          <span class="quantity-label">购买数量</span>
          <el-input-number v-model="quantity" :min="1" :max="99" />
        </div>

        <div class="buy-row">
          <el-button type="primary" size="large" class="buy-button" @click="buyNow">
            立即购买
          </el-button>
        </div>
      </el-card>
    </template>

    <el-empty v-else-if="!loading" description="商品不存在或已下架">
      <el-button type="primary" @click="router.push('/portal')">返回商城</el-button>
    </el-empty>
  </div>
</template>

<style scoped>
.detail-page {
  min-width: 0;
  --el-color-primary: #ff5000;
  --el-color-primary-light-3: #ff7a33;
  --el-color-primary-light-5: #ffa366;
  --el-color-primary-light-7: #ffc199;
  --el-color-primary-light-8: #ffd1b3;
  --el-color-primary-light-9: #fff0e6;
  --el-color-primary-dark-2: #cc4000;
}

.detail-nav {
  margin-bottom: 12px;
}

.detail-top {
  display: flex;
  gap: 24px;
  padding: 16px;
  border-radius: 8px;
  background: #fff;
  border: 1px solid #ebeef5;
}

.detail-cover {
  flex: 0 0 260px;
  width: 260px;
  height: 260px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 8px;
  background: linear-gradient(135deg, #fff1e8 0%, #ffe0cc 100%);
  color: #d97a4a;
  font-size: 15px;
  padding: 0 12px;
  box-sizing: border-box;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.detail-info {
  flex: 1;
  min-width: 0;
}

.detail-name {
  margin: 0 0 8px;
  font-size: 22px;
  color: #303133;
  word-break: break-word;
}

.detail-subtitle {
  margin: 0 0 10px;
  font-size: 14px;
  color: #606266;
}

.detail-meta {
  margin: 0 0 12px;
  font-size: 13px;
  color: #909399;
}

.detail-description {
  margin: 0 0 16px;
  font-size: 14px;
  line-height: 1.7;
  color: #606266;
  word-break: break-word;
}

.detail-price {
  font-size: 26px;
  font-weight: 700;
  color: #ff5000;
}

.sku-card {
  margin-top: 16px;
}

.section-title {
  font-size: 15px;
  font-weight: 600;
  color: #303133;
}

.sku-list {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.sku-item {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
  min-width: 130px;
  padding: 10px 14px;
  border: 1px solid #dcdfe6;
  border-radius: 6px;
  background: #fff;
  cursor: pointer;
  text-align: left;
}

.sku-item.is-active {
  border-color: #ff5000;
  background: #fff4ec;
}

.sku-spec {
  font-size: 14px;
  color: #303133;
}

.sku-price {
  font-size: 13px;
  color: #ff5000;
  font-weight: 600;
}

.quantity-row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 20px;
}

.quantity-label {
  font-size: 14px;
  color: #606266;
}

.buy-row {
  margin-top: 20px;
}

.buy-button {
  min-width: 160px;
  min-height: 44px;
}

@media (max-width: 767px) {
  .detail-top {
    flex-direction: column;
    padding: 12px;
  }

  .detail-cover {
    width: 100%;
    height: 200px;
    flex: none;
  }

  .detail-name {
    font-size: 19px;
  }

  .detail-price {
    font-size: 22px;
  }

  .sku-item {
    min-width: calc(50% - 5px);
    box-sizing: border-box;
  }

  .buy-button {
    width: 100%;
  }
}
</style>
