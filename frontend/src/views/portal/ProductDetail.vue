<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { addToCart as addCartItemApi, getPortalProductDetail } from '../../api/portal'
import type { PortalProductDetailVO, PortalSkuVO } from '../../api/portal'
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

/** 版本差异表列：所有 SKU 规格属性名去重保序 */
const specAttrNames = computed(() => {
  const names: string[] = []
  for (const sku of detail.value?.skus ?? []) {
    for (const attr of sku.specAttrs ?? []) {
      if (attr.name && !names.includes(attr.name)) {
        names.push(attr.name)
      }
    }
  }
  return names
})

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

function skuSpecValue(sku: PortalSkuVO, name: string) {
  const attr = (sku.specAttrs ?? []).find((item) => item.name === name)
  return attr?.value || '—'
}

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

function changeQuantity(delta: number) {
  const next = quantity.value + delta
  if (next < 1 || next > 99) {
    return
  }
  quantity.value = next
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
  return value === null || value === undefined ? '暂无报价' : `¥${Number(value).toFixed(2)}`
}

/** 封面占位文案：避免把 cover-1 这类占位编码直接暴露给用户 */
function coverLabel() {
  const text = (detail.value?.coverPlaceholder || '').trim()
  if (!text || /^cover[-_\s]?\d+$/i.test(text)) {
    return detail.value?.categoryName || '商品展示'
  }
  return text
}

watch(() => route.params.spuId, loadDetail)
onMounted(loadDetail)
</script>

