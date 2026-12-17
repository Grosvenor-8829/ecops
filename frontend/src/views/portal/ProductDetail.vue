<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { addToCart as addCartItemApi, getPortalProductDetail } from '../../api/portal'
import type { PortalProductDetailVO } from '../../api/portal'
import { useAuthStore } from '../../stores/auth'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()

const detail = ref<PortalProductDetailVO | null>(null)
const selectedSkuId = ref<number | null>(null)
const quantity = ref(1)
const loading = ref(false)
const addingToCart = ref(false)

const selectedSku = computed(() =>
  detail.value?.skus.find((sku) => sku.id === selectedSkuId.value) ?? null,
)

const lowestPrice = computed(() => {
  const prices = (detail.value?.skus ?? [])
    .map((sku) => sku.price)
    .filter((price): price is number => price !== null && price !== undefined)
  if (prices.length) {
    return Math.min(...prices)
  }
  return detail.value?.minPrice ?? null
})

const displayPrice = computed(() => selectedSku.value?.price ?? lowestPrice.value)

const specAttrs = computed(() => selectedSku.value?.specAttrs ?? [])
const highlights = computed(() => specAttrs.value.slice(0, 4))

const descriptionLines = computed(() => {
  const text = detail.value?.description?.trim()
  if (!text) {
    return ['暂无商品介绍']
  }
  return text
    .split(/\r?\n+/)
    .map((line) => line.trim())
    .filter((line) => line.length > 0)
})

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

function selectSku(skuId: number) {
  selectedSkuId.value = skuId
}

