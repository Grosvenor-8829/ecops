<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { listPortalCategories, pagePortalProducts } from '../../api/portal'
import type { PortalCategoryVO, PortalProductVO } from '../../api/portal'

const route = useRoute()
const router = useRouter()

const categories = ref<PortalCategoryVO[]>([])
const keyword = ref('')
const selectedCategoryId = ref<number | null>(null)
const records = ref<PortalProductVO[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = 12
const loading = ref(false)
const loadingMore = ref(false)
const loadError = ref(false)
const sentinelRef = ref<HTMLElement | null>(null)

let observer: IntersectionObserver | null = null
let requestSeq = 0

const hasMore = computed(() => records.value.length < total.value)

const heading = computed(() => {
  if (keyword.value) {
    return `搜索「${keyword.value}」`
  }
  const selected = categories.value.find((item) => item.id === selectedCategoryId.value)
  return selected ? selected.name : '精选商品'
})

const categoryDrawerOpen = computed(() => route.query.categories === '1')

const selectedCategoryName = computed(
  () => categories.value.find((item) => item.id === selectedCategoryId.value)?.name ?? '',
)

const showBackTop = ref(false)

function readQuery() {
  keyword.value = typeof route.query.keyword === 'string' ? route.query.keyword.trim() : ''
  const categoryId = Number(route.query.categoryId)
  selectedCategoryId.value = Number.isInteger(categoryId) && categoryId > 0 ? categoryId : null
}

function buildQuery(options: { categoryId?: number | null; withCategories?: boolean } = {}) {
  const query: Record<string, string> = {}
  if (keyword.value) {
    query.keyword = keyword.value
  }
  const categoryId =
    options.categoryId === undefined ? selectedCategoryId.value : options.categoryId
  if (categoryId) {
    query.categoryId = String(categoryId)
  }
  if (options.withCategories) {
    query.categories = '1'
  }
  return query
}

async function loadCategories() {
  try {
    categories.value = await listPortalCategories()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载分类失败')
  }
}

async function fetchPage(reset: boolean) {
  if (reset) {
    loading.value = true
    loadingMore.value = false
    pageNum.value = 1
    records.value = []
    total.value = 0
    loadError.value = false
  } else {
    loadingMore.value = true
    loadError.value = false
  }
  const seq = ++requestSeq
  try {
    const result = await pagePortalProducts({
      pageNum: pageNum.value,
      pageSize,
      categoryId: selectedCategoryId.value ?? undefined,
      keyword: keyword.value || undefined,
    })
    if (seq !== requestSeq) {
      return
    }
    records.value = reset ? result.records : [...records.value, ...result.records]
    total.value = result.total
    loadError.value = false
  } catch (error) {
    if (seq !== requestSeq) {
      return
    }
    if (reset) {
      records.value = []
      total.value = 0
    }
    loadError.value = true
    ElMessage.error(error instanceof Error ? error.message : '加载商品失败')
  } finally {
    if (seq === requestSeq) {
      loading.value = false
      loadingMore.value = false
      nextTick(() => {
        if (seq === requestSeq) {
          maybeLoadMore()
        }
      })
    }
  }
}

/**
 * 首屏或追加后哨兵仍在视口内时，IntersectionObserver 不会再次触发，
 * 这里主动检查一次，保证内容不足一屏时也能继续加载。
 */
function maybeLoadMore() {
  if (!hasMore.value || loading.value || loadingMore.value || loadError.value) {
    return
  }
  const el = sentinelRef.value
  if (el && el.getBoundingClientRect().top <= window.innerHeight + 240) {
    loadMore()
  }
}

function loadMore() {
  if (loading.value || loadingMore.value || loadError.value || !hasMore.value) {
    return
  }
  pageNum.value += 1
  fetchPage(false)
}

function retryLoad() {
  if (records.value.length === 0) {
    fetchPage(true)
  } else {
    fetchPage(false)
  }
}

function setupObserver() {
  if (observer) {
    observer.disconnect()
  }
  observer = new IntersectionObserver(
    (entries) => {
      if (entries.some((entry) => entry.isIntersecting)) {
        loadMore()
      }
    },
    { rootMargin: '240px 0px' },
  )
  if (sentinelRef.value) {
    observer.observe(sentinelRef.value)
  }
}

function selectCategory(categoryId: number | null) {
  if (selectedCategoryId.value === categoryId) {
    // 抽屉打开时重复点击当前分类，也要关闭抽屉
    if (categoryDrawerOpen.value) {
      router.replace({ path: '/portal', query: buildQuery() })
    }
    return
  }
  router.push({ path: '/portal', query: buildQuery({ categoryId }) })
}

function clearSearch() {
  if (!keyword.value && !categoryDrawerOpen.value) {
    return
  }
  const query: Record<string, string> = {}
  if (selectedCategoryId.value) {
    query.categoryId = String(selectedCategoryId.value)
  }
  router.push({ path: '/portal', query })
}

function clearAllFilters() {
  router.push({ path: '/portal' })
}

function closeCategoryDrawer() {
  if (!categoryDrawerOpen.value) {
    return
  }
  router.replace({ path: '/portal', query: buildQuery() })
}

function handleKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape' && categoryDrawerOpen.value) {
    closeCategoryDrawer()
  }
}