<template>
  <div class="detail-page">
    <button type="button" class="back-link" @click="router.push('/portal')">
      <svg class="back-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
        <path d="m15 5-7 7 7 7" />
      </svg>
      返回商品列表
    </button>

    <!-- 详情骨架屏 -->
    <div v-if="loading" class="detail-skeleton" aria-busy="true" aria-label="正在加载商品详情">
      <div class="skeleton-gallery skeleton-block"></div>
      <div class="skeleton-panel">
        <div class="skeleton-line w-80"></div>
        <div class="skeleton-line w-45"></div>
        <div class="skeleton-line skeleton-price"></div>
        <div class="skeleton-sku-grid">
          <div class="skeleton-sku skeleton-block"></div>
          <div class="skeleton-sku skeleton-block"></div>
        </div>
        <div class="skeleton-line skeleton-btn"></div>
      </div>
    </div>

    <template v-else-if="detail">
      <nav class="breadcrumb" aria-label="面包屑">
        <router-link to="/portal">首页</router-link>
        <span class="sep" aria-hidden="true">/</span>
        <router-link :to="`/portal?categoryId=${detail.categoryId}`">
          {{ detail.categoryName || '全部商品' }}
        </router-link>
        <span class="sep" aria-hidden="true">/</span>
        <span class="current" aria-current="page">商品详情</span>
      </nav>

      <div class="detail-layout">
        <!-- 左侧 / 移动端顶部：商品封面 -->
        <section class="detail-gallery" aria-label="商品图片">
          <div class="cover-card">
            <div class="cover-visual">
              <span class="cover-icon" aria-hidden="true">
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round">
                  <path d="M4 7.5A2.5 2.5 0 0 1 6.5 5h11A2.5 2.5 0 0 1 20 7.5v9a2.5 2.5 0 0 1-2.5 2.5h-11A2.5 2.5 0 0 1 4 16.5v-9Z" />
                  <circle cx="9" cy="10" r="1.5" />
                  <path d="m5.5 16 4.2-4.2a1 1 0 0 1 1.4 0l2.4 2.4 1.5-1.5a1 1 0 0 1 1.4 0L20 16" />
                </svg>
              </span>
              <span class="cover-text">{{ coverLabel() }}</span>
            </div>
          </div>
        </section>

        <!-- 右侧 / 移动端中部：购买信息 -->
        <aside class="purchase-panel" aria-label="购买信息">
          <div class="purchase-head">
            <h1 class="detail-name">{{ detail.spuName }}</h1>
            <p v-if="detail.subtitle" class="detail-subtitle">{{ detail.subtitle }}</p>
            <div class="detail-tags">
              <span class="detail-tag">{{ detail.categoryName || '未分类' }}</span>
              <span v-if="detail.skus.length" class="detail-tag">
                {{ detail.skus.length }} 个规格可选
              </span>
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
            <div class="section-label">选择规格</div>
            <p v-if="!detail.skus.length" class="empty-inline">暂无上架规格</p>
            <div v-else class="sku-list" role="radiogroup" aria-label="商品规格">
              <button
                v-for="sku in detail.skus"
                :key="sku.id"
                type="button"
                role="radio"
                class="sku-item"
                :class="{ 'is-active': selectedSkuId === sku.id }"
                :aria-checked="selectedSkuId === sku.id"
                @click="selectSku(sku.id)"
              >
                <span class="sku-spec">{{ sku.specName || sku.skuName }}</span>
                <span class="sku-price">{{ formatPrice(sku.price) }}</span>
                <span v-if="selectedSkuId === sku.id" class="sku-check" aria-hidden="true">
                  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round">
                    <path d="m5 12.5 4.5 4.5L19 7.5" />
                  </svg>
                </span>
              </button>
            </div>
          </div>

          <div v-if="detail.skus.length" class="quantity-row">
            <span class="quantity-label">购买数量</span>
            <div class="qty-stepper">
              <button
                type="button"
                class="qty-btn"
                :disabled="quantity <= 1"
                aria-label="减少数量"
                @click="changeQuantity(-1)"
              >
                −
              </button>
              <span class="qty-value" aria-live="polite">{{ quantity }}</span>
              <button
                type="button"
                class="qty-btn"
                :disabled="quantity >= 99"
                aria-label="增加数量"
                @click="changeQuantity(1)"
              >
                +
              </button>
            </div>
          </div>

          <div class="buy-row">
            <button
              type="button"
              class="btn-outline"
              :disabled="addingToCart"
              @click="addToCart"
            >
              <span v-if="addingToCart" class="btn-spinner" aria-hidden="true"></span>
              {{ addingToCart ? '加入中…' : '加入购物车' }}
            </button>
            <button type="button" class="btn-primary" @click="buyNow">立即购买</button>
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

        <!-- 左侧下方 / 移动端底部：版本差异与详情折叠区 -->
        <section class="detail-info" aria-label="商品详情与参数">
          <div v-if="detail.skus.length > 1" class="info-card">
            <h2 class="section-heading">版本差异</h2>
            <p class="diff-hint">左右滑动查看完整对比</p>
            <div class="diff-table-wrap">
              <table class="diff-table">
                <thead>
                  <tr>
                    <th scope="col">版本</th>
                    <th v-for="attrName in specAttrNames" :key="attrName" scope="col">
                      {{ attrName }}
                    </th>
                    <th scope="col">价格</th>
                  </tr>
                </thead>
                <tbody>
                  <tr
                    v-for="sku in detail.skus"
                    :key="sku.id"
                    :class="{ 'is-selected': selectedSkuId === sku.id }"
                    @click="selectSku(sku.id)"
                  >
                    <td>
                      <span class="diff-spec">{{ sku.specName || sku.skuName }}</span>
                      <span v-if="selectedSkuId === sku.id" class="diff-current">当前</span>
                    </td>
                    <td v-for="attrName in specAttrNames" :key="attrName">
                      {{ skuSpecValue(sku, attrName) }}
                    </td>
                    <td class="diff-price">{{ formatPrice(sku.price) }}</td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>

          <div class="info-card">
            <details class="detail-accordion" open>
              <summary class="accordion-head">
                <span>商品详情</span>
                <svg class="accordion-arrow" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                  <path d="m6 9 6 6 6-6" />
                </svg>
              </summary>
              <div class="accordion-body">
                <p v-for="(line, index) in descriptionLines" :key="index" class="desc-line">
                  {{ line }}
                </p>
              </div>
            </details>

            <details class="detail-accordion">
              <summary class="accordion-head">
                <span>规格参数</span>
                <svg class="accordion-arrow" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                  <path d="m6 9 6 6 6-6" />
                </svg>
              </summary>
              <div class="accordion-body">
                <div v-if="specAttrs.length" class="param-grid">
                  <div v-for="attr in specAttrs" :key="attr.name" class="param-item">
                    <span class="param-label">{{ attr.name }}</span>
                    <span class="param-value">{{ attr.value }}</span>
                  </div>
                </div>
                <p v-else class="empty-inline">该规格暂未维护规格属性</p>
              </div>
            </details>
          </div>
        </section>
      </div>

      <!-- 移动端底部固定购买栏（位于底部 Tab 之上） -->
      <div class="mobile-buy-bar">
        <div class="mobile-buy-price">
          <span class="mobile-buy-label">当前价</span>
          <span class="mobile-buy-amount">{{ formatPrice(displayPrice) }}</span>
        </div>
        <div class="mobile-buy-actions">
          <button
            type="button"
            class="btn-outline mobile-btn"
            :disabled="addingToCart"
            @click="addToCart"
          >
            {{ addingToCart ? '加入中…' : '加入购物车' }}
          </button>
          <button type="button" class="btn-primary mobile-btn" @click="buyNow">
            立即购买
          </button>
        </div>
      </div>
    </template>

    <div v-else class="state-panel">
      <span class="state-icon" aria-hidden="true">
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
          <path d="M5.5 8.5h13l1 10.5h-15l1-10.5Z" />
          <path d="M9 8.5V7a3 3 0 0 1 6 0v1.5" />
        </svg>
      </span>
      <h2 class="state-title">商品不存在或已下架</h2>
      <p class="state-desc">该商品可能已下架，去看看其他商品吧。</p>
      <button type="button" class="btn-primary state-btn" @click="router.push('/portal')">
        返回商城
      </button>
    </div>
  </div>
