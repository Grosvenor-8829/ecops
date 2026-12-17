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
    <aside class="admin-aside" aria-label="后台导航">
      <div class="admin-logo">
        <span class="admin-logo-mark" aria-hidden="true">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round">
            <path d="M5.5 8.5h13l1 10.5h-15l1-10.5Z" />
            <path d="M9 8.5V7a3 3 0 0 1 6 0v1.5" />
          </svg>
        </span>
        <span class="admin-logo-text">ECops 运营后台</span>
        <span class="admin-logo-short" aria-hidden="true">E</span>
      </div>
      <el-menu
        :default-active="activeMenu"
        router
        background-color="transparent"
        text-color="#43505a"
        active-text-color="#1d4ed8"
      >
        <el-menu-item
          v-for="menu in displayMenus"
          :key="menu.id"
          :index="menu.path ?? ''"
          :title="menu.menuName"
        >
          <span class="menu-short" aria-hidden="true">{{ menu.menuName.slice(0, 1) }}</span>
          <span class="menu-full">{{ menu.menuName }}</span>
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
          <el-button link type="primary" class="admin-logout" @click="handleLogout">退出登录</el-button>
        </div>
      </header>

      <main class="admin-main">
        <router-view v-slot="{ Component }">
          <Transition name="page" mode="out-in">
            <component :is="Component" />
          </Transition>
        </router-view>
      </main>
    </div>
  </div>
</template>

<style scoped>
.admin-layout {
  min-height: 100vh;
  overflow-x: hidden;
  background: var(--color-bg-page);
  color: var(--color-text-1);
}

.admin-aside {
  position: fixed;
  top: 0;
  bottom: 0;
  left: 0;
  z-index: var(--z-header);
  width: 208px;
  background: var(--color-bg-surface);
  border-right: 1px solid var(--color-border);
  overflow-y: auto;
}

.admin-logo {
  display: flex;
  align-items: center;
  gap: 8px;
  height: 56px;
  padding: 0 16px;
  border-bottom: 1px solid var(--color-border);
  color: var(--color-text-1);
}

.admin-logo-mark {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  flex-shrink: 0;
  border-radius: var(--radius-sm);
  background: var(--admin-accent);
  color: #fff;
}

.admin-logo-mark svg {
  width: 17px;
  height: 17px;
}

.admin-logo-text {
  font-size: var(--text-md);
  font-weight: 700;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.admin-logo-short {
  display: none;
  font-size: var(--text-md);
  font-weight: 700;
}

.admin-aside :deep(.el-menu) {
  border-right: none;
  padding: 8px 8px;
  background: transparent;
}

.admin-aside :deep(.el-menu-item) {
  height: 40px;
  line-height: 40px;
  margin-bottom: 2px;
  padding: 0 12px !important;
  border-radius: var(--radius-sm);
  font-size: var(--text-base);
  color: var(--color-text-2);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.admin-aside :deep(.el-menu-item:hover) {
  background: var(--color-bg-hover);
  color: var(--color-text-1);
}

.admin-aside :deep(.el-menu-item.is-active) {
  background: var(--admin-accent-soft);
  color: var(--admin-accent) !important;
  font-weight: 600;
}

.menu-short {
  display: none;
  font-size: var(--text-base);
  font-weight: 600;
}

.menu-full {
  overflow: hidden;
  text-overflow: ellipsis;
}

.admin-body {
  margin-left: 208px;
  min-height: 100vh;
  min-width: 0;
}

.admin-header {
  position: sticky;
  top: 0;
  z-index: var(--z-sticky);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  height: 56px;
  padding: 0 20px;
  background: var(--color-bg-surface);
  border-bottom: 1px solid var(--color-border);
}

.admin-header :deep(.el-breadcrumb) {
  font-size: var(--text-sm);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.admin-header :deep(.el-breadcrumb a) {
  color: var(--color-text-3);
}

.admin-header :deep(.el-breadcrumb a:hover) {
  color: var(--admin-accent);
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
  font-size: var(--text-sm);
  color: var(--color-text-2);
}

.admin-logout {
  min-height: 36px;
}

.admin-main {
  padding: 20px;
  min-width: 0;
}

/* 后台页面统一平面容器、表格密度与控件圆角 */
.admin-main :deep(.el-card) {
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-bg-surface);
  --el-card-padding: 16px;
}

.admin-main :deep(.el-card__header) {
  padding: 12px 16px;
  border-bottom: 1px solid var(--color-border);
}

.admin-main :deep(.el-table) {
  --el-table-header-bg-color: var(--color-bg-subtle);
  --el-table-row-hover-bg-color: var(--color-bg-hover);
  --el-table-border-color: var(--color-border);
  --el-table-text-color: var(--color-text-2);
  --el-table-header-text-color: var(--color-text-2);
  font-size: var(--text-sm);
  font-variant-numeric: tabular-nums;
}

.admin-main :deep(.el-table th.el-table__cell) {
  height: 40px;
  padding: 6px 0;
  font-size: var(--text-sm);
  font-weight: 600;
}

.admin-main :deep(.el-table td.el-table__cell) {
  height: 44px;
  padding: 6px 0;
}

.admin-main :deep(.el-table .cell) {
  line-height: 1.5;
}

.admin-main :deep(.el-table--small td.el-table__cell) {
  height: 36px;
}

.admin-main :deep(.el-tag) {
  height: 22px;
  padding: 0 8px;
  border-radius: var(--radius-xs);
  font-weight: 500;
}

.admin-main :deep(.el-button) {
  border-radius: var(--radius-sm);
}

.admin-main :deep(.el-input__wrapper),
.admin-main :deep(.el-select__wrapper) {
  min-height: 32px;
  border-radius: var(--radius-sm);
}

.admin-main :deep(.el-pagination) {
  flex-wrap: wrap;
  row-gap: 8px;
  justify-content: flex-end;
  font-variant-numeric: tabular-nums;
}

.admin-main :deep(.filter-bar) {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px 12px;
  margin-bottom: 16px;
}

.admin-main :deep(.filter-label) {
  font-size: var(--text-sm);
  color: var(--color-text-3);
}

.admin-main :deep(.pagination-bar) {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
  overflow-x: auto;
}

.admin-main :deep(.el-descriptions) {
  font-size: var(--text-sm);
}

.admin-main :deep(.el-dialog) {
  max-width: 94vw;
  border-radius: var(--radius-lg);
}

.admin-main :deep(.el-dialog__header) {
  margin-right: 0;
  padding: 16px 20px 12px;
  border-bottom: 1px solid var(--color-border);
}

.admin-main :deep(.el-dialog__body) {
  padding: 16px 20px;
}

.admin-main :deep(.el-dialog__footer) {
  padding: 12px 20px 16px;
  border-top: 1px solid var(--color-border);
}

.admin-main :deep(.el-empty) {
  padding: 24px 0;
}

@media (max-width: 1023px) {
  .admin-aside {
    width: 64px;
  }

  .admin-logo {
    justify-content: center;
    padding: 0;
  }

  .admin-logo-text {
    display: none;
  }

  .admin-logo-short {
    display: none;
  }

  .admin-body {
    margin-left: 64px;
  }

  .admin-aside :deep(.el-menu) {
    padding: 8px 6px;
  }

  .admin-aside :deep(.el-menu-item) {
    justify-content: center;
    padding: 0 !important;
  }

  .menu-full {
    display: none;
  }

  .menu-short {
    display: inline;
  }
}

@media (max-width: 600px) {
  .admin-header {
    padding: 0 12px;
  }

  .admin-main {
    padding: 12px;
  }
}
</style>