function priceInt(value: number | null) {
  if (value === null || value === undefined) {
    return ''
  }
  const [intPart] = Number(value).toFixed(2).split('.')
  return intPart.replace(/\B(?=(\d{3})+(?!\d))/g, ',')
}

function priceDec(value: number | null) {
  if (value === null || value === undefined) {
    return '00'
  }
  const [, decPart] = Number(value).toFixed(2).split('.')
  return decPart ?? '00'
}

function clearCategory() {
  if (!selectedCategoryId.value) {
    return
  }
  const query: Record<string, string> = {}
  if (keyword.value) {
    query.keyword = keyword.value
  }
  router.push({ path: '/portal', query })
}

function handleScroll() {
  showBackTop.value = window.scrollY > 600 && records.value.length > 0
}

function scrollToTop() {
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

/** 封面占位文案：避免把 cover-1 这类占位编码直接展示给用户 */
function coverLabel(item: PortalProductVO) {
  const text = (item.coverPlaceholder || '').trim()
  if (!text || /^cover[-_\s]?\d+$/i.test(text)) {
    return item.categoryName || '商品展示'
  }
  return text
}

watch(
  () => [route.query.keyword, route.query.categoryId],
  () => {
    const nextKeyword =
      typeof route.query.keyword === 'string' ? route.query.keyword.trim() : ''
    const rawCategoryId = Number(route.query.categoryId)
    const nextCategoryId =
      Number.isInteger(rawCategoryId) && rawCategoryId > 0 ? rawCategoryId : null
    // 仅打开/关闭分类抽屉（categories 参数）时不重复请求商品
    if (nextKeyword === keyword.value && nextCategoryId === selectedCategoryId.value) {
      return
    }
    readQuery()
    fetchPage(true)
  },
)

watch(categoryDrawerOpen, (open) => {
  document.body.style.overflow = open ? 'hidden' : ''
})

onMounted(() => {
  readQuery()
  loadCategories()
  fetchPage(true)
  nextTick(setupObserver)
  window.addEventListener('keydown', handleKeydown)
  window.addEventListener('scroll', handleScroll, { passive: true })
})

onBeforeUnmount(() => {
  if (observer) {
    observer.disconnect()
    observer = null
  }
  requestSeq += 1
  window.removeEventListener('keydown', handleKeydown)
  window.removeEventListener('scroll', handleScroll)
  document.body.style.overflow = ''
})
</script>

<template>
  <div class="home">
    <section class="home-top" aria-label="商品筛选">
      <div class="category-bar" role="tablist" aria-label="商品分类">
        <button
          type="button"
          role="tab"
          class="category-chip"
          :class="{ 'is-active': selectedCategoryId === null }"
          :aria-selected="selectedCategoryId === null"
          @click="selectCategory(null)"
        >
          全部
        </button>
        <button
          v-for="category in categories"
          :key="category.id"
          type="button"
          role="tab"
          class="category-chip"
          :class="{ 'is-active': selectedCategoryId === category.id }"
          :aria-selected="selectedCategoryId === category.id"
          @click="selectCategory(category.id)"
        >
          {{ category.name }}
          <span class="category-count">{{ category.productCount }}</span>
        </button>
      </div>

      <div class="home-header">
        <div class="home-heading">
          <h1 class="home-title">{{ heading }}</h1>
          <p v-if="loading" class="home-meta">正在加载商品…</p>
          <p v-else-if="!loadError" class="home-meta">共 {{ total }} 件商品</p>
        </div>
        <div v-if="keyword || selectedCategoryName" class="active-filters" aria-label="当前筛选条件">
          <button v-if="keyword" type="button" class="filter-chip" @click="clearSearch">
            <span class="filter-chip-text">搜索：{{ keyword }}</span>
            <svg class="filter-chip-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true">
              <path d="M6 6l12 12M18 6 6 18" />
            </svg>
          </button>
          <button
            v-if="selectedCategoryName"
            type="button"
            class="filter-chip"
            @click="clearCategory"
          >
            <span class="filter-chip-text">分类：{{ selectedCategoryName }}</span>
            <svg class="filter-chip-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true">
              <path d="M6 6l12 12M18 6 6 18" />
            </svg>
          </button>
          <button
            v-if="keyword && selectedCategoryName"
            type="button"
            class="filter-clear"
            @click="clearAllFilters"
          >
            清除全部
          </button>
        </div>
      </div>
    </section>

    <!-- 首次加载失败 -->
    <div v-if="loadError && !records.length && !loading" class="state-panel error-state" role="alert">
      <span class="state-icon" aria-hidden="true">
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
          <circle cx="12" cy="12" r="9" />
          <path d="M12 7.5v5.5M12 16.5h.01" />
        </svg>
      </span>
      <h2 class="state-title">商品加载失败</h2>
      <p class="state-desc">网络可能开小差了，请重新加载。</p>
      <button type="button" class="state-btn" @click="retryLoad">重新加载</button>
    </div>

    <div v-else class="product-grid" :aria-busy="loading || loadingMore">
      <!-- 首次加载骨架屏 -->
      <template v-if="loading && !records.length">
        <div v-for="n in 10" :key="`skeleton-${n}`" class="product-card skeleton-card" aria-hidden="true">
          <div class="product-cover skeleton-block"></div>
          <div class="product-body">
            <div class="skeleton-line w-85"></div>
            <div class="skeleton-line w-55"></div>
            <div class="skeleton-footer">
              <div class="skeleton-line w-35 skeleton-price"></div>
              <div class="skeleton-line w-25"></div>
            </div>
          </div>
        </div>
      </template>

      <!-- 空状态 -->
      <div v-else-if="!records.length && !loading" class="state-panel empty-state">
        <span class="state-icon" aria-hidden="true">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
            <circle cx="11" cy="11" r="7" />
            <path d="m20 20-3.6-3.6" />
          </svg>
        </span>
        <h2 class="state-title">{{ keyword ? '没有找到相关商品' : '暂无上架商品' }}</h2>
        <p class="state-desc">
          {{
            keyword
              ? `未找到与「${keyword}」匹配的商品，试试更换关键词或查看全部商品。`
              : '商品正在上架中，请稍后再来看看。'
          }}
        </p>
        <button
          v-if="keyword || selectedCategoryId"
          type="button"
          class="state-btn ghost"
          @click="clearAllFilters"
        >
          查看全部商品
        </button>
      </div>

      <!-- 商品卡片 -->
      <template v-else>
        <router-link
          v-for="item in records"
          :key="item.id"
          :to="`/portal/products/${item.id}`"
          class="product-card"
          :aria-label="`查看商品：${item.spuName}`"
        >
          <div class="product-cover">
            <span class="product-cover-icon" aria-hidden="true">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round">
                <path d="M4 7.5A2.5 2.5 0 0 1 6.5 5h11A2.5 2.5 0 0 1 20 7.5v9a2.5 2.5 0 0 1-2.5 2.5h-11A2.5 2.5 0 0 1 4 16.5v-9Z" />
                <circle cx="9" cy="10" r="1.5" />
                <path d="m5.5 16 4.2-4.2a1 1 0 0 1 1.4 0l2.4 2.4 1.5-1.5a1 1 0 0 1 1.4 0L20 16" />
              </svg>
            </span>
            <span class="product-cover-text">{{ coverLabel(item) }}</span>
          </div>
          <div class="product-body">
            <h3 class="product-name">{{ item.spuName }}</h3>
            <p class="product-subtitle">{{ item.subtitle || item.categoryName || '精选商品' }}</p>
            <div class="product-footer">
              <span v-if="item.minPrice !== null" class="product-price">
                <span class="price-symbol">¥</span><span class="price-int">{{ priceInt(item.minPrice) }}</span><span class="price-dec">.{{ priceDec(item.minPrice) }}</span>
              </span>
              <span v-else class="stock-badge">暂无报价</span>
              <span v-if="item.subtitle && item.categoryName" class="product-category">
                {{ item.categoryName }}
              </span>
            </div>
          </div>
        </router-link>

        <!-- 追加加载骨架 -->
        <template v-if="loadingMore">
          <div v-for="n in 2" :key="`more-skeleton-${n}`" class="product-card skeleton-card" aria-hidden="true">
            <div class="product-cover skeleton-block"></div>
            <div class="product-body">
              <div class="skeleton-line w-85"></div>
              <div class="skeleton-line w-55"></div>
              <div class="skeleton-footer">
                <div class="skeleton-line w-35 skeleton-price"></div>
                <div class="skeleton-line w-25"></div>
              </div>
            </div>
          </div>
        </template>
      </template>
    </div>

    <div ref="sentinelRef" class="load-more" aria-live="polite">
      <span v-if="loadingMore" class="load-loading">
        <span class="load-spinner" aria-hidden="true"></span>
        正在加载更多…
      </span>
      <button
        v-else-if="loadError && records.length"
        type="button"
        class="load-retry"
        @click="retryLoad"
      >
        加载失败，点击重试
      </button>
      <span v-else-if="records.length && !hasMore" class="load-end">
        <span class="load-end-line" aria-hidden="true"></span>
        已经到底了
        <span class="load-end-line" aria-hidden="true"></span>
      </span>
    </div>

    <!-- 回到顶部 -->
    <Transition name="back-top">
      <button v-if="showBackTop" type="button" class="back-top" aria-label="回到顶部" @click="scrollToTop">
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
          <path d="m6 14 6-6 6 6" />
        </svg>
      </button>
    </Transition>

    <!-- 移动端分类抽屉 -->
    <Teleport to="body">
      <Transition name="category-drawer">
        <div
          v-if="categoryDrawerOpen"
          class="category-overlay"
          role="dialog"
          aria-modal="true"
          aria-label="商品分类"
          @click.self="closeCategoryDrawer"
        >
          <div class="category-sheet">
            <div class="category-sheet-head">
              <h2 class="category-sheet-title">商品分类</h2>
              <button
                type="button"
                class="category-sheet-close"
                aria-label="关闭分类"
                @click="closeCategoryDrawer"
              >
                <svg class="icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true">
                  <path d="M6 6l12 12M18 6 6 18" />
                </svg>
              </button>
            </div>
            <div class="category-sheet-grid">
              <button
                type="button"
                class="category-option"
                :class="{ 'is-active': selectedCategoryId === null }"
                @click="selectCategory(null)"
              >
                <span class="category-option-name">全部商品</span>
              </button>
              <button
                v-for="category in categories"
                :key="category.id"
                type="button"
                class="category-option"
                :class="{ 'is-active': selectedCategoryId === category.id }"
                @click="selectCategory(category.id)"
              >
                <span class="category-option-name">{{ category.name }}</span>
                <span class="category-option-count">{{ category.productCount }}</span>
              </button>
            </div>
          </div>
        </div>
      </Transition>
    </Teleport>
  </div>
</template>

<style scoped>
.home {
  min-width: 0;
}

.home-top {
  margin-bottom: 16px;
}

.category-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 16px;
}