</template>

<style scoped>
.detail-page {
  min-width: 0;
}

.back-link {
  display: none;
  align-items: center;
  gap: 4px;
  min-height: 36px;
  margin-bottom: 14px;
  padding: 0 4px;
  border: none;
  border-radius: var(--radius-xs);
  background: transparent;
  color: var(--color-text-2);
  font-size: var(--text-base);
  cursor: pointer;
  transition: color var(--dur-fast) var(--ease-out);
}

.breadcrumb {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 14px;
  font-size: var(--text-sm);
  color: var(--color-text-3);
}

.breadcrumb a {
  color: var(--color-text-2);
  text-decoration: none;
}

.breadcrumb a:hover {
  color: var(--portal-brand-ink);
}

.breadcrumb .sep {
  color: var(--color-text-3);
}

.breadcrumb .current {
  color: var(--color-text-1);
  font-weight: 500;
}

.back-link:hover {
  color: var(--portal-brand-ink);
}

.back-icon {
  width: 18px;
  height: 18px;
}

.detail-layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 380px;
  grid-template-areas:
    'gallery panel'
    'info panel';
  align-items: start;
  gap: 16px 20px;
}

.detail-gallery {
  grid-area: gallery;
  min-width: 0;
}

.purchase-panel {
  grid-area: panel;
  position: sticky;
  top: 84px;
  min-width: 0;
  padding: 20px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-bg-surface);
}

.detail-info {
  grid-area: info;
  display: flex;
  flex-direction: column;
  gap: 16px;
  min-width: 0;
}

/* ---------- 封面占位 ---------- */
.cover-card {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 16px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-bg-surface);
}

