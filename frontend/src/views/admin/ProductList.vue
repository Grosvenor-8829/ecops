<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  createSku,
  createSpu,
  deleteSku,
  deleteSpu,
  listCategories,
  pageSkus,
  pageSpus,
  updateSku,
  updateSkuStatus,
  updateSpu,
  updateSpuStatus,
} from '../../api/product'
import type {
  CategoryVO,
  SkuPayload,
  SkuSpecAttr,
  SkuVO,
  SpuPayload,
  SpuVO,
} from '../../api/product'

/** -1 表示不过滤 */
const ALL = -1

const categories = ref<CategoryVO[]>([])
const records = ref<SpuVO[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const keyword = ref('')
const categoryId = ref<number>(ALL)
const statusFilter = ref<number>(ALL)
const loading = ref(false)

/** 展开行内 SKU 数据缓存 */
const skuMap = reactive<Record<number, SkuVO[]>>({})
const skuLoading = reactive<Record<number, boolean>>({})

const spuDialogVisible = ref(false)
const spuSubmitting = ref(false)
const editingSpuId = ref<number | null>(null)
const spuForm = reactive({
  categoryId: undefined as number | undefined,
  spuName: '',
  subtitle: '',
  description: '',
  coverPlaceholder: '',
  status: 0,
})

const skuDialogVisible = ref(false)
const skuSubmitting = ref(false)
const editingSkuId = ref<number | null>(null)
const skuSpuId = ref<number | null>(null)
const skuSpuName = ref('')
const skuForm = reactive({
  skuCode: '',
  skuName: '',
  specName: '',
  specAttrs: [] as SkuSpecAttr[],
  price: 0,
  status: 0,
})

async function loadCategories() {
  try {
    categories.value = await listCategories()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载分类失败')
  }
}

async function loadSpus() {
  loading.value = true
  try {
    const result = await pageSpus({
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      keyword: keyword.value.trim() || undefined,
      categoryId: categoryId.value === ALL ? undefined : categoryId.value,
      status: statusFilter.value === ALL ? undefined : statusFilter.value,
    })
    records.value = result.records
    total.value = result.total
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载商品列表失败')
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  pageNum.value = 1
  loadSpus()
}

function resetFilters() {
  keyword.value = ''
  categoryId.value = ALL
  statusFilter.value = ALL
  pageNum.value = 1
  loadSpus()
}

function handlePageChange(page: number) {
  pageNum.value = page
  loadSpus()
}

function handleSizeChange(size: number) {
  pageSize.value = size
  pageNum.value = 1
  loadSpus()
}

async function loadSkus(spuId: number) {
  skuLoading[spuId] = true
  try {
    const result = await pageSkus({ spuId, pageNum: 1, pageSize: 100 })
    skuMap[spuId] = result.records
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载 SKU 失败')
  } finally {
    skuLoading[spuId] = false
  }
}

function handleExpandChange(row: SpuVO, expandedRows: SpuVO[]) {
  const expanded = expandedRows.some((item) => item.id === row.id)
  if (expanded) {
    loadSkus(row.id)
  }
}

function openCreateSpu() {
  editingSpuId.value = null
  spuForm.categoryId = categories.value[0]?.id
  spuForm.spuName = ''
  spuForm.subtitle = ''
  spuForm.description = ''
  spuForm.coverPlaceholder = ''
  spuForm.status = 0
  spuDialogVisible.value = true
}

function openEditSpu(row: SpuVO) {
  editingSpuId.value = row.id
  spuForm.categoryId = row.categoryId
  spuForm.spuName = row.spuName
  spuForm.subtitle = row.subtitle ?? ''
  spuForm.description = row.description ?? ''
  spuForm.coverPlaceholder = row.coverPlaceholder ?? ''
  spuForm.status = row.status
  spuDialogVisible.value = true
}

async function submitSpu() {
  if (!spuForm.categoryId) {
    ElMessage.warning('请选择商品分类')
    return
  }
  const spuName = spuForm.spuName.trim()
  if (!spuName) {
    ElMessage.warning('请输入商品名称')
    return
  }
  const payload: SpuPayload = {
    categoryId: spuForm.categoryId,
    spuName,
    subtitle: spuForm.subtitle.trim(),
    description: spuForm.description,
    coverPlaceholder: spuForm.coverPlaceholder.trim(),
    status: spuForm.status,
  }
  spuSubmitting.value = true
  try {
    if (editingSpuId.value === null) {
      await createSpu(payload)
      ElMessage.success('商品新增成功')
    } else {
      await updateSpu(editingSpuId.value, payload)
      ElMessage.success('商品更新成功')
    }
    spuDialogVisible.value = false
    await loadSpus()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '保存商品失败')
  } finally {
    spuSubmitting.value = false
  }
}

async function handleToggleSpuStatus(row: SpuVO) {
  const nextStatus = row.status === 1 ? 0 : 1
  try {
    await updateSpuStatus(row.id, nextStatus)
    ElMessage.success(nextStatus === 1 ? '商品已上架' : '商品已下架')
    await loadSpus()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '更新商品状态失败')
  }
}