.category-chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  flex-shrink: 0;
  min-height: 36px;
  padding: 0 16px;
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

.category-count {
  font-size: 11px;
  color: var(--color-text-3);
  font-variant-numeric: tabular-nums;
}

.category-chip.is-active .category-count {
  color: var(--portal-brand-ink);
  opacity: 0.75;
}

.category-chip:hover {
  color: var(--portal-brand-ink);
  border-color: var(--portal-brand-border);
  background: var(--portal-brand-soft);
}

.category-chip.is-active {
  border-color: var(--portal-brand);
  background: var(--portal-brand-soft);
  color: var(--portal-brand-ink);
  font-weight: 600;
}

.home-header {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px 12px;
}

.active-filters {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  justify-content: flex-end;
}

.filter-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  min-height: 30px;
  max-width: 220px;
  padding: 0 10px;
  border: 1px solid var(--portal-brand-border);
  border-radius: var(--radius-pill);
  background: var(--portal-brand-soft);
  color: var(--portal-brand-ink);
  font-size: var(--text-xs);
  font-weight: 500;
  cursor: pointer;
  transition: background-color var(--dur-fast) var(--ease-out);
}

.filter-chip:hover {
  background: #dcf2f4;
}

.filter-chip-text {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.filter-chip-icon {
  width: 13px;
  height: 13px;
  flex-shrink: 0;
}

.filter-clear {
  min-height: 30px;
  padding: 0 6px;
  border: none;
  background: transparent;
  color: var(--color-text-3);
  font-size: var(--text-xs);
  cursor: pointer;
}

.filter-clear:hover {
  color: var(--portal-brand-ink);
}

.home-heading {
  min-width: 0;
}

.home-title {
  margin: 0;
  font-size: var(--text-2xl);
  line-height: 1.35;
  font-weight: 700;
  color: var(--color-text-1);
  overflow-wrap: anywhere;
}

.home-meta {
  margin: 4px 0 0;
  font-size: var(--text-sm);
  color: var(--color-text-3);
}

.home-meta-dot {
  margin: 0 4px;
}

.clear-search {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  flex-shrink: 0;
  min-height: 36px;
  padding: 0 12px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-pill);
  background: var(--color-bg-surface);
  font-size: var(--text-sm);
  color: var(--color-text-2);
  cursor: pointer;
  transition:
    color var(--dur-fast) var(--ease-out),
    border-color var(--dur-fast) var(--ease-out);
}

