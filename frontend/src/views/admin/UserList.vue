<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { listAdminMenus, listAdminRoles, listAdminUsers } from '../../api/auth'
import type { AuthUser, MenuVO, RoleVO } from '../../api/auth'

const MENU_TYPE_TEXT: Record<number, string> = {
  1: '目录',
  2: '菜单',
  3: '按钮',
}

const activeTab = ref('users')
const users = ref<AuthUser[]>([])
const roles = ref<RoleVO[]>([])
const menus = ref<MenuVO[]>([])
const loading = ref(false)

async function loadAll() {
  loading.value = true
  try {
    const [userList, roleList, menuList] = await Promise.all([
      listAdminUsers(),
      listAdminRoles(),
      listAdminMenus(),
    ])
    users.value = userList
    roles.value = roleList
    menus.value = menuList
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载用户权限数据失败')
  } finally {
    loading.value = false
  }
}

function formatTime(value: string) {
  return value ? value.replace('T', ' ').slice(0, 19) : '-'
}

onMounted(loadAll)
</script>

<template>
  <el-card v-loading="loading" shadow="never">
    <div class="toolbar">
      <span class="toolbar-title">用户权限（只读最小列表）</span>
      <el-button @click="loadAll">刷新</el-button>
    </div>

    <el-tabs v-model="activeTab">
      <el-tab-pane :label="`用户列表（${users.length}）`" name="users">
        <el-table :data="users" stripe style="width: 100%">
          <el-table-column prop="id" label="ID" width="60" />
          <el-table-column prop="username" label="用户名" width="100" show-overflow-tooltip />
          <el-table-column prop="nickname" label="昵称" width="100" show-overflow-tooltip />
          <el-table-column prop="phone" label="手机号" width="120" />
          <el-table-column prop="email" label="邮箱" min-width="140" show-overflow-tooltip />
          <el-table-column label="角色" width="170">
            <template #default="{ row }">
              <div class="role-cell">
                <el-tag size="small" type="info">{{ row.roleCode || '-' }}</el-tag>
                <span class="role-name" :title="row.roleName || ''">{{ row.roleName || '-' }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="80">
            <template #default="{ row }">
              <el-tag :type="row.isEnabled === 1 ? 'success' : 'danger'" size="small">
                {{ row.isEnabled === 1 ? '启用' : '禁用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="创建时间" width="168">
            <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane :label="`角色列表（${roles.length}）`" name="roles">
        <el-table :data="roles" stripe style="width: 100%">
          <el-table-column prop="id" label="ID" width="70" />
          <el-table-column prop="roleCode" label="角色编码" width="130" />
          <el-table-column prop="roleName" label="角色名称" width="130" />
          <el-table-column prop="description" label="说明" min-width="240" />
          <el-table-column label="状态" width="85">
            <template #default="{ row }">
              <el-tag :type="row.isEnabled === 1 ? 'success' : 'danger'" size="small">
                {{ row.isEnabled === 1 ? '启用' : '禁用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="创建时间" width="170">
            <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane :label="`菜单列表（${menus.length}）`" name="menus">
        <el-table :data="menus" stripe style="width: 100%">
          <el-table-column prop="id" label="ID" width="65" />
          <el-table-column prop="parentId" label="父ID" width="70" />
          <el-table-column prop="menuName" label="名称" width="120" />
          <el-table-column label="类型" width="75">
            <template #default="{ row }">{{ MENU_TYPE_TEXT[row.menuType] ?? row.menuType }}</template>
          </el-table-column>
          <el-table-column prop="path" label="路由路径" min-width="160" show-overflow-tooltip />
          <el-table-column prop="permission" label="权限标识" min-width="170" show-overflow-tooltip />
          <el-table-column prop="sortOrder" label="排序" width="70" />
          <el-table-column label="状态" width="80">
            <template #default="{ row }">
              <el-tag :type="row.isEnabled === 1 ? 'success' : 'info'" size="small">
                {{ row.isEnabled === 1 ? '启用' : '禁用' }}
              </el-tag>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>
  </el-card>
</template>

<style scoped>
.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.toolbar-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--color-text-1);
}

.role-cell {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  max-width: 100%;
  white-space: nowrap;
}

.role-name {
  min-width: 0;
  font-size: 12px;
  color: var(--color-text-3);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
</style>
