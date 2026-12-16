<script setup lang="ts">
import { ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()

const keyword = ref(typeof route.query.keyword === 'string' ? route.query.keyword : '')

watch(
  () => route.query.keyword,
  (value) => {
    keyword.value = typeof value === 'string' ? value : ''
  },
)

function submitSearch() {
  const kw = keyword.value.trim()
  router.push({ path: '/portal', query: kw ? { keyword: kw } : {} })
}

function handleLogout() {
  authStore.logout()
  router.push('/portal')
}
</script>

<template>
  <div class="portal-layout">
    <!-- 顶部导航：PC 为通栏（Logo + 搜索框 + 订单/优惠券/用户），H5 为吸顶精简导航 -->
    <header class="portal-header">
      <div class="header-inner">
        <router-link to="/portal" class="logo">ECops 商城</router-link>

        <!-- PC 搜索框 -->
        <div class="search-box">
          <input
            v-model="keyword"
            type="text"
            placeholder="搜索商品"
            aria-label="搜索商品"
            @keyup.enter="submitSearch"
          />
          <button class="search-submit" type="button" aria-label="搜索" @click="submitSearch">
            <svg class="icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round">
              <circle cx="11" cy="11" r="7" />
              <path d="m20 20-3.6-3.6" />
            </svg>
          </button>
        </div>

        <!-- H5 搜索折叠为放大镜图标 -->
        <button class="search-trigger" type="button" aria-label="搜索" @click="submitSearch">
          <svg class="icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round">
            <circle cx="11" cy="11" r="7" />
            <path d="m20 20-3.6-3.6" />
          </svg>
        </button>

        <nav class="header-actions">
          <router-link class="header-action" to="/portal">首页</router-link>
          <router-link class="header-action" to="/portal/orders">我的订单</router-link>
          <router-link class="header-action" to="/portal/coupons">我的优惠券</router-link>
          <template v-if="authStore.isLoggedIn">
            <router-link class="header-action header-user-link" to="/portal/profile">
              {{ authStore.user?.nickname || authStore.user?.username }}
            </router-link>
            <router-link v-if="authStore.isStaff" class="header-action" to="/admin">运营后台</router-link>
            <button class="header-action" type="button" @click="handleLogout">退出</button>
          </template>
          <template v-else>
            <router-link class="header-action" to="/login">登录</router-link>
            <router-link class="header-action" to="/register">注册</router-link>
          </template>
        </nav>
      </div>
    </header>

    <!-- 主内容区：通栏背景 + 定宽容器 -->
    <main class="portal-main">
      <div class="portal-container">
        <router-view />
      </div>
    </main>

    <!-- H5 底部固定 Tab 栏 -->
    <nav class="portal-tabbar" aria-label="底部导航">
      <router-link
        to="/portal"
        class="tab"
        :class="{ 'is-active': route.path === '/portal' }"
      >
        <svg class="tab-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
          <path d="M3 10.5 12 3l9 7.5" />
          <path d="M5.5 9.5V21h13V9.5" />
        </svg>
        <span>首页</span>
      </router-link>

      <router-link
        to="/portal/orders"
        class="tab"
        :class="{ 'is-active': route.path.startsWith('/portal/orders') }"
      >
        <svg class="tab-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
          <path d="M5 3h14v18l-3-2-2 2-2-2-2 2-2-2-3 2V3z" />
          <path d="M9 8h6M9 12h6" />
        </svg>
        <span>订单</span>
      </router-link>

      <router-link
        to="/portal/coupons"
        class="tab"
        :class="{ 'is-active': route.path.startsWith('/portal/coupons') }"
      >
        <svg class="tab-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
          <path d="M3 7a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2v3a2 2 0 0 0 0 4v3a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-3a2 2 0 0 0 0-4V7z" />
          <path d="M12 8v8" stroke-dasharray="2 2" />
        </svg>
        <span>优惠券</span>
      </router-link>

      <router-link
        to="/portal/profile"
        class="tab"
        :class="{ 'is-active': route.path.startsWith('/portal/profile') || route.path.startsWith('/portal/addresses') }"
      >
        <svg class="tab-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round">
          <circle cx="12" cy="8" r="4" />
          <path d="M4.5 21c0-4 3.4-6.5 7.5-6.5s7.5 2.5 7.5 6.5" />
        </svg>
        <span>我的</span>
      </router-link>
    </nav>
  </div>
</template>

<style scoped>
.portal-layout {
  display: flex;
  flex-direction: column;
  min-height: 100vh;
  overflow-x: clip;
  background: #f5f5f5;
}

/* ---------- 顶部导航 ---------- */
.portal-header {
  position: sticky;
  top: 0;
  z-index: 100;
  background: #fff;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.08);
}

.header-inner {
  display: flex;
  align-items: center;
  gap: 24px;
  height: 64px;
  max-width: 1200px;
  margin: 0 auto;
  padding: 0 16px;
  box-sizing: border-box;
}

.logo {
  flex-shrink: 0;
  font-size: 20px;
  font-weight: 700;
  letter-spacing: 0.5px;
  color: #ff5000;
  text-decoration: none;
}

.icon {
  width: 22px;
  height: 22px;
  flex-shrink: 0;
}

.search-box {
  display: flex;
  flex: 1;
  max-width: 520px;
  height: 40px;
  border: 2px solid #ff5000;
  border-radius: 20px;
  overflow: hidden;
  background: #fff;
}

.search-box input {
  flex: 1;
  min-width: 0;
  padding: 0 16px;
  border: none;
  outline: none;
  background: transparent;
  font-size: 14px;
  color: #303133;
}

.search-box input::placeholder {
  color: #bbb;
}

.search-submit {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 56px;
  border: none;
  background: #ff5000;
  color: #fff;
  cursor: pointer;
}

.search-trigger {
  display: none;
  align-items: center;
  justify-content: center;
  width: 36px;
  height: 36px;
  border: none;
  background: transparent;
  color: #303133;
  cursor: pointer;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 18px;
  margin-left: auto;
}

.header-action {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 0;
  border: none;
  background: transparent;
  font-size: 14px;
  color: #303133;
  text-decoration: none;
  cursor: pointer;
  white-space: nowrap;
}

.header-action:hover {
  color: #ff5000;
}

.header-user {
  max-width: 110px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 13px;
  color: #909399;
}

.header-user-link:hover {
  color: #ff5000;
}

/* ---------- 主内容区：通栏背景 + 定宽容器 ---------- */
.portal-main {
  flex: 1;
  min-width: 0;
  background: #fff;
}

.portal-container {
  max-width: 1200px;
  margin: 0 auto;
  padding: 20px 16px 40px;
  box-sizing: border-box;
}

/* ---------- H5 底部 Tab 栏（PC 隐藏） ---------- */
.portal-tabbar {
  display: none;
}

.tab {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 2px;
  padding: 0;
  border: none;
  background: transparent;
  font-size: 11px;
  color: #909399;
  text-decoration: none;
  cursor: pointer;
}

.tab.is-active {
  color: #ff5000;
}

.tab-icon {
  width: 22px;
  height: 22px;
}

/* ---------- H5 断点 ---------- */
@media (max-width: 767px) {
  .header-inner {
    flex-wrap: wrap;
    gap: 8px 12px;
    height: auto;
    padding: 8px 12px;
  }

  .logo {
    flex: 1;
    max-width: none;
    padding: 4px 0;
    font-size: 17px;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  /* H5 顶部保留真实搜索输入框：全宽第二行，输入后回车或点击按钮提交 */
  .search-box {
    display: flex;
    order: 3;
    flex: 0 0 100%;
    max-width: none;
    height: 40px;
    box-sizing: border-box;
  }

  .search-box input {
    padding: 0 14px;
    font-size: 16px;
  }

  .search-submit {
    width: 48px;
  }

  .search-trigger {
    display: none;
  }

  /* H5 已有底部 Tab 栏承载订单/优惠券/我的入口，顶部右侧隐藏 */
  .header-actions {
    display: none;
  }

  .portal-container {
    padding: 12px 12px 24px;
  }

  .portal-main {
    padding-bottom: 56px;
  }

  .portal-tabbar {
    display: flex;
    position: fixed;
    right: 0;
    bottom: 0;
    left: 0;
    z-index: 100;
    height: 56px;
    padding-bottom: env(safe-area-inset-bottom);
    background: #fff;
    border-top: 1px solid #ebeef5;
  }
}
</style>