.clear-search:hover {
  color: var(--portal-brand-ink);
  border-color: var(--portal-brand-border);
}

.clear-search .icon {
  width: 14px;
  height: 14px;
}

/* ---------- 商品网格 ---------- */
.product-grid {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: var(--space-4);
}

.product-card {
  display: flex;
  flex-direction: column;
  min-width: 0;
  overflow: hidden;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-bg-surface);
  color: inherit;
  text-decoration: none;
  transition:
    transform var(--dur-base) var(--ease-out),
    border-color var(--dur-base) var(--ease-out),
    box-shadow var(--dur-base) var(--ease-out);
}

.product-card:focus-visible {
  border-color: var(--portal-brand);
}

.product-card:active {
  transform: scale(0.995);
}

@media (hover: hover) and (pointer: fine) {
  .product-card:hover {
    transform: translateY(-2px);
    border-color: var(--color-border-strong);
    box-shadow: var(--shadow-md);
  }

  .product-card:hover .product-cover-text {
    transform: scale(1.03);
  }
}

.product-cover {
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  aspect-ratio: 4 / 3;
  padding: 14px;
  background: linear-gradient(135deg, var(--color-placeholder-bg) 0%, #f7fbfb 100%);
  overflow: hidden;
}

.product-cover-icon {
  position: relative;
  display: inline-flex;
  color: var(--portal-brand-ink);
  opacity: 0.4;
}

.product-cover-icon svg {
  width: 30px;
  height: 30px;
}

.product-cover::before {
  content: '';
  position: absolute;
  inset: 0;
  background-image: radial-gradient(rgba(11, 124, 134, 0.16) 1px, transparent 1px);
  background-size: 14px 14px;
  opacity: 0.55;
  pointer-events: none;
}

.product-cover-text {
  position: relative;
  max-width: 100%;
  padding: 5px 12px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-pill);
  background: rgba(255, 255, 255, 0.86);
  color: var(--color-placeholder-fg);
  font-size: var(--text-sm);
  font-weight: 600;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  transition: transform var(--dur-slow) var(--ease-out);
}

