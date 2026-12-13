<script setup lang="ts">
import { useRoute } from 'vue-router'

const route = useRoute()
</script>

<template>
  <div class="portal-layout">
    <!-- 顶部导航：PC 为通栏（Logo + 搜索框 + 购物车/个人中心），H5 为吸顶精简导航 -->
    <header class="portal-header">
      <div class="header-inner">
        <router-link to="/portal" class="logo">ECops 商城</router-link>

        <!-- PC 搜索框 -->
        <div class="search-box">
          <input type="text" placeholder="搜索商品" aria-label="搜索商品" />
          <button class="search-submit" type="button" aria-label="搜索">
            <svg class="icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round">
              <circle cx="11" cy="11" r="7" />
              <path d="m20 20-3.6-3.6" />
            </svg>
          </button>
        </div>

        <!-- H5 搜索折叠为放大镜图标 -->
        <button class="search-trigger" type="button" aria-label="搜索">
          <svg class="icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round">
            <circle cx="11" cy="11" r="7" />
            <path d="m20 20-3.6-3.6" />
          </svg>
        </button>

        <nav class="header-actions">
          <button class="header-action" type="button" title="购物车">
            <svg class="icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
              <path d="M2.5 3h2.2l2.2 11.2a1 1 0 0 0 1 .8h9.5a1 1 0 0 0 1-.8L20 7H6.2" />
              <circle cx="9.5" cy="20" r="1.4" />
              <circle cx="18" cy="20" r="1.4" />
            </svg>
            <span>购物车</span>
          </button>
          <button class="header-action" type="button" title="个人中心">
            <svg class="icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round">
              <circle cx="12" cy="8" r="4" />
              <path d="M4.5 21c0-4 3.4-6.5 7.5-6.5s7.5 2.5 7.5 6.5" />
            </svg>
            <span>个人中心</span>
          </button>
        </nav>
      </div>
    </header>

    <!-- 主内容区：通栏背景 + 定宽容器，后续放筛选条与商品列表 -->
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

      <button class="tab" type="button" title="分类（后续切片实现）">
        <svg class="tab-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
          <rect x="4" y="4" width="6.5" height="6.5" rx="1" />
          <rect x="13.5" y="4" width="6.5" height="6.5" rx="1" />
          <rect x="4" y="13.5" width="6.5" height="6.5" rx="1" />
          <rect x="13.5" y="13.5" width="6.5" height="6.5" rx="1" />
        </svg>
        <span>分类</span>
      </button>

      <button class="tab" type="button" title="购物车（后续切片实现）">
        <svg class="tab-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
          <path d="M2.5 3h2.2l2.2 11.2a1 1 0 0 0 1 .8h9.5a1 1 0 0 0 1-.8L20 7H6.2" />
          <circle cx="9.5" cy="20" r="1.4" />
          <circle cx="18" cy="20" r="1.4" />
        </svg>
        <span>购物车</span>
      </button>

      <button class="tab" type="button" title="我的（后续切片实现）">
        <svg class="tab-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round">
          <circle cx="12" cy="8" r="4" />
          <path d="M4.5 21c0-4 3.4-6.5 7.5-6.5s7.5 2.5 7.5 6.5" />
        </svg>
        <span>我的</span>
      </button>
    </nav>
  </div>
</template>

<style scoped>
.portal-layout {
  display: flex;
  flex-direction: column;
  min-height: 100vh;
  overflow-x: hidden;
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
  gap: 24px;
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
  cursor: pointer;
}

.header-action:hover {
  color: #ff5000;
}

/* ---------- 主内容区：通栏背景 + 定宽容器 ---------- */
.portal-main {
  flex: 1;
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
    gap: 8px;
    height: 52px;
    padding: 0 12px;
  }

  .logo {
    max-width: 55vw;
    padding: 12px 0; /* 保证 Logo 链接点击高度不小于 44px */
    font-size: 17px;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  .search-box {
    display: none;
  }

  .search-trigger {
    display: inline-flex;
    width: 44px;
    height: 44px;
    margin-left: auto;
  }

  /* H5 已有底部 Tab 栏承载购物车/我的入口，顶部右侧图标隐藏，避免冗余 */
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