.cover-visual {
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  width: 100%;
  aspect-ratio: 16 / 10;
  max-height: 440px;
  padding: 16px;
  overflow: hidden;
  border-radius: var(--radius-sm);
  background: linear-gradient(135deg, var(--color-placeholder-bg) 0%, #f7fbfb 100%);
}

.cover-icon {
  position: relative;
  display: inline-flex;
  color: var(--portal-brand-ink);
  opacity: 0.42;
}

.cover-icon svg {
  width: 48px;
  height: 48px;
}

.cover-visual::before {
  content: '';
  position: absolute;
  inset: 0;
  background-image: radial-gradient(rgba(11, 124, 134, 0.16) 1px, transparent 1px);
  background-size: 16px 16px;
  opacity: 0.55;
}

.cover-text {
  position: relative;
  max-width: 90%;
  padding: 8px 18px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-pill);
  background: rgba(255, 255, 255, 0.88);
  color: var(--color-placeholder-fg);
  font-size: var(--text-md);
  font-weight: 600;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

/* ---------- 购买面板 ---------- */
.purchase-head {
  margin-bottom: 14px;
}

.detail-name {
  margin: 0 0 6px;
  font-size: 22px;
  line-height: 1.35;
  font-weight: 700;
  color: var(--color-text-1);
  overflow-wrap: anywhere;
}

.detail-subtitle {
  margin: 0 0 10px;
  font-size: var(--text-base);
  line-height: 1.55;
  color: var(--color-text-2);
  overflow-wrap: anywhere;
}

.detail-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.detail-tag {
  padding: 2px 10px;
  border-radius: var(--radius-xs);
  background: var(--color-bg-subtle);
  color: var(--color-text-2);
  font-size: var(--text-xs);
  line-height: 1.6;
}

.price-box {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: 8px;
  padding: 12px 14px;
  margin-bottom: 16px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  background: var(--color-bg-subtle);
}

.price-label {
  font-size: var(--text-xs);
  color: var(--color-text-3);
}

.price-value {
  font-size: var(--text-price-lg);
  line-height: 1.2;
  font-weight: 700;
  color: var(--portal-brand-ink);
  font-variant-numeric: tabular-nums;
}

.price-spec {
  font-size: var(--text-xs);
  color: var(--color-text-3);
}

.panel-section {
  margin-bottom: 16px;
}

.section-label {
  margin-bottom: 8px;
  font-size: var(--text-sm);
  font-weight: 600;
  color: var(--color-text-1);
}

.sku-list {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
}

.sku-item {
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
  min-width: 0;
  min-height: 56px;
  padding: 10px 30px 10px 12px;
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  background: var(--color-bg-surface);
  cursor: pointer;
  text-align: left;
  transition:
    border-color var(--dur-fast) var(--ease-out),
    background-color var(--dur-fast) var(--ease-out);
}

.sku-item:hover {
  border-color: var(--portal-brand-border);
}

.sku-item.is-active {
  border-color: var(--portal-brand);
  background: var(--portal-brand-soft);
}

.sku-spec {
  max-width: 100%;
  font-size: var(--text-base);
  font-weight: 600;
  color: var(--color-text-1);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.sku-price {
  font-size: var(--text-sm);
  font-weight: 600;
  color: var(--portal-brand-ink);
  font-variant-numeric: tabular-nums;
}

.sku-check {
  position: absolute;
  top: 8px;
  right: 8px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 18px;
  height: 18px;
  border-radius: 50%;
  background: var(--portal-brand);
  color: #fff;
}

.sku-check svg {
  width: 12px;
  height: 12px;
}

.quantity-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 16px;
}

.quantity-label {
  font-size: var(--text-base);
  color: var(--color-text-2);
}

.qty-stepper {
  display: inline-flex;
  align-items: center;
  overflow: hidden;
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  background: var(--color-bg-surface);
}

.qty-btn {
  width: 36px;
  height: 36px;
  border: none;
  background: var(--color-bg-subtle);
  font-size: 18px;
  line-height: 1;
  color: var(--color-text-1);
  cursor: pointer;
  transition: background-color var(--dur-fast) var(--ease-out);
}

.qty-btn:hover:not(:disabled) {
  background: var(--color-border);
}

.qty-btn:disabled {
  color: var(--color-text-disabled);
  cursor: not-allowed;
}

.qty-value {
  min-width: 44px;
  text-align: center;
  font-size: var(--text-base);
  font-weight: 600;
  color: var(--color-text-1);
  font-variant-numeric: tabular-nums;
}

.buy-row {
  display: flex;
  gap: 10px;
  margin-bottom: 16px;
}

.btn-primary,
.btn-outline {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  min-height: 46px;
  padding: 0 18px;
  border-radius: var(--radius-sm);
  font-size: var(--text-md);
  font-weight: 600;
  cursor: pointer;
  transition:
    background-color var(--dur-fast) var(--ease-out),
    border-color var(--dur-fast) var(--ease-out),
    transform 90ms var(--ease-out);
}

.btn-primary {
  border: 1px solid var(--portal-brand);
  background: var(--portal-brand);
  color: #fff;
}

.btn-primary:hover {
  background: var(--portal-brand-hover);
  border-color: var(--portal-brand-hover);
}

.btn-outline {
  border: 1px solid var(--portal-brand);
  background: var(--color-bg-surface);
  color: var(--portal-brand-ink);
}

.btn-outline:hover:not(:disabled) {
  background: var(--portal-brand-soft);
}

.btn-primary:active,
.btn-outline:active:not(:disabled) {
  transform: scale(0.985);
}

.btn-primary:disabled,
.btn-outline:disabled {
  opacity: 0.65;
  cursor: not-allowed;
}

.buy-row .btn-primary,
.buy-row .btn-outline {
  flex: 1;
  min-width: 0;
}

.btn-spinner {
  width: 14px;
  height: 14px;
  border: 2px solid rgba(11, 124, 134, 0.25);
  border-top-color: currentColor;
  border-radius: 50%;
  animation: btn-spin 0.8s linear infinite;
}

@keyframes btn-spin {
  to {
    transform: rotate(360deg);
  }
}

.service-box {
  padding-top: 14px;
  border-top: 1px solid var(--color-border);
}

.service-title {
  margin-bottom: 8px;
  font-size: var(--text-sm);
  font-weight: 600;
  color: var(--color-text-1);
}

.service-list {
  margin: 0;
  padding-left: 18px;
  font-size: var(--text-sm);
  line-height: 1.7;
  color: var(--color-text-3);
}

/* ---------- 详情 / 参数 / 版本差异 ---------- */
.info-card {
  padding: 18px 20px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-bg-surface);
}

