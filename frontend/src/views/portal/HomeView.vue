<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { pagePortalProducts } from '../../api/portal'
import type { PortalProductVO } from '../../api/portal'

const route = useRoute()
const router = useRouter()

const keyword = ref(typeof route.query.keyword === 'string' ? route.query.keyword : '')
const records = ref<PortalProductVO[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(12)
const loading = ref(false)

async function loadProducts() {
  loading.value = true
  try {
    const result = await pagePortalProducts({
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      keyword: keyword.value.trim() || undefined,
    })
    records.value = result.records
    total.value = result.total
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载商品失败')
  } finally {
    loading.value = false
  }
}

function handlePageChange(page: number) {
  pageNum.value = page
  loadProducts()
}

function goDetail(id: number) {
  router.push(`/portal/products/${id}`)
}

function formatPrice(value: number | null) {
  return value === null || value === undefined ? '暂无报价' : `¥${Number(value).toFixed(2)}`
}

watch(
  () => route.query.keyword,
  (value) => {
    keyword.value = typeof value === 'string' ? value : ''
    pageNum.value = 1
    loadProducts()
  },
)

onMounted(loadProducts)
</script>

<template>
  <div class="home">
    <div class="home-header">
      <h2 class="home-title">{{ keyword ? `搜索：${keyword}` : '精选商品' }}</h2>
      <span v-if="keyword" class="home-clear">
        <el-button link type="primary" @click="router.push('/portal')">清除搜索</el-button>
      </span>
    </div>

    <div v-loading="loading" class="product-grid">
      <el-empty v-if="!loading && !records.length" description="暂无上架商品" class="empty" />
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
.home {
  min-width: 0;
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

.pagination-bar {
  display: flex;
  justify-content: center;
  margin-top: 20px;
  max-width: 100%;
  overflow-x: auto;
}

@media (max-width: 900px) {
  .product-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

@media (max-width: 600px) {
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