.product-body {
  display: flex;
  flex-direction: column;
  flex: 1;
  padding: 12px 14px 14px;
}

.product-name {
  margin: 0;
  font-size: var(--text-md);
  font-weight: 600;
  line-height: 1.4;
  color: var(--color-text-1);
  display: -webkit-box;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
  line-clamp: 2;
  overflow: hidden;
  min-height: 2.8em;
  word-break: break-word;
}

.product-subtitle {
  margin: 4px 0 0;
  font-size: var(--text-sm);
  color: var(--color-text-3);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.product-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-top: auto;
  padding-top: 10px;
}

.product-price {
  display: inline-flex;
  align-items: baseline;
  gap: 1px;
  line-height: 1.1;
  color: var(--portal-brand-ink);
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.price-symbol {
  font-size: 12px;
  font-weight: 600;
}

.price-int {
  font-size: 20px;
  font-weight: 700;
}

.price-dec {
  font-size: 12px;
  font-weight: 600;
  opacity: 0.85;
}

.product-category {
  max-width: 52%;
  padding: 2px 8px;
  border-radius: var(--radius-xs);
  background: var(--color-bg-subtle);
  font-size: var(--text-xs);
  color: var(--color-text-3);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.stock-badge {
  padding: 2px 8px;
  border-radius: var(--radius-xs);
  background: var(--status-neutral-bg);
  border: 1px solid var(--status-neutral-border);
  font-size: var(--text-xs);
  font-weight: 500;
  color: var(--status-neutral-fg);
  white-space: nowrap;
}

/* ---------- 骨架屏 ---------- */
.skeleton-card {
  pointer-events: none;
}

.skeleton-block,
.skeleton-line {
  background: linear-gradient(90deg, #edf1f2 25%, #f7fafa 50%, #edf1f2 75%);
  background-size: 200% 100%;
  animation: skeleton-shimmer 1.4s linear infinite;
}

.skeleton-block {
  aspect-ratio: 4 / 3;
  width: 100%;
}

.skeleton-line {
  height: 12px;
  border-radius: 6px;
}

.skeleton-line + .skeleton-line {
  margin-top: 8px;
}

.skeleton-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 16px;
}

.skeleton-footer .skeleton-line + .skeleton-line {
  margin-top: 0;
}

.skeleton-price {
  height: 18px;
}

.w-85 {
  width: 85%;
}

.w-55 {
  width: 55%;
}

.w-35 {
  width: 35%;
}

.w-25 {
  width: 25%;
}

@keyframes skeleton-shimmer {
  from {
    background-position: 200% 0;
  }
  to {
    background-position: -200% 0;
  }
}

/* ---------- 状态面板 ---------- */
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
  background: var(--color-bg-subtle);
  color: var(--color-text-3);
}

.state-icon svg {
  width: 26px;
  height: 26px;
}

.error-state .state-icon {
  background: var(--portal-brand-soft);
  color: var(--portal-brand-ink);
}

.state-title {
  margin: 0;
  font-size: var(--text-lg);
  font-weight: 600;
  color: var(--color-text-1);
}

.state-desc {
  max-width: 360px;
  margin: 6px 0 0;
  font-size: var(--text-base);
  line-height: 1.6;
  color: var(--color-text-3);
  overflow-wrap: anywhere;
}

.state-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 44px;
  margin-top: 18px;
  padding: 0 20px;
  border: none;
  border-radius: var(--radius-sm);
  background: var(--portal-brand);
  color: #fff;
  font-size: var(--text-base);
  font-weight: 600;
  cursor: pointer;
  transition: background-color var(--dur-fast) var(--ease-out);
}