.section-heading {
  margin: 0 0 12px;
  font-size: var(--text-lg);
  font-weight: 600;
  color: var(--color-text-1);
}

.diff-hint {
  display: none;
}

.diff-table-wrap {
  overflow-x: auto;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
}

.diff-table {
  width: max-content;
  min-width: 100%;
  border-collapse: collapse;
  font-size: var(--text-sm);
  font-variant-numeric: tabular-nums;
}

.diff-table th,
.diff-table td {
  padding: 10px 12px;
  border-bottom: 1px solid var(--color-border);
  text-align: left;
  vertical-align: middle;
  color: var(--color-text-2);
  white-space: nowrap;
}

.diff-table th {
  background: var(--color-bg-subtle);
  font-size: var(--text-sm);
  font-weight: 600;
  color: var(--color-text-2);
  white-space: nowrap;
}

.diff-table tbody tr {
  cursor: pointer;
  transition: background-color var(--dur-fast) var(--ease-out);
}

.diff-table tbody tr:last-child td {
  border-bottom: none;
}

.diff-table tbody tr:hover {
  background: var(--color-bg-hover);
}

.diff-table tbody tr.is-selected {
  background: var(--portal-brand-soft);
}

.diff-spec {
  font-weight: 600;
  color: var(--color-text-1);
  white-space: nowrap;
}

