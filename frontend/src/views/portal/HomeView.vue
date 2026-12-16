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
    return `搜索：${keyword.value}`
  }
  const selected = categories.value.find((item) => item.id === selectedCategoryId.value)
  return selected ? selected.name : '精选商品'
})

function readQuery() {
  keyword.value = typeof route.query.keyword === 'string' ? route.query.keyword.trim() : ''
  const categoryId = Number(route.query.categoryId)
  selectedCategoryId.value = Number.isInteger(categoryId) && categoryId > 0 ? categoryId : null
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
    } else {
      loadError.value = true
    }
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
    return
  }
  const query: Record<string, string> = {}
  if (keyword.value) {
    query.keyword = keyword.value
  }
  if (categoryId) {
    query.categoryId = String(categoryId)
  }
  router.push({ path: '/portal', query })
}

function clearSearch() {
  const query: Record<string, string> = {}
  if (selectedCategoryId.value) {
    query.categoryId = String(selectedCategoryId.value)
  }
  router.push({ path: '/portal', query })
}

function goDetail(id: number) {
  router.push(`/portal/products/${id}`)
}

function formatPrice(value: number | null) {
  return value === null || value === undefined ? '暂无报价' : `¥${Number(value).toFixed(2)}`
}

watch(
  () => [route.query.keyword, route.query.categoryId],
  () => {
    readQuery()
    fetchPage(true)
  },
)

onMounted(() => {
  readQuery()
  loadCategories()
  fetchPage(true)
  nextTick(setupObserver)
})

onBeforeUnmount(() => {
  if (observer) {
    observer.disconnect()
    observer = null
  }
  requestSeq += 1
})
</script>

<template>
  <div class="home">
    <div class="category-bar" role="tablist" aria-label="商品分类">
      <button
        type="button"
        class="category-chip"
        :class="{ 'is-active': selectedCategoryId === null }"
        @click="selectCategory(null)"
      >
        全部
      </button>
      <button
        v-for="category in categories"
        :key="category.id"
        type="button"
        class="category-chip"
        :class="{ 'is-active': selectedCategoryId === category.id }"
        @click="selectCategory(category.id)"
      >
        {{ category.name }}
      </button>
    </div>

    <div class="home-header">
      <h2 class="home-title">{{ heading }}</h2>
      <span v-if="keyword" class="home-clear">
        <el-button link type="primary" @click="clearSearch">清除搜索</el-button>
      </span>
    </div>

    <div v-loading="loading" class="product-grid">
      <el-empty
        v-if="!loading && !records.length && !loadError"
        :description="keyword ? `未找到与“${keyword}”相关的商品` : '暂无上架商品'"
        class="empty"
      />
      <div
        v-for="item in records"
        :key="item.id"
        class="product-card"
        role="button"
        tabindex="0"
        @click="goDetail(item.id)"
        @keyup.enter="goDetail(item.id)"
      >
        <div class="product-cover">{{ item.coverPlaceholder || '商品' }}</div>
        <div class="product-body">
          <div class="product-name">{{ item.spuName }}</div>
          <div class="product-subtitle">{{ item.subtitle || item.categoryName || '' }}</div>
          <div class="product-footer">
            <span class="product-price">{{ formatPrice(item.minPrice) }}</span>
            <span class="product-category">{{ item.categoryName || '' }}</span>
          </div>
        </div>
      </div>
    </div>

    <div ref="sentinelRef" class="load-more" aria-live="polite">
      <span v-if="loadingMore">正在加载更多…</span>
      <el-button v-else-if="loadError" link type="primary" @click="retryLoad">
        加载失败，点击重试
      </el-button>
      <span v-else-if="records.length && !hasMore" class="load-end">已到底，没有更多商品了</span>
    </div>
  </div>
</template>

<style scoped>
.home {
  min-width: 0;
}

.category-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 14px;
}

.category-chip {
  flex-shrink: 0;
  padding: 6px 14px;
  border: 1px solid #ebeef5;
  border-radius: 999px;
  background: #f7f8fa;
  font-size: 13px;
  color: #606266;
  cursor: pointer;
  transition: color 0.2s, border-color 0.2s, background 0.2s;
}

.category-chip:hover {
  color: #ff5000;
  border-color: #ffc199;
}

.category-chip.is-active {
  border-color: #ff5000;
  background: #fff0e6;
  color: #ff5000;
  font-weight: 600;
}

.home-header {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 14px;
}

.home-title {
  margin: 0;
  font-size: 18px;
  font-weight: 600;
  color: #303133;
}

.product-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
  min-height: 200px;
}

.empty {
  grid-column: 1 / -1;
}

.product-card {
  min-width: 0;
  overflow: hidden;
  border: 1px solid #ebeef5;
  border-radius: 8px;
  background: #fff;
  cursor: pointer;
  transition: box-shadow 0.2s, transform 0.2s;
}

.product-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 6px 16px rgba(0, 0, 0, 0.08);
}

.product-cover {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 160px;
  background: linear-gradient(135deg, #fff1e8 0%, #ffe0cc 100%);
  color: #d97a4a;
  font-size: 13px;
  letter-spacing: 0.5px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  padding: 0 8px;
}

.product-body {
  padding: 10px 12px 12px;
}

.product-name {
  font-size: 14px;
  font-weight: 600;
  color: #303133;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.product-subtitle {
  margin-top: 4px;
  font-size: 12px;
  color: #909399;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.product-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-top: 10px;
}

.product-price {
  font-size: 16px;
  font-weight: 700;
  color: #ff5000;
}

.product-category {
  font-size: 11px;
  color: #c0c4cc;
  white-space: nowrap;
}

.load-more {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 52px;
  margin-top: 8px;
  font-size: 13px;
  color: #909399;
}

.load-end {
  color: #c0c4cc;
}

@media (max-width: 900px) {
  .product-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

@media (max-width: 600px) {
  .category-bar {
    flex-wrap: nowrap;
    overflow-x: auto;
    margin: 0 -12px 12px;
    padding: 0 12px 2px;
    -webkit-overflow-scrolling: touch;
    scrollbar-width: none;
  }

  .category-bar::-webkit-scrollbar {
    display: none;
  }

  .category-chip {
    padding: 6px 12px;
  }

  .product-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 10px;
  }

  .product-cover {
    height: 120px;
  }

  .product-body {
    padding: 8px 8px 10px;
  }

  .product-price {
    font-size: 14px;
  }

  .product-category {
    display: none;
  }
}
</style>
