<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'

const route = useRoute()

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
        <el-menu-item index="/admin">工作台</el-menu-item>
        <el-menu-item index="/admin/products">商品管理</el-menu-item>
        <el-menu-item index="/admin/categories">分类管理</el-menu-item>
        <el-menu-item index="/admin/stocks">库存管理</el-menu-item>
        <el-menu-item index="/admin/orders">订单管理</el-menu-item>
        <el-menu-item index="/admin/anomalies">异常订单</el-menu-item>
        <el-menu-item index="/admin/tasks">Agent 任务</el-menu-item>
        <el-menu-item index="/admin/approvals">审批中心</el-menu-item>
        <el-menu-item index="/admin/replay">回放</el-menu-item>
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
  height: 60px;
  padding: 0 20px;
  background: #fff;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.06);
}

.admin-main {
  padding: 20px;
}
</style>