.diff-current {
  display: inline-flex;
  align-items: center;
  margin-left: 6px;
  padding: 0 6px;
  border-radius: var(--radius-xs);
  background: var(--portal-brand);
  color: #fff;
  font-size: 11px;
  font-weight: 600;
  line-height: 1.6;
  white-space: nowrap;
  vertical-align: middle;
}

.diff-price {
  font-weight: 700;
  color: var(--portal-brand-ink);
  white-space: nowrap;
}

.detail-accordion + .detail-accordion {
  border-top: 1px solid var(--color-border);
}

.accordion-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  min-height: 48px;
  padding: 4px 0;
  list-style: none;
  font-size: var(--text-lg);
  font-weight: 600;
  color: var(--color-text-1);
  cursor: pointer;
  user-select: none;
}

.accordion-head::-webkit-details-marker {
  display: none;
}

.accordion-arrow {
  width: 18px;
  height: 18px;
  flex-shrink: 0;
  color: var(--color-text-3);
  transition: transform var(--dur-base) var(--ease-out);
}

.detail-accordion[open] .accordion-arrow {
  transform: rotate(180deg);
}

.accordion-body {
  padding: 4px 0 14px;
}

.desc-line {
  margin: 0;
  font-size: var(--text-base);
  line-height: 1.8;
  color: var(--color-text-2);
  overflow-wrap: anywhere;
}

.desc-line + .desc-line {
  margin-top: 4px;
}

.param-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  overflow: hidden;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
}

.param-item {
  display: flex;
  min-width: 0;
  border-bottom: 1px solid var(--color-border);
}

.param-item:nth-child(odd) {
  border-right: 1px solid var(--color-border);
}

.param-label {
  flex: 0 0 112px;
  padding: 10px 12px;
  background: var(--color-bg-subtle);
  font-size: var(--text-sm);
  color: var(--color-text-3);
  overflow-wrap: anywhere;
}

.param-value {
  flex: 1;
  min-width: 0;
  padding: 10px 12px;
  font-size: var(--text-sm);
  color: var(--color-text-1);
  overflow-wrap: anywhere;
}

.empty-inline {
  margin: 0;
  font-size: var(--text-sm);
  color: var(--color-text-3);
}

/* ---------- 移动端底栏（PC 隐藏） ---------- */
.mobile-buy-bar {
  display: none;
}

/* ---------- 骨架屏 ---------- */
.detail-skeleton {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 380px;
  gap: 20px;
  align-items: start;
}

.skeleton-block,
.skeleton-line {
  background: linear-gradient(90deg, #edf1f2 25%, #f7fafa 50%, #edf1f2 75%);
  background-size: 200% 100%;
  animation: skeleton-shimmer 1.4s linear infinite;
  border-radius: var(--radius-sm);
}

.skeleton-gallery {
  aspect-ratio: 16 / 10;
  max-height: 440px;
  width: 100%;
}

.skeleton-panel {
  padding: 20px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-bg-surface);
}

.skeleton-line {
  height: 14px;
}

.skeleton-line + .skeleton-line {
  margin-top: 12px;
}

.skeleton-price {
  height: 36px;
  margin-top: 20px;
}

.skeleton-sku-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
  margin-top: 20px;
}

.skeleton-sku {
  height: 56px;
}

.skeleton-btn {
  height: 46px;
  margin-top: 20px;
}

.w-80 {
  width: 80%;
}

.w-45 {
  width: 45%;
}

@keyframes skeleton-shimmer {
  from {
    background-position: 200% 0;
  }
  to {
    background-position: -200% 0;
  }
}

/* ---------- 空状态 ---------- */
.state-panel {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  min-height: 280px;
  padding: 40px 16px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-bg-surface);
  text-align: center;
}

.state-icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 56px;
  height: 56px;
  margin-bottom: 14px;
  border-radius: var(--radius-pill);
  background: var(--portal-brand-soft);
  color: var(--portal-brand-ink);
}

.state-icon svg {
  width: 26px;
  height: 26px;
}

