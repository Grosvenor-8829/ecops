<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()

/** 由路由 meta.title 生成面包屑，未配置 title 的路由不展示 */
const breadcrumbs = computed(() =>
  route.matched
    .filter((item) => item.meta.title)
    .map((item) => ({ path: item.path, title: item.meta.title as string })),
)

/** 子页面（时间线、异常详情等）高亮对应一级菜单 */
const activeMenu = computed(() => {
  if (route.path.startsWith('/admin/tasks')) {
    return '/admin/tasks'
  }
  if (route.path.startsWith('/admin/anomalies')) {
    return '/admin/anomalies'
  }
  return route.path
})

/** 后台菜单完全由 /api/auth/menus 按当前角色返回 */
const displayMenus = computed(() =>
  authStore.menus.filter((menu) => menu.menuType === 2 && Boolean(menu.path)),
)

function handleLogout() {
  authStore.logout()
  router.replace('/login')
}
</script>

<template>
  <div class="admin-layout">
    <aside class="admin-aside">
      <div class="admin-logo">ECops 运营后台</div>
      <el-menu
        :default-active="activeMenu"
        router
        background-color="#304156"
        text-color="#bfcbd9"
        active-text-color="#409eff"
      >
        <el-menu-item
          v-for="menu in displayMenus"
          :key="menu.id"
          :index="menu.path ?? ''"
        >
          {{ menu.menuName }}
        </el-menu-item>
      </el-menu>
    </aside>

    <div class="admin-body">
      <header class="admin-header">
        <el-breadcrumb separator="/">
          <el-breadcrumb-item
            v-for="(item, index) in breadcrumbs"
            :key="item.path"
          >
            <span v-if="index === breadcrumbs.length - 1">{{ item.title }}</span>
            <router-link v-else :to="item.path">{{ item.title }}</router-link>
          </el-breadcrumb-item>
        </el-breadcrumb>

        <div class="admin-user">
          <span class="admin-user-name">
            {{ authStore.user?.nickname || authStore.user?.username || '未登录' }}
          </span>
          <el-tag v-if="authStore.roleCode" size="small" type="info">
            {{ authStore.roleCode }}
          </el-tag>
          <el-button link type="primary" @click="handleLogout">退出登录</el-button>
        </div>
      </header>

      <main class="admin-main">
        <router-view />
      </main>
    </div>
  </div>
</template>

<style scoped>
.admin-layout {
  min-height: 100vh;
  overflow-x: hidden;
  background: #f0f2f5;
}

.admin-aside {
  position: fixed;
  top: 0;
  bottom: 0;
  left: 0;
  width: 200px;
  background: #304156;
  overflow-y: auto;
}

.admin-logo {
  display: flex;
  align-items: center;
  height: 60px;
  padding: 0 16px;
  font-size: 16px;
  font-weight: 600;
  color: #fff;
  background: #263445;
}

.admin-aside .el-menu {
  border-right: none;
}

.admin-body {
  margin-left: 200px;
  min-height: 100vh;
}

.admin-header {
  position: sticky;
  top: 0;
  z-index: 10;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  height: 60px;
  padding: 0 20px;
  background: #fff;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.06);
}

.admin-user {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
}

.admin-user-name {
  max-width: 140px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 13px;
  color: #606266;
}

.admin-main {
  padding: 20px;
}
</style>