async function addToCart() {
  if (!detail.value || !selectedSku.value) {
    ElMessage.warning('请先选择商品规格')
    return
  }
  if (!authStore.isLoggedIn) {
    ElMessage.warning('请先登录后再加入购物车')
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  addingToCart.value = true
  try {
    await addCartItemApi({ skuId: selectedSku.value.id, quantity: quantity.value })
    ElMessage.success('已加入购物车')
    window.dispatchEvent(new CustomEvent('ecops:cart-updated'))
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加入购物车失败')
  } finally {
    addingToCart.value = false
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
    <template v-if="detail">
      <div class="detail-layout">
        <div class="detail-main">
          <div class="detail-nav">
            <el-button link type="primary" @click="router.push('/portal')">
              ← 返回商品列表
            </el-button>
          </div>
          <div class="cover-card">
            <div class="cover-visual">{{ detail.coverPlaceholder || '商品' }}</div>
          </div>

          <el-card shadow="never" class="detail-card">
            <h3 class="detail-section-title">商品详情</h3>

            <template v-if="specAttrs.length">
              <div class="highlight-grid">
                <div v-for="attr in highlights" :key="attr.name" class="highlight-item">
                  <div class="highlight-value">{{ attr.value }}</div>
                  <div class="highlight-label">{{ attr.name }}</div>
                </div>
              </div>

              <div class="param-grid">
                <div v-for="attr in specAttrs" :key="attr.name" class="param-item">
                  <span class="param-label">{{ attr.name }}</span>
                  <span class="param-value">{{ attr.value }}</span>
                </div>
              </div>
            </template>
            <el-empty v-else description="该规格暂未维护规格属性" :image-size="60" />

            <div class="desc-section">
              <h4 class="desc-title">商品介绍</h4>
              <p v-for="(line, index) in descriptionLines" :key="index" class="desc-line">
                {{ line }}
              </p>
            </div>
          </el-card>
        </div>

        <aside class="purchase-panel">
          <div class="purchase-head">
            <h2 class="detail-name">{{ detail.spuName }}</h2>
            <p v-if="detail.subtitle" class="detail-subtitle">{{ detail.subtitle }}</p>
            <div class="detail-tags">
              <span class="detail-tag">{{ detail.categoryName || '未分类' }}</span>
              <span v-if="detail.skus.length > 1" class="detail-tag">
                {{ detail.skus.length }} 个规格可选
              </span>
              <span class="detail-tag detail-tag-muted">演示商品</span>
            </div>
          </div>

          <div class="price-box">
            <span class="price-label">当前价</span>
            <span class="price-value">{{ formatPrice(displayPrice) }}</span>
            <span v-if="selectedSku" class="price-spec">
              {{ selectedSku.specName || selectedSku.skuName }}
            </span>
          </div>

          <div class="panel-section">
            <div class="panel-section-title">选择规格</div>
            <el-empty
              v-if="!detail.skus.length"
              description="暂无上架 SKU"
              :image-size="60"
            />
            <div v-else class="sku-list">
              <button
                v-for="sku in detail.skus"
                :key="sku.id"
                type="button"
                class="sku-item"
                :class="{ 'is-active': selectedSkuId === sku.id }"
                @click="selectSku(sku.id)"
              >
                <span class="sku-spec">{{ sku.specName || sku.skuName }}</span>
                <span class="sku-price">{{ formatPrice(sku.price) }}</span>
              </button>
            </div>
          </div>

          <div v-if="detail.skus.length" class="quantity-row">
            <span class="quantity-label">购买数量</span>
            <el-input-number v-model="quantity" :min="1" :max="99" />
          </div>

          <div class="buy-row">
            <el-button
              type="primary"
              plain
              size="large"
              class="cart-button"
              :loading="addingToCart"
              @click="addToCart"
            >
              加入购物车
            </el-button>
            <el-button type="primary" size="large" class="buy-button" @click="buyNow">
              立即购买
            </el-button>
          </div>

          <div class="service-box">
            <div class="service-title">服务与说明</div>
            <ul class="service-list">
              <li>模拟支付：毕业设计演示环境，使用 Mock / 沙箱通道</li>
              <li>库存机制：下单预占库存，支付成功扣减，失败或取消释放</li>
              <li>价格说明：展示当前所选规格单价，下单以提交时为准</li>
            </ul>
          </div>
        </aside>
      </div>

      <div class="mobile-buy-bar">
        <div class="mobile-buy-price">
          <span class="mobile-buy-label">当前价</span>
          <span class="mobile-buy-amount">{{ formatPrice(displayPrice) }}</span>
        </div>
        <div class="mobile-buy-actions">
          <el-button
            type="primary"
            plain
            size="large"
            class="mobile-cart-button"
            :loading="addingToCart"
            @click="addToCart"
          >
            加入购物车
          </el-button>
          <el-button type="primary" size="large" class="mobile-buy-button" @click="buyNow">
            立即购买
          </el-button>
        </div>
      </div>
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

.detail-layout {
  display: flex;
  align-items: flex-start;
  gap: 20px;
}

.detail-main {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 16px;
  min-width: 0;
}

.detail-nav {
  align-self: flex-start;
  margin-bottom: -6px;
}

.cover-card {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 20px;
  border: 1px solid #ebeef5;
  border-radius: 8px;
  background: #fff;
}

.cover-visual {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 420px;
  border-radius: 8px;
  background: linear-gradient(135deg, #fff1e8 0%, #ffe0cc 100%);
  color: #d97a4a;
  font-size: 18px;
  letter-spacing: 0.5px;
  padding: 0 16px;
  box-sizing: border-box;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.detail-card {
  min-width: 0;
}

.detail-section-title {
  margin: 0 0 16px;
  font-size: 20px;
  font-weight: 700;
  color: #303133;
}

.highlight-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  gap: 12px;
  padding: 18px 14px;
  margin-bottom: 18px;
  border-radius: 10px;
  background: #f7f8fa;
}

.highlight-item {
  min-width: 0;
  padding: 6px 4px;
  text-align: center;
}

.highlight-value {
  margin-bottom: 6px;
  font-size: 17px;
  font-weight: 700;
  color: #303133;
  word-break: break-word;
}

.highlight-label {
  font-size: 12px;
  color: #909399;
}

.param-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  overflow: hidden;
  border: 1px solid #ebeef5;
  border-radius: 6px;
}

.param-item {
  display: flex;
  min-width: 0;
  border-bottom: 1px solid #f0f2f5;
}

.param-item:nth-child(odd) {
  border-right: 1px solid #f0f2f5;
}

.param-label {
  flex: 0 0 112px;
  padding: 10px 12px;
  background: #fafafa;
  font-size: 13px;
  color: #909399;
  word-break: break-word;
}

.param-value {
  flex: 1;
  min-width: 0;
  padding: 10px 12px;
  font-size: 13px;
  color: #303133;
  word-break: break-word;
}

.desc-section {
  margin-top: 20px;
  padding-top: 16px;
  border-top: 1px solid #f0f2f5;
}

.desc-title {
  margin: 0 0 10px;
  font-size: 15px;
  font-weight: 600;
  color: #303133;
}

.desc-line {
  margin: 0;
  font-size: 14px;
  line-height: 1.8;
  color: #606266;
  word-break: break-word;
}

.desc-line + .desc-line {
  margin-top: 4px;
}

.purchase-panel {
  position: sticky;
  top: 84px;
  flex: 0 0 380px;
  width: 380px;
  max-height: calc(100vh - 104px);
  overflow-y: auto;
  overscroll-behavior: contain;
  padding: 18px;
  box-sizing: border-box;
  border: 1px solid #ebeef5;
  border-radius: 8px;
  background: #fff;
  scrollbar-width: thin;
}

.purchase-head {
  margin-bottom: 14px;
}

.detail-name {
  margin: 0 0 6px;
  font-size: 20px;
  line-height: 1.4;
  color: #303133;
  word-break: break-word;
}

.detail-subtitle {
  margin: 0 0 10px;
  font-size: 13px;
  color: #606266;
}

.detail-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.detail-tag {
  padding: 2px 10px;
  border-radius: 4px;
  background: #fff0e6;
  color: #ff5000;
  font-size: 12px;
}

.detail-tag-muted {
  background: #f4f4f5;
  color: #909399;
}

.price-box {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: 8px;
  padding: 12px 14px;
  margin-bottom: 16px;
  border-radius: 6px;
  background: #fff7f1;
}

.price-label {
  font-size: 12px;
  color: #909399;
}

.price-value {
  font-size: 28px;
  font-weight: 700;
  color: #ff5000;
}

.price-spec {
  font-size: 12px;
  color: #909399;
}

.panel-section {
  margin-bottom: 16px;
}

.panel-section-title {
  margin-bottom: 10px;
  font-size: 14px;
  font-weight: 600;
  color: #303133;
}

.sku-list {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
}

.sku-item {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
  min-width: 0;
  padding: 9px 12px;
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
  max-width: 100%;
  font-size: 14px;
  font-weight: 600;
  color: #303133;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.sku-price {
  font-size: 13px;
  font-weight: 600;
  color: #ff5000;
}

.quantity-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 16px;
}

.quantity-label {
  font-size: 14px;
  color: #606266;
}

.buy-row {
  display: flex;
  gap: 10px;
  margin-bottom: 16px;
}

.buy-button,
.cart-button {
  flex: 1;
  min-width: 0;
  min-height: 46px;
}

.service-box {
  padding-top: 14px;
  border-top: 1px solid #f0f2f5;
}

.service-title {
  margin-bottom: 8px;
  font-size: 13px;
  font-weight: 600;
  color: #303133;
}

.service-list {
  margin: 0;
  padding-left: 18px;
  font-size: 12px;
  line-height: 1.8;
  color: #909399;
}

.mobile-buy-bar {
  display: none;
}

@media (max-width: 900px) {
  .purchase-panel {
    flex-basis: 340px;
    width: 340px;
  }
}

@media (max-width: 767px) {
  .detail-page {
    padding-bottom: 76px;
  }

  .detail-layout {
    flex-direction: column;
    gap: 12px;
  }

  .detail-main {
    display: contents;
  }

  .detail-nav {
    order: 0;
    margin-bottom: 0;
  }

  .cover-card {
    order: 1;
    width: 100%;
    padding: 12px;
    box-sizing: border-box;
  }

  .cover-visual {
    height: 240px;
    font-size: 16px;
  }

  .purchase-panel {
    position: static;
    order: 2;
    flex: none;
    width: 100%;
    max-height: none;
    overflow-y: visible;
    padding: 14px;
  }

  .detail-card {
    order: 3;
  }

  .detail-name {
    font-size: 18px;
  }

  .price-value {
    font-size: 24px;
  }

  .detail-section-title {
    font-size: 18px;
  }

  .highlight-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    padding: 14px 10px;
  }

  .highlight-value {
    font-size: 15px;
  }

  .param-grid {
    grid-template-columns: 1fr;
  }

  .param-item:nth-child(odd) {
    border-right: none;
  }

  .param-label {
    flex-basis: 96px;
  }

  .quantity-row :deep(.el-input-number) {
    width: 140px;
  }

  .buy-row {
    display: none;
  }

  .mobile-buy-bar {
    position: fixed;
    right: 0;
    left: 0;
    bottom: calc(56px + env(safe-area-inset-bottom));
    z-index: 99;
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 12px;
    padding: 8px 12px;
    background: #fff;
    border-top: 1px solid #ebeef5;
    box-shadow: 0 -2px 8px rgba(0, 0, 0, 0.05);
  }

  .mobile-buy-price {
    display: flex;
    flex-direction: column;
    min-width: 0;
  }

  .mobile-buy-label {
    font-size: 11px;
    color: #909399;
  }

  .mobile-buy-amount {
    font-size: 18px;
    font-weight: 700;
    color: #ff5000;
  }

  .mobile-buy-actions {
    display: flex;
    align-items: center;
    flex-shrink: 0;
    gap: 8px;
  }

  .mobile-cart-button {
    min-width: 104px;
    min-height: 42px;
  }

  .mobile-buy-button {
    min-width: 100px;
    min-height: 42px;
  }
}
</style>