.state-btn:hover {
  background: var(--portal-brand-hover);
}

.state-btn.ghost {
  border: 1px solid var(--color-border-strong);
  background: var(--color-bg-surface);
  color: var(--color-text-1);
}

.state-btn.ghost:hover {
  border-color: var(--portal-brand);
  background: var(--portal-brand-soft);
  color: var(--portal-brand-ink);
}

/* ---------- 加载更多 ---------- */
.load-more {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 56px;
  margin-top: 8px;
  font-size: var(--text-sm);
  color: var(--color-text-3);
}

.load-loading {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}

.load-spinner {
  width: 14px;
  height: 14px;
  border: 2px solid var(--color-border-strong);
  border-top-color: var(--portal-brand);
  border-radius: 50%;
  animation: load-spin 0.8s linear infinite;
}

@keyframes load-spin {
  to {
    transform: rotate(360deg);
  }
}

.load-retry {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 44px;
  padding: 0 16px;
  border: 1px solid var(--portal-brand-border);
  border-radius: var(--radius-pill);
  background: var(--portal-brand-soft);
  color: var(--portal-brand-ink);
  font-size: var(--text-sm);
  font-weight: 600;
  cursor: pointer;
}

.load-end {
  display: inline-flex;
  align-items: center;
  gap: 12px;
  font-size: var(--text-sm);
  color: var(--color-text-3);
}