async function handleDeleteSpu(row: SpuVO) {
  try {
    await ElMessageBox.confirm(
      `确认删除商品「${row.spuName}」吗？其下 SKU 也会被软删除。`,
      '删除确认',
      {
        type: 'warning',
        confirmButtonText: '确认删除',
        cancelButtonText: '取消',
      },
    )
  } catch {
    return
  }
  try {
    await deleteSpu(row.id)
    ElMessage.success('商品已删除')
    await loadSpus()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '删除商品失败')
  }
}

function openCreateSku(spu: SpuVO) {
  editingSkuId.value = null
  skuSpuId.value = spu.id
  skuSpuName.value = spu.spuName
  skuForm.skuCode = ''
  skuForm.skuName = ''
  skuForm.specName = ''
  skuForm.specAttrs = []
  skuForm.price = 0
  skuForm.status = 0
  skuDialogVisible.value = true
}

function openEditSku(sku: SkuVO) {
  editingSkuId.value = sku.id
  skuSpuId.value = sku.spuId
  skuSpuName.value = sku.spuName ?? ''
  skuForm.skuCode = sku.skuCode
  skuForm.skuName = sku.skuName
  skuForm.specName = sku.specName ?? ''
  skuForm.specAttrs = (sku.specAttrs ?? []).map((attr) => ({
    name: attr.name,
    value: attr.value,
  }))
  skuForm.price = Number(sku.price)
  skuForm.status = sku.status
  skuDialogVisible.value = true
}

function addSpecAttr() {
  if (skuForm.specAttrs.length >= 10) {
    ElMessage.warning('规格属性最多 10 项')
    return
  }
  skuForm.specAttrs.push({ name: '', value: '' })
}

function removeSpecAttr(index: number) {
  skuForm.specAttrs.splice(index, 1)
}

function formatSpecAttrs(specAttrs: SkuSpecAttr[] | null | undefined) {
  if (!specAttrs || !specAttrs.length) {
    return '-'
  }
  return specAttrs.map((attr) => `${attr.name}：${attr.value}`).join(' / ')
}

async function submitSku() {
  if (skuSpuId.value === null) {
    return
  }
  const skuCode = skuForm.skuCode.trim()
  const skuName = skuForm.skuName.trim()
  if (!skuCode) {
    ElMessage.warning('请输入 SKU 编码')
    return
  }
  if (!skuName) {
    ElMessage.warning('请输入 SKU 名称')
    return
  }
  const specAttrs: SkuSpecAttr[] = []
  const seenNames = new Set<string>()
  for (const attr of skuForm.specAttrs) {
    const name = attr.name.trim()
    const value = attr.value.trim()
    if (!name && !value) {
      continue
    }
    if (!name) {
      ElMessage.warning('请填写规格属性名称')
      return
    }
    if (!value) {
      ElMessage.warning(`请填写规格属性「${name}」的值`)
      return
    }
    if (seenNames.has(name)) {
      ElMessage.warning(`规格属性名称不能重复：${name}`)
      return
    }
    seenNames.add(name)
    specAttrs.push({ name, value })
  }
  const payload: SkuPayload = {
    spuId: skuSpuId.value,
    skuCode,
    skuName,
    specName: skuForm.specName.trim(),
    specAttrs,
    price: skuForm.price,
    status: skuForm.status,
  }
  skuSubmitting.value = true
  try {
    if (editingSkuId.value === null) {
      await createSku(payload)
      ElMessage.success('SKU 新增成功')
    } else {
      await updateSku(editingSkuId.value, payload)
      ElMessage.success('SKU 更新成功')
    }
    skuDialogVisible.value = false
    await loadSkus(payload.spuId)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '保存 SKU 失败')
  } finally {
    skuSubmitting.value = false
  }
}

async function handleToggleSkuStatus(sku: SkuVO) {
  const nextStatus = sku.status === 1 ? 0 : 1
  try {
    await updateSkuStatus(sku.id, nextStatus)
    ElMessage.success(nextStatus === 1 ? 'SKU 已上架' : 'SKU 已下架')
    await loadSkus(sku.spuId)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '更新 SKU 状态失败')
  }
}