.state-title {
  margin: 0;
  font-size: var(--text-lg);
  font-weight: 600;
  color: var(--color-text-1);
}

.state-desc {
  margin: 6px 0 0;
  font-size: var(--text-base);
  color: var(--color-text-3);
}

.state-btn {
  margin-top: 18px;
}

@media (max-width: 900px) {
  .detail-layout,
  .detail-skeleton {
    grid-template-columns: minmax(0, 1fr) 340px;
  }
}

@media (max-width: 767px) {
  .detail-page {
    padding-bottom: calc(84px + env(safe-area-inset-bottom));
  }

  .back-link {
    display: inline-flex;
    min-height: 44px;
    margin-bottom: 8px;
  }

  .breadcrumb {
    display: none;
  }

  .detail-layout {
    grid-template-columns: minmax(0, 1fr);
    grid-template-areas:
      'gallery'
      'panel'
      'info';
    gap: 12px;
  }

  .cover-card {
    padding: 10px;
  }

  .cover-visual {
    aspect-ratio: 4 / 3;
    max-height: 260px;
  }

  .cover-text {
    font-size: var(--text-base);
  }

  .purchase-panel {
    position: static;
    max-height: none;
    overflow: visible;
    padding: 14px;
  }

  .detail-name {
    font-size: var(--text-xl);
  }

  .price-value {
    font-size: var(--text-price);
  }

  .sku-item {
    min-height: 60px;
    padding: 10px 28px 10px 10px;
  }

  .qty-btn {
    width: 44px;
    height: 44px;
  }

  .qty-value {
    min-width: 42px;
  }

  .buy-row {
    display: none;
  }

  .info-card {
    padding: 14px;
  }

  .diff-hint {
    display: block;
    margin: -6px 0 8px;
    font-size: var(--text-xs);
    color: var(--color-text-3);
  }

  .diff-table th:first-child,
  .diff-table td:first-child {
    position: sticky;
    left: 0;
    z-index: 1;
    background: var(--color-bg-surface);
    box-shadow: 1px 0 0 var(--color-border);
  }

  .diff-table th:first-child {
    background: var(--color-bg-subtle);
  }

  .diff-table tbody tr:hover td:first-child {
    background: var(--color-bg-hover);
  }

  .diff-table tbody tr.is-selected td:first-child {
    background: var(--portal-brand-soft);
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

  .mobile-buy-bar {
    position: fixed;
    right: 0;
    bottom: 0;
    left: 0;
    z-index: var(--z-actionbar);
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 10px;
    padding: 8px 12px calc(8px + env(safe-area-inset-bottom));
    border-top: 1px solid var(--color-border);
    background: var(--color-bg-surface);
    box-shadow: 0 -2px 10px rgba(16, 24, 40, 0.06);
  }

  .mobile-buy-price {
    display: flex;
    flex-direction: column;
    min-width: 0;
  }

  .mobile-buy-label {
    font-size: 11px;
    color: var(--color-text-3);
  }

  .mobile-buy-amount {
    font-size: 18px;
    font-weight: 700;
    color: var(--portal-brand-ink);
    font-variant-numeric: tabular-nums;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }

  .mobile-buy-actions {
    display: flex;
    align-items: center;
    flex-shrink: 0;
    gap: 8px;
  }

  .mobile-btn {
    min-height: 44px;
    min-width: 96px;
    padding: 0 12px;
    font-size: var(--text-base);
    white-space: nowrap;
  }

  .detail-skeleton {
    grid-template-columns: minmax(0, 1fr);
    gap: 12px;
  }

  .skeleton-gallery {
    aspect-ratio: 4 / 3;
    max-height: 260px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .skeleton-block,
  .skeleton-line,
  .btn-spinner {
    animation: none;
  }

  .accordion-arrow,
  .sku-item,
  .qty-btn,
  .btn-primary,
  .btn-outline {
    transition: none;
  }

  .btn-primary:active,
  .btn-outline:active:not(:disabled) {
    transform: none;
  }
}
</style>