.load-end-line {
  width: 36px;
  height: 1px;
  background: var(--color-border);
}

/* ---------- 回到顶部 ---------- */
.back-top {
  position: fixed;
  right: 24px;
  bottom: 32px;
  z-index: 90;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 44px;
  height: 44px;
  padding: 0;
  border: 1px solid var(--color-border);
  border-radius: 50%;
  background: var(--color-bg-surface);
  color: var(--color-text-2);
  box-shadow: var(--shadow-md);
  cursor: pointer;
  transition:
    color var(--dur-fast) var(--ease-out),
    border-color var(--dur-fast) var(--ease-out);
}

.back-top:hover {
  color: var(--portal-brand-ink);
  border-color: var(--portal-brand-border);
}

.back-top svg {
  width: 20px;
  height: 20px;
}

.back-top-enter-active,
.back-top-leave-active {
  transition:
    opacity var(--dur-base) var(--ease-out),
    transform var(--dur-base) var(--ease-out);
}

.back-top-enter-from,
.back-top-leave-to {
  opacity: 0;
  transform: translateY(6px);
}

/* ---------- 分类抽屉 ---------- */
.category-overlay {
  position: fixed;
  inset: 0;
  z-index: var(--z-overlay);
  display: flex;
  align-items: flex-end;
  justify-content: center;
  background: rgba(15, 23, 28, 0.45);
}

.category-sheet {
  width: 100%;
  max-width: 640px;
  max-height: 76vh;
  overflow-y: auto;
  padding: 14px 16px calc(20px + env(safe-area-inset-bottom));
  border-radius: var(--radius-lg) var(--radius-lg) 0 0;
  background: var(--color-bg-surface);
  box-shadow: var(--shadow-md);
  overscroll-behavior: contain;
}

.category-sheet-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.category-sheet-title {
  margin: 0;
  font-size: var(--text-lg);
  font-weight: 600;
  color: var(--color-text-1);
}