async function handleDeleteSku(sku: SkuVO) {
  try {
    await ElMessageBox.confirm(`确认删除 SKU「${sku.skuName}」吗？`, '删除确认', {
      type: 'warning',
      confirmButtonText: '确认删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await deleteSku(sku.id)
    ElMessage.success('SKU 已删除')
    await loadSkus(sku.spuId)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '删除 SKU 失败')
  }
}

function formatPrice(value: number) {
  return `¥${Number(value).toFixed(2)}`
}

function formatTime(value: string) {
  return value ? value.replace('T', ' ').slice(0, 19) : '-'
}

onMounted(() => {
  loadCategories()
  loadSpus()
})
</script>

<template>
  <el-card shadow="never">
    <div class="filter-bar">
      <el-input
        v-model="keyword"
        placeholder="商品名称/副标题"
        clearable
        style="width: 210px"
        @keyup.enter="handleSearch"
        @clear="handleSearch"
      />
      <el-select v-model="categoryId" style="width: 150px" @change="handleSearch">
        <el-option label="全部分类" :value="ALL" />
        <el-option
          v-for="item in categories"
          :key="item.id"
          :label="item.name"
          :value="item.id"
        />
      </el-select>
      <el-select v-model="statusFilter" style="width: 130px" @change="handleSearch">
        <el-option label="全部状态" :value="ALL" />
        <el-option label="上架" :value="1" />
        <el-option label="下架" :value="0" />
      </el-select>
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button @click="resetFilters">重置</el-button>
      <el-button type="primary" @click="openCreateSpu">新增商品</el-button>
    </div>

    <el-table
      v-loading="loading"
      :data="records"
      row-key="id"
      stripe
      style="width: 100%"
      @expand-change="handleExpandChange"
    >
      <el-table-column type="expand" width="48">
        <template #default="{ row }">
          <div v-loading="skuLoading[row.id]" class="sku-panel">
            <div class="sku-toolbar">
              <span class="sku-title">{{ row.spuName }} 的 SKU 列表</span>
              <el-button type="primary" size="small" @click="openCreateSku(row)">
                新增 SKU
              </el-button>
              <el-button size="small" @click="loadSkus(row.id)">刷新</el-button>
            </div>
            <el-table :data="skuMap[row.id] ?? []" size="small" stripe>
              <el-table-column prop="id" label="SKU ID" width="90" />
              <el-table-column prop="skuCode" label="SKU 编码" width="130" />
              <el-table-column prop="skuName" label="SKU 名称" min-width="190" />
              <el-table-column prop="specName" label="规格" width="100" />
              <el-table-column label="规格属性" min-width="240">
                <template #default="{ row: sku }">
                  <span class="spec-attr-summary">{{ formatSpecAttrs(sku.specAttrs) }}</span>
                </template>
              </el-table-column>
              <el-table-column label="价格" width="100">
                <template #default="{ row: sku }">{{ formatPrice(sku.price) }}</template>
              </el-table-column>
              <el-table-column label="状态" width="90">
                <template #default="{ row: sku }">
                  <el-tag :type="sku.status === 1 ? 'success' : 'info'" size="small">
                    {{ sku.status === 1 ? '上架' : '下架' }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="200">
                <template #default="{ row: sku }">
                  <el-button link type="primary" @click="openEditSku(sku)">编辑</el-button>
                  <el-button link type="primary" @click="handleToggleSkuStatus(sku)">
                    {{ sku.status === 1 ? '下架' : '上架' }}
                  </el-button>
                  <el-button link type="danger" @click="handleDeleteSku(sku)">删除</el-button>
                </template>
              </el-table-column>
            </el-table>
          </div>
        </template>
      </el-table-column>
      <el-table-column prop="id" label="ID" width="70" />
      <el-table-column label="商品名称" min-width="190">
        <template #default="{ row }">
          <div class="spu-name">{{ row.spuName }}</div>
          <div v-if="row.subtitle" class="spu-subtitle">{{ row.subtitle }}</div>
        </template>
      </el-table-column>
      <el-table-column prop="categoryName" label="分类" width="120" />
      <el-table-column prop="coverPlaceholder" label="封面占位" width="110" />
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
            {{ row.status === 1 ? '上架' : '下架' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="更新时间" width="170">
        <template #default="{ row }">{{ formatTime(row.updatedAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="210" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openEditSpu(row)">编辑</el-button>
          <el-button link type="primary" @click="handleToggleSpuStatus(row)">
            {{ row.status === 1 ? '下架' : '上架' }}
          </el-button>
          <el-button link type="danger" @click="handleDeleteSpu(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="pagination-bar">
      <el-pagination
        :current-page="pageNum"
        :page-size="pageSize"
        :page-sizes="[10, 20, 50]"
        :total="total"
        layout="total, sizes, prev, pager, next, jumper"
        @current-change="handlePageChange"
        @size-change="handleSizeChange"
      />
    </div>
  </el-card>

  <el-dialog
    v-model="spuDialogVisible"
    :title="editingSpuId === null ? '新增商品' : '编辑商品'"
    width="min(560px, 92vw)"
  >
    <el-form label-width="100px">
      <el-form-item label="商品分类" required>
        <el-select v-model="spuForm.categoryId" placeholder="请选择分类" style="width: 100%">
          <el-option
            v-for="item in categories"
            :key="item.id"
            :label="item.name"
            :value="item.id"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="商品名称" required>
        <el-input v-model="spuForm.spuName" maxlength="100" show-word-limit />
      </el-form-item>
      <el-form-item label="副标题">
        <el-input v-model="spuForm.subtitle" maxlength="200" show-word-limit />
      </el-form-item>
      <el-form-item label="商品描述">
        <el-input v-model="spuForm.description" type="textarea" :rows="3" />
      </el-form-item>
      <el-form-item label="封面占位">
        <el-input v-model="spuForm.coverPlaceholder" maxlength="100" placeholder="如 cover-1" />
      </el-form-item>
      <el-form-item label="状态">
        <el-radio-group v-model="spuForm.status">
          <el-radio :value="0">下架</el-radio>
          <el-radio :value="1">上架</el-radio>
        </el-radio-group>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="spuDialogVisible = false">取消</el-button>
      <el-button type="primary" :loading="spuSubmitting" @click="submitSpu">保存</el-button>
    </template>
  </el-dialog>

  <el-dialog
    v-model="skuDialogVisible"
    :title="editingSkuId === null ? '新增 SKU' : '编辑 SKU'"
    width="min(620px, 92vw)"
  >
    <el-form label-width="100px">
      <el-form-item label="所属商品">
        <span>{{ skuSpuName || `SPU #${skuSpuId}` }}</span>
      </el-form-item>
      <el-form-item label="SKU 编码" required>
        <el-input v-model="skuForm.skuCode" maxlength="64" show-word-limit />
      </el-form-item>
      <el-form-item label="SKU 名称" required>
        <el-input v-model="skuForm.skuName" maxlength="100" show-word-limit />
      </el-form-item>
      <el-form-item label="规格名称">
        <el-input v-model="skuForm.specName" maxlength="100" placeholder="如 标准版/尊享版" />
      </el-form-item>
      <el-form-item label="规格属性">
        <div class="spec-attr-editor">
          <div v-for="(attr, index) in skuForm.specAttrs" :key="index" class="spec-attr-row">
            <el-input
              v-model="attr.name"
              maxlength="30"
              placeholder="属性名，如 颜色"
              class="spec-attr-name"
            />
            <el-input
              v-model="attr.value"
              maxlength="100"
              placeholder="属性值，如 曜石黑"
              class="spec-attr-value"
            />
            <el-button link type="danger" @click="removeSpecAttr(index)">删除</el-button>
          </div>
          <el-button
            v-if="skuForm.specAttrs.length < 10"
            size="small"
            @click="addSpecAttr"
          >
            + 添加属性
          </el-button>
          <div class="spec-attr-tip">
            最多 10 项，属性名不可重复；用于前台商品详情展示规格亮点与参数。
          </div>
        </div>
      </el-form-item>
      <el-form-item label="价格" required>
        <el-input-number
          v-model="skuForm.price"
          :min="0"
          :precision="2"
          :step="1"
          style="width: 100%"
        />
      </el-form-item>
      <el-form-item label="状态">
        <el-radio-group v-model="skuForm.status">
          <el-radio :value="0">下架</el-radio>
          <el-radio :value="1">上架</el-radio>
        </el-radio-group>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="skuDialogVisible = false">取消</el-button>
      <el-button type="primary" :loading="skuSubmitting" @click="submitSku">保存</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.filter-bar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  margin-bottom: 16px;
}

.spu-name {
  color: var(--color-text-1);
  font-weight: 500;
}

.spu-subtitle {
  margin-top: 2px;
  font-size: 12px;
  color: var(--color-text-3);
}

.sku-panel {
  padding: 8px 16px 16px 48px;
}

.sku-toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 10px;
}

.sku-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--color-text-1);
}

.pagination-bar {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

.spec-attr-summary {
  font-size: 12px;
  color: var(--color-text-2);
  word-break: break-word;
}

.spec-attr-editor {
  width: 100%;
}

.spec-attr-row {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}

.spec-attr-name {
  flex: 0 0 150px;
}

.spec-attr-value {
  flex: 1;
  min-width: 0;
}

.spec-attr-tip {
  margin-top: 6px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--color-text-3);
}
</style>
