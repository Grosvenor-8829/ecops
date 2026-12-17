<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  createCategory,
  deleteCategory,
  listCategories,
  updateCategory,
} from '../../api/product'
import type { CategoryPayload, CategoryVO } from '../../api/product'

interface CategoryNode extends CategoryVO {
  children?: CategoryNode[]
}

const categories = ref<CategoryVO[]>([])
const loading = ref(false)

const dialogVisible = ref(false)
const submitting = ref(false)
const editingId = ref<number | null>(null)
const form = reactive({
  parentId: 0,
  name: '',
  sort: 0,
  status: 1,
})

/** 将扁平分类列表组装为树形表格数据 */
const categoryTree = computed<CategoryNode[]>(() => {
  const nodeMap = new Map<number, CategoryNode>()
  categories.value.forEach((item) => {
    nodeMap.set(item.id, { ...item })
  })
  const roots: CategoryNode[] = []
  nodeMap.forEach((node) => {
    const parent = nodeMap.get(node.parentId)
    if (node.parentId !== 0 && parent) {
      parent.children = parent.children ?? []
      parent.children.push(node)
    } else {
      roots.push(node)
    }
  })
  return roots
})

/** 编辑时父分类选项：排除自身及其所有后代，避免形成环 */
const parentOptions = computed<CategoryVO[]>(() => {
  if (editingId.value === null) {
    return categories.value
  }
  const blocked = new Set<number>()
  const collectDescendants = (id: number) => {
    categories.value
      .filter((item) => item.parentId === id)
      .forEach((child) => {
        if (!blocked.has(child.id)) {
          blocked.add(child.id)
          collectDescendants(child.id)
        }
      })
  }
  blocked.add(editingId.value)
  collectDescendants(editingId.value)
  return categories.value.filter((item) => !blocked.has(item.id))
})

async function loadCategories() {
  loading.value = true
  try {
    categories.value = await listCategories()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载分类列表失败')
  } finally {
    loading.value = false
  }
}

function openCreate(parentId = 0) {
  editingId.value = null
  form.parentId = parentId
  form.name = ''
  form.sort = 0
  form.status = 1
  dialogVisible.value = true
}

function openEdit(row: CategoryVO) {
  editingId.value = row.id
  form.parentId = row.parentId
  form.name = row.name
  form.sort = row.sort
  form.status = row.status
  dialogVisible.value = true
}

async function submitForm() {
  const name = form.name.trim()
  if (!name) {
    ElMessage.warning('请输入分类名称')
    return
  }
  const payload: CategoryPayload = {
    parentId: form.parentId,
    name,
    sort: form.sort,
    status: form.status,
  }
  submitting.value = true
  try {
    if (editingId.value === null) {
      await createCategory(payload)
      ElMessage.success('分类新增成功')
    } else {
      await updateCategory(editingId.value, payload)
      ElMessage.success('分类更新成功')
    }
    dialogVisible.value = false
    await loadCategories()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '保存分类失败')
  } finally {
    submitting.value = false
  }
}

async function handleDelete(row: CategoryVO) {
  try {
    await ElMessageBox.confirm(`确认删除分类「${row.name}」吗？`, '删除确认', {
      type: 'warning',
      confirmButtonText: '确认删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await deleteCategory(row.id)
    ElMessage.success('分类已删除')
    await loadCategories()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '删除分类失败')
  }
}

function formatTime(value: string) {
  return value ? value.replace('T', ' ').slice(0, 19) : '-'
}

onMounted(loadCategories)
</script>

<template>
  <el-card shadow="never">
    <div class="toolbar">
      <el-button type="primary" @click="openCreate(0)">新增分类</el-button>
      <el-button @click="loadCategories">刷新</el-button>
    </div>

    <el-table
      v-loading="loading"
      :data="categoryTree"
      row-key="id"
      default-expand-all
      :tree-props="{ children: 'children' }"
      stripe
      style="width: 100%"
    >
      <el-table-column prop="name" label="分类名称" min-width="220" />
      <el-table-column prop="id" label="ID" width="80" />
      <el-table-column prop="sort" label="排序" width="90" />
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
            {{ row.status === 1 ? '启用' : '禁用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="创建时间" width="180">
        <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="230" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openCreate(row.id)">新增子分类</el-button>
          <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button link type="danger" @click="handleDelete(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
  </el-card>

  <el-dialog
    v-model="dialogVisible"
    :title="editingId === null ? '新增分类' : '编辑分类'"
    width="min(480px, 92vw)"
  >
    <el-form label-width="90px">
      <el-form-item label="父分类">
        <el-select v-model="form.parentId" style="width: 100%">
          <el-option label="顶级分类" :value="0" />
          <el-option
            v-for="item in parentOptions"
            :key="item.id"
            :label="item.name"
            :value="item.id"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="分类名称" required>
        <el-input v-model="form.name" maxlength="50" show-word-limit />
      </el-form-item>
      <el-form-item label="排序">
        <el-input-number v-model="form.sort" :min="0" style="width: 100%" />
      </el-form-item>
      <el-form-item label="状态">
        <el-radio-group v-model="form.status">
          <el-radio :value="1">启用</el-radio>
          <el-radio :value="0">禁用</el-radio>
        </el-radio-group>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="dialogVisible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="submitForm">保存</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 16px;
}
</style>