.category-sheet-close {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 44px;
  height: 44px;
  padding: 0;
  border: none;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--color-text-1);
  cursor: pointer;
}

.category-sheet-close:active {
  background: var(--color-bg-subtle);
}

.category-sheet-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}

.category-option {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  min-width: 0;
  min-height: 48px;
  padding: 0 12px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  background: var(--color-bg-surface);
  color: var(--color-text-1);
  font-size: var(--text-base);
  text-align: left;
  cursor: pointer;
  transition:
    border-color var(--dur-fast) var(--ease-out),
    background-color var(--dur-fast) var(--ease-out);
}

.category-option.is-active {
  border-color: var(--portal-brand);
  background: var(--portal-brand-soft);
  color: var(--portal-brand-ink);
  font-weight: 600;
}

.category-option-name {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.category-option-count {
  flex-shrink: 0;
  font-size: var(--text-xs);
  color: var(--color-text-3);
  font-variant-numeric: tabular-nums;
}

.category-drawer-enter-active,
.category-drawer-leave-active {
  transition: opacity var(--dur-base) var(--ease-out);
}

.category-drawer-enter-active .category-sheet,
.category-drawer-leave-active .category-sheet {
  transition: transform var(--dur-base) var(--ease-out);
}

.category-drawer-enter-from,
.category-drawer-leave-to {
  opacity: 0;
}

.category-drawer-enter-from .category-sheet,
.category-drawer-leave-to .category-sheet {
  transform: translateY(24px);
}

@media (max-width: 1199px) {
  .product-grid {
    grid-template-columns: repeat(4, minmax(0, 1fr));
  }
}

@media (max-width: 900px) {
  .product-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

@media (max-width: 600px) {
  .home-top {
    margin-bottom: 12px;
  }

  .category-bar {
    flex-wrap: nowrap;
    overflow-x: auto;
    margin: 0 -12px 14px;
    padding: 0 12px 4px;
    -webkit-overflow-scrolling: touch;
    scrollbar-width: none;
  }

  .category-bar::-webkit-scrollbar {
    display: none;
  }

  .category-chip {
    min-height: 44px;
    padding: 0 14px;
  }

  .category-count {
    display: none;
  }

  .filter-chip,
  .filter-clear {
    min-height: 44px;
  }

  .back-top {
    right: 12px;
    bottom: calc(56px + 16px + env(safe-area-inset-bottom));
  }

  .home-title {
    font-size: var(--text-xl);
  }

  .clear-search {
    min-height: 44px;
    padding: 0 12px;
  }

  .product-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 10px;
  }

  .product-cover {
    padding: 10px;
  }

  .product-cover-text {
    padding: 4px 10px;
    font-size: var(--text-xs);
  }

  .product-cover-icon svg {
    width: 24px;
    height: 24px;
  }

  .product-body {
    padding: 10px 10px 12px;
  }

  .product-name {
    font-size: var(--text-base);
  }

  .product-subtitle {
    font-size: var(--text-xs);
  }

  .product-footer {
    gap: 6px;
    padding-top: 8px;
  }

  .price-int {
    font-size: 18px;
  }

  .price-symbol,
  .price-dec {
    font-size: 11px;
  }

  .product-category {
    max-width: 48%;
    padding: 2px 6px;
  }

  .state-panel {
    min-height: 240px;
    padding: 32px 14px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .product-card,
  .product-cover-text,
  .skeleton-block,
  .skeleton-line,
  .load-spinner {
    animation: none;
    transition: none;
  }

  .category-drawer-enter-active,
  .category-drawer-leave-active,
  .category-drawer-enter-active .category-sheet,
  .category-drawer-leave-active .category-sheet {
    transition: none;
  }

  .category-drawer-enter-from .category-sheet,
  .category-drawer-leave-to .category-sheet {
    transform: none;
  }

  .back-top,
  .back-top-enter-active,
  .back-top-leave-active {
    transition: none;
  }

  .back-top-enter-from,
  .back-top-leave-to {
    transform: none;
  }
}
</style>
