<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import { getUnreadMessageCount, listMyCart } from '../api/portal'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()

const keyword = ref(typeof route.query.keyword === 'string' ? route.query.keyword : '')
const cartCount = ref(0)
const unreadCount = ref(0)
const searchOpen = ref(false)
const searchInputRef = ref<HTMLInputElement | null>(null)
const RECENT_SEARCH_KEY = 'ecops_recent_searches'
const recentSearches = ref<string[]>([])

const isCategoriesActive = computed(
  () => route.path === '/portal' && route.query.categories === '1',
)

const isHomeActive = computed(
  () => route.path === '/portal' && route.query.categories !== '1',
)

const isOrdersActive = computed(() => route.path.startsWith('/portal/orders'))

const isMineActive = computed(() =>
  ['/portal/profile', '/portal/addresses', '/portal/coupons'].some((path) =>
    route.path.startsWith(path),
  ),
)

/** 商品详情/确认订单进入沉浸式购买流程：移动端隐藏底部 Tab，避免双底栏占用屏幕 */
const immersive = computed(
  () =>
    route.path.startsWith('/portal/products/') ||
    route.path.startsWith('/portal/order/confirm'),
)

const userInitial = computed(() => {
  const name = (authStore.user?.nickname || authStore.user?.username || 'U').trim()
  return name ? name.slice(0, 1).toUpperCase() : 'U'
})

const showCartBadge = computed(() => authStore.isLoggedIn && cartCount.value > 0)
const showUnreadBadge = computed(() => authStore.isLoggedIn && unreadCount.value > 0)

watch(
  () => route.query.keyword,
  (value) => {
    keyword.value = typeof value === 'string' ? value : ''
  },
)

watch(searchOpen, (open) => {
  document.body.style.overflow = open ? 'hidden' : ''
})

async function refreshCartCount() {
  if (!authStore.isLoggedIn) {
    cartCount.value = 0
    return
  }
  try {
    const cart = await listMyCart()
    cartCount.value = cart.length
  } catch {
    // 角标加载失败不影响页面浏览
  }
}

async function refreshUnreadCount() {
  if (!authStore.isLoggedIn) {
    unreadCount.value = 0
    return
  }
  try {
    const unread = await getUnreadMessageCount()
    unreadCount.value = unread.total ?? 0
  } catch {
    // 角标加载失败不影响页面浏览
  }
}

async function refreshBadges() {
  if (!authStore.isLoggedIn) {
    cartCount.value = 0
    unreadCount.value = 0
    return
  }
  await Promise.all([refreshCartCount(), refreshUnreadCount()])
}

function badgeText(value: number) {
  return value > 99 ? '99+' : String(value)
}

function handleCartUpdated() {
  refreshCartCount()
}

function handleUnreadUpdated() {
  refreshUnreadCount()
}

function submitSearch() {
  const kw = keyword.value.trim()
  rememberSearch(kw)
  closeSearch()
  router.push({ path: '/portal', query: kw ? { keyword: kw } : {} })
}

function loadRecentSearches() {
  try {
    const raw = localStorage.getItem(RECENT_SEARCH_KEY)
    const parsed = raw ? JSON.parse(raw) : []
    if (Array.isArray(parsed)) {
      recentSearches.value = parsed
        .filter((item): item is string => typeof item === 'string' && item.trim().length > 0)
        .slice(0, 6)
    }
  } catch {
    recentSearches.value = []
  }
}

function rememberSearch(value: string) {
  if (!value) {
    return
  }
  const next = [value, ...recentSearches.value.filter((item) => item !== value)].slice(0, 6)
  recentSearches.value = next
  try {
    localStorage.setItem(RECENT_SEARCH_KEY, JSON.stringify(next))
  } catch {
    // 本地存储不可用时忽略
  }
}

function clearRecentSearches() {
  recentSearches.value = []
  try {
    localStorage.removeItem(RECENT_SEARCH_KEY)
  } catch {
    // 忽略
  }
}

function submitRecentSearch(value: string) {
  keyword.value = value
  submitSearch()
}

async function openSearch() {
  searchOpen.value = true
  await nextTick()
  searchInputRef.value?.focus()
}

function closeSearch() {
  searchOpen.value = false
}

function openCategories() {
  closeSearch()
  router.push({ path: '/portal', query: { categories: '1' } })
}

function handleKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape' && searchOpen.value) {
    closeSearch()
  }
}

function handleLogout() {
  authStore.logout()
  router.push('/portal')
}

watch(
  () => authStore.isLoggedIn,
  () => {
    refreshBadges()
  },
)

watch(
  () => route.fullPath,
  () => {
    closeSearch()
    refreshBadges()
  },
)

onMounted(() => {
  refreshBadges()
  loadRecentSearches()
  window.addEventListener('ecops:cart-updated', handleCartUpdated)
  window.addEventListener('ecops:unread-updated', handleUnreadUpdated)
  window.addEventListener('keydown', handleKeydown)
})

onBeforeUnmount(() => {
  window.removeEventListener('ecops:cart-updated', handleCartUpdated)
  window.removeEventListener('ecops:unread-updated', handleUnreadUpdated)
  window.removeEventListener('keydown', handleKeydown)
  document.body.style.overflow = ''
})
</script>

<template>
  <div class="portal-layout" :class="{ 'portal-layout--immersive': immersive }">
    <!-- 顶部导航：PC 为单行（Logo + 搜索 + 入口），移动端为精简吸顶导航 -->
    <header class="portal-header">
      <div class="header-inner">
        <router-link to="/portal" class="logo" aria-label="ECops 商城首页">
          <span class="logo-mark" aria-hidden="true">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round">
              <path d="M5.5 8.5h13l1 10.5h-15l1-10.5Z" />
              <path d="M9 8.5V7a3 3 0 0 1 6 0v1.5" />
            </svg>
          </span>
          <span class="logo-text">ECops 商城</span>
        </router-link>

        <!-- PC 搜索框 -->
        <form class="search-box" role="search" @submit.prevent="submitSearch">
          <svg class="icon search-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true">
            <circle cx="11" cy="11" r="7" />
            <path d="m20 20-3.6-3.6" />
          </svg>
          <input
            v-model="keyword"
            type="search"
            placeholder="搜索商品名称、分类"
            aria-label="搜索商品"
            enterkeyhint="search"
          />
          <button class="search-submit" type="submit">搜索</button>
        </form>

        <!-- PC 右侧操作区 -->
        <nav class="header-actions" aria-label="主导航">
          <router-link class="header-action" :class="{ 'is-current': isHomeActive }" to="/portal">首页</router-link>
          <router-link class="header-action" :class="{ 'is-current': route.path.startsWith('/portal/cart') }" to="/portal/cart">
            <svg class="action-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
              <circle cx="9" cy="20" r="1.5" />
              <circle cx="18" cy="20" r="1.5" />
              <path d="M3 4h2l2.5 11h10.5l2-8H6" />
            </svg>
            购物车
            <span v-if="showCartBadge" class="nav-badge">{{ badgeText(cartCount) }}</span>
          </router-link>
          <router-link class="header-action" :class="{ 'is-current': route.path.startsWith('/portal/messages') }" to="/portal/messages">
            <svg class="action-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
              <path d="M4 5h16a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1H9l-5 4V6a1 1 0 0 1 1-1z" />
              <path d="M8 9h8M8 13h5" />
            </svg>
            消息
            <span v-if="showUnreadBadge" class="nav-badge">{{ badgeText(unreadCount) }}</span>
          </router-link>
          <template v-if="authStore.isLoggedIn">
            <router-link class="header-action header-user-link" to="/portal/profile">
              <span class="header-avatar" aria-hidden="true">{{ userInitial }}</span>
              <span class="header-username">{{ authStore.user?.nickname || authStore.user?.username }}</span>
            </router-link>
            <router-link v-if="authStore.isStaff" class="header-action header-admin-link" to="/admin">运营后台</router-link>
            <button class="header-action" type="button" @click="handleLogout">退出</button>
          </template>
          <template v-else>
            <router-link class="header-action" to="/login">登录</router-link>
            <router-link class="header-action header-register-link" to="/register">注册</router-link>
          </template>
        </nav>

        <!-- 移动端右侧图标：搜索 / 购物车 / 消息（保留全部功能入口） -->
        <div class="mobile-header-actions">
          <button class="mobile-icon-btn" type="button" aria-label="搜索商品" @click="openSearch">
            <svg class="icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true">
              <circle cx="11" cy="11" r="7" />
              <path d="m20 20-3.6-3.6" />
            </svg>
          </button>
          <router-link class="mobile-icon-btn" to="/portal/cart" aria-label="购物车">
            <svg class="icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
              <circle cx="9" cy="20" r="1.5" />
              <circle cx="18" cy="20" r="1.5" />
              <path d="M3 4h2l2.5 11h10.5l2-8H6" />
            </svg>
            <span v-if="showCartBadge" class="nav-badge mobile-badge">{{ badgeText(cartCount) }}</span>
          </router-link>
          <router-link class="mobile-icon-btn" to="/portal/messages" aria-label="消息中心">
            <svg class="icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
              <path d="M4 5h16a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1H9l-5 4V6a1 1 0 0 1 1-1z" />
              <path d="M8 9h8M8 13h5" />
            </svg>
            <span v-if="showUnreadBadge" class="nav-badge mobile-badge">{{ badgeText(unreadCount) }}</span>
          </router-link>
        </div>
      </div>
    </header>

    <!-- 主内容区：通栏背景 + 定宽容器 + 克制的页面切换 -->
    <main class="portal-main">
      <div class="portal-container">
        <router-view v-slot="{ Component }">
          <Transition name="page" mode="out-in">
            <component :is="Component" />
          </Transition>
        </router-view>
      </div>
    </main>

    <!-- H5 底部固定 Tab 栏：首页 / 分类 / 订单 / 我的（购买流程页面隐藏） -->
    <nav v-if="!immersive" class="portal-tabbar" aria-label="底部导航">
      <router-link
        to="/portal"
        class="tab"
        :class="{ 'is-active': isHomeActive }"
        :aria-current="isHomeActive ? 'page' : undefined"
      >
        <span class="tab-icon-wrap">
          <svg class="tab-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
            <path d="M3 10.5 12 3l9 7.5" />
            <path d="M5.5 9.5V21h13V9.5" />
          </svg>
        </span>
        <span>首页</span>
      </router-link>

      <button
        type="button"
        class="tab"
        :class="{ 'is-active': isCategoriesActive }"
        :aria-current="isCategoriesActive ? 'page' : undefined"
        @click="openCategories"
      >
        <span class="tab-icon-wrap">
          <svg class="tab-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
            <rect x="3.5" y="3.5" width="7" height="7" rx="1.5" />
            <rect x="13.5" y="3.5" width="7" height="7" rx="1.5" />
            <rect x="3.5" y="13.5" width="7" height="7" rx="1.5" />
            <rect x="13.5" y="13.5" width="7" height="7" rx="1.5" />
          </svg>
        </span>
        <span>分类</span>
      </button>

      <router-link
        to="/portal/orders"
        class="tab"
        :class="{ 'is-active': isOrdersActive }"
        :aria-current="isOrdersActive ? 'page' : undefined"
      >
        <span class="tab-icon-wrap">
          <svg class="tab-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
            <path d="M6 3.5h12a1 1 0 0 1 1 1V21l-3-2-2 2-2-2-2 2-2-2-3 2V4.5a1 1 0 0 1 1-1Z" />
            <path d="M9 8.5h6M9 12.5h6" />
          </svg>
        </span>
        <span>订单</span>
      </router-link>

      <router-link
        to="/portal/profile"
        class="tab"
        :class="{ 'is-active': isMineActive }"
        :aria-current="isMineActive ? 'page' : undefined"
      >
        <span class="tab-icon-wrap">
          <svg class="tab-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true">
            <circle cx="12" cy="8" r="4" />
            <path d="M4.5 21c0-4 3.4-6.5 7.5-6.5s7.5 2.5 7.5 6.5" />
          </svg>
        </span>
        <span>我的</span>
      </router-link>
    </nav>

    <!-- H5 搜索浮层 -->
    <Teleport to="body">
      <Transition name="search-overlay">
        <div
          v-if="searchOpen"
          class="search-overlay"
          role="dialog"
          aria-modal="true"
          aria-label="搜索商品"
          @click.self="closeSearch"
        >
          <div class="search-sheet">
            <form class="search-sheet-bar" role="search" @submit.prevent="submitSearch">
              <button class="search-sheet-back" type="button" aria-label="关闭搜索" @click="closeSearch">
                <svg class="icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                  <path d="m15 5-7 7 7 7" />
                </svg>
              </button>
              <div class="search-sheet-field">
                <svg class="icon search-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true">
                  <circle cx="11" cy="11" r="7" />
                  <path d="m20 20-3.6-3.6" />
                </svg>
                <input
                  ref="searchInputRef"
                  v-model="keyword"
                  type="search"
                  placeholder="搜索商品名称、分类"
                  aria-label="搜索商品"
                  enterkeyhint="search"
                />
                <button
                  v-if="keyword"
                  class="search-sheet-clear"
                  type="button"
                  aria-label="清空关键词"
                  @click="keyword = ''"
                >
                  <svg class="icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true">
                    <path d="M6 6l12 12M18 6 6 18" />
                  </svg>
                </button>
              </div>
              <button class="search-sheet-submit" type="submit">搜索</button>
            </form>
            <p class="search-sheet-hint">输入关键词后点击搜索，查看匹配的商品。</p>
            <div v-if="recentSearches.length" class="search-recent">
              <div class="search-recent-head">
                <span class="search-recent-title">最近搜索</span>
                <button type="button" class="search-recent-clear" @click="clearRecentSearches">清空</button>
              </div>
              <div class="search-recent-list">
                <button
                  v-for="item in recentSearches"
                  :key="item"
                  type="button"
                  class="search-recent-chip"
                  @click="submitRecentSearch(item)"
                >
                  {{ item }}
                </button>
              </div>
            </div>
          </div>
        </div>
      </Transition>
    </Teleport>
  </div>
</template>

<style scoped>
.portal-layout {
  display: flex;
  flex-direction: column;
  min-height: 100vh;
  min-height: 100dvh;
  overflow-x: clip;
  background: var(--color-bg-page);
}

/* ---------- 顶部导航 ---------- */
.portal-header {
  position: sticky;
  top: 0;
  z-index: var(--z-header);
  background: var(--color-bg-surface);
  border-bottom: 1px solid var(--color-border);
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
  display: inline-flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
  min-width: 0;
  min-height: 40px;
  color: var(--color-text-1);
  text-decoration: none;
  border-radius: var(--radius-sm);
}

.logo-mark {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 30px;
  height: 30px;
  flex-shrink: 0;
  border-radius: 9px;
  background: var(--portal-brand);
  color: #fff;
}

.logo-mark svg {
  width: 18px;
  height: 18px;
}

.logo-text {
  font-size: 18px;
  font-weight: 700;
  letter-spacing: 0.2px;
  white-space: nowrap;
}

.icon {
  width: 20px;
  height: 20px;
  flex-shrink: 0;
}

/* PC 搜索框 */
.search-box {
  display: flex;
  align-items: center;
  flex: 1;
  max-width: 480px;
  height: 40px;
  padding: 0 4px 0 12px;
  gap: 8px;
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-pill);
  background: var(--color-bg-subtle);
  transition:
    border-color var(--dur-base) var(--ease-out),
    background-color var(--dur-base) var(--ease-out),
    box-shadow var(--dur-base) var(--ease-out);
}

.search-box:focus-within {
  border-color: var(--portal-brand);
  background: var(--color-bg-surface);
  box-shadow: 0 0 0 3px var(--portal-focus-ring);
}

.search-icon {
  color: var(--color-text-3);
}

.search-box input {
  flex: 1;
  min-width: 0;
  height: 100%;
  padding: 0;
  border: none;
  outline: none;
  background: transparent;
  font-size: var(--text-base);
  color: var(--color-text-1);
  appearance: none;
}

.search-box input::placeholder,
.search-sheet-field input::placeholder {
  color: var(--color-text-3);
}

.search-box input::-webkit-search-cancel-button,
.search-sheet-field input::-webkit-search-cancel-button {
  display: none;
}

.search-submit {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  height: 32px;
  padding: 0 16px;
  border: none;
  border-radius: var(--radius-pill);
  background: var(--portal-brand);
  color: #fff;
  font-size: var(--text-sm);
  font-weight: 600;
  cursor: pointer;
  transition: background-color var(--dur-fast) var(--ease-out);
}

.search-submit:hover {
  background: var(--portal-brand-hover);
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 18px;
  margin-left: auto;
}

.header-action {
  position: relative;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  min-height: 36px;
  padding: 0 2px;
  border: none;
  border-radius: var(--radius-xs);
  background: transparent;
  font-size: var(--text-base);
  color: var(--color-text-2);
  text-decoration: none;
  cursor: pointer;
  white-space: nowrap;
  transition: color var(--dur-fast) var(--ease-out);
}

.header-action:hover,
.header-action.is-current {
  color: var(--portal-brand-ink);
}

.header-action.is-current {
  font-weight: 600;
}

.header-action::after {
  content: '';
  position: absolute;
  right: 2px;
  bottom: 4px;
  left: 2px;
  height: 2px;
  border-radius: 2px;
  background: var(--portal-brand);
  transform: scaleX(0);
  transform-origin: left center;
  transition: transform var(--dur-base) var(--ease-out);
}

.header-action.is-current::after {
  transform: scaleX(1);
}

.header-user-link {
  max-width: 150px;
  overflow: hidden;
}

.header-avatar {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  width: 26px;
  height: 26px;
  border-radius: 50%;
  border: 1px solid var(--portal-brand-border);
  background: var(--portal-brand-soft);
  color: var(--portal-brand-ink);
  font-size: var(--text-xs);
  font-weight: 700;
}

.header-username {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.action-icon {
  width: 17px;
  height: 17px;
  flex-shrink: 0;
  color: var(--color-text-3);
  transition: color var(--dur-fast) var(--ease-out);
}

.header-action:hover .action-icon,
.header-action.is-current .action-icon {
  color: var(--portal-brand-ink);
}

.header-admin-link {
  color: var(--portal-brand-ink);
}

.header-register-link {
  padding: 0 14px;
  border: 1px solid var(--portal-brand);
  border-radius: var(--radius-pill);
  color: var(--portal-brand-ink);
  font-weight: 600;
}

.header-register-link:hover {
  background: var(--portal-brand-soft);
}

.nav-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 17px;
  height: 17px;
  padding: 0 4px;
  border-radius: var(--radius-pill);
  background: var(--status-danger-fg);
  color: #fff;
  font-size: 11px;
  font-weight: 600;
  line-height: 1;
  box-sizing: border-box;
  font-variant-numeric: tabular-nums;
}

/* 移动端顶部图标按钮 */
.mobile-header-actions {
  display: none;
  align-items: center;
  margin-left: auto;
  gap: 2px;
}

.mobile-icon-btn {
  position: relative;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 44px;
  height: 44px;
  padding: 0;
  border: none;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--color-text-1);
  cursor: pointer;
  transition: background-color var(--dur-fast) var(--ease-out);
}

.mobile-icon-btn:active {
  background: var(--color-bg-subtle);
}

.mobile-icon-btn .icon {
  width: 22px;
  height: 22px;
}

.mobile-badge {
  position: absolute;
  top: 5px;
  left: 24px;
}

/* ---------- 主内容区 ---------- */
.portal-main {
  flex: 1;
  min-width: 0;
  background: var(--color-bg-page);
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
  position: relative;
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 2px;
  min-height: 56px;
  padding: 0;
  border: none;
  background: transparent;
  font-size: 11px;
  font-weight: 500;
  color: var(--color-text-3);
  text-decoration: none;
  cursor: pointer;
  transition: color var(--dur-fast) var(--ease-out);
}

.tab.is-active {
  color: var(--portal-brand-ink);
  font-weight: 600;
}

.tab-icon-wrap {
  position: relative;
  display: inline-flex;
  width: 24px;
  height: 24px;
  align-items: center;
  justify-content: center;
  border-radius: var(--radius-pill);
  transition: background-color var(--dur-base) var(--ease-out);
}

.tab.is-active .tab-icon-wrap {
  background: var(--portal-brand-soft);
}

.tab-icon {
  width: 22px;
  height: 22px;
}

/* ---------- H5 搜索浮层 ---------- */
.search-overlay {
  position: fixed;
  inset: 0;
  z-index: var(--z-overlay);
  display: flex;
  justify-content: center;
  background: rgba(15, 23, 28, 0.45);
  padding-top: env(safe-area-inset-top);
}

.search-sheet {
  width: 100%;
  max-width: 640px;
  max-height: 80vh;
  overflow-y: auto;
  align-self: flex-start;
  padding: 10px 12px 16px;
  border-radius: 0 0 var(--radius-lg) var(--radius-lg);
  background: var(--color-bg-surface);
  box-shadow: var(--shadow-md);
}

.search-sheet-bar {
  display: flex;
  align-items: center;
  gap: 8px;
}

.search-sheet-back {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 44px;
  height: 44px;
  flex-shrink: 0;
  padding: 0;
  border: none;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--color-text-1);
  cursor: pointer;
}

.search-sheet-back:active {
  background: var(--color-bg-subtle);
}

.search-sheet-field {
  display: flex;
  align-items: center;
  flex: 1;
  min-width: 0;
  height: 44px;
  gap: 8px;
  padding: 0 10px;
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  background: var(--color-bg-subtle);
  transition:
    border-color var(--dur-fast) var(--ease-out),
    box-shadow var(--dur-fast) var(--ease-out);
}

.search-sheet-field:focus-within {
  border-color: var(--portal-brand);
  background: var(--color-bg-surface);
  box-shadow: 0 0 0 3px var(--portal-focus-ring);
}

.search-sheet-field input {
  flex: 1;
  min-width: 0;
  height: 100%;
  padding: 0;
  border: none;
  outline: none;
  background: transparent;
  font-size: 16px;
  color: var(--color-text-1);
  appearance: none;
}

.search-sheet-clear {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  flex-shrink: 0;
  padding: 0;
  border: none;
  border-radius: var(--radius-pill);
  background: transparent;
  color: var(--color-text-3);
  cursor: pointer;
}

.search-sheet-clear .icon {
  width: 16px;
  height: 16px;
}

.search-sheet-submit {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  min-width: 64px;
  height: 44px;
  padding: 0 14px;
  border: none;
  border-radius: var(--radius-sm);
  background: var(--portal-brand);
  color: #fff;
  font-size: var(--text-base);
  font-weight: 600;
  cursor: pointer;
  transition: background-color var(--dur-fast) var(--ease-out);
}

.search-sheet-submit:active,
.search-sheet-submit:hover {
  background: var(--portal-brand-hover);
}

.search-sheet-hint {
  margin: 12px 4px 0;
  font-size: var(--text-sm);
  color: var(--color-text-3);
}

.search-recent {
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid var(--color-border);
}

.search-recent-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 8px;
}

.search-recent-title {
  font-size: var(--text-sm);
  font-weight: 600;
  color: var(--color-text-2);
}

.search-recent-clear {
  min-height: 28px;
  padding: 0 4px;
  border: none;
  background: transparent;
  color: var(--color-text-3);
  font-size: var(--text-xs);
  cursor: pointer;
}

.search-recent-clear:hover {
  color: var(--portal-brand-ink);
}

.search-recent-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.search-recent-chip {
  max-width: 100%;
  min-height: 36px;
  padding: 0 12px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-pill);
  background: var(--color-bg-surface);
  color: var(--color-text-2);
  font-size: var(--text-sm);
  cursor: pointer;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  transition:
    border-color var(--dur-fast) var(--ease-out),
    background-color var(--dur-fast) var(--ease-out);
}

.search-recent-chip:hover {
  border-color: var(--portal-brand-border);
  background: var(--portal-brand-soft);
  color: var(--portal-brand-ink);
}

.search-overlay-enter-active,
.search-overlay-leave-active {
  transition: opacity var(--dur-base) var(--ease-out);
}

.search-overlay-enter-active .search-sheet,
.search-overlay-leave-active .search-sheet {
  transition: transform var(--dur-base) var(--ease-out);
}

.search-overlay-enter-from,
.search-overlay-leave-to {
  opacity: 0;
}

.search-overlay-enter-from .search-sheet,
.search-overlay-leave-to .search-sheet {
  transform: translateY(-12px);
}

/* ---------- H5 断点 ---------- */
@media (max-width: 767px) {
  .header-inner {
    gap: 8px;
    height: 56px;
    padding: 0 6px 0 12px;
  }

  .logo {
    gap: 7px;
    min-height: 44px;
  }

  .logo-mark {
    width: 28px;
    height: 28px;
  }

  .logo-text {
    font-size: 16px;
  }

  .search-box {
    display: none;
  }

  .header-actions {
    display: none;
  }

  .mobile-header-actions {
    display: flex;
  }

  .search-recent-chip {
    min-height: 44px;
    padding: 0 14px;
  }

  .search-recent-clear {
    min-height: 44px;
    min-width: 44px;
  }

  .portal-container {
    padding: 12px 12px 20px;
  }

  .portal-main {
    padding-bottom: calc(56px + env(safe-area-inset-bottom));
  }

  .portal-layout--immersive .portal-main {
    padding-bottom: 0;
  }

  .portal-tabbar {
    display: flex;
    position: fixed;
    right: 0;
    bottom: 0;
    left: 0;
    z-index: var(--z-tabbar);
    height: calc(56px + env(safe-area-inset-bottom));
    padding-bottom: env(safe-area-inset-bottom);
    background: var(--color-bg-surface);
    border-top: 1px solid var(--color-border);
  }
}

@media (prefers-reduced-motion: reduce) {
  .search-overlay-enter-active,
  .search-overlay-leave-active,
  .search-overlay-enter-active .search-sheet,
  .search-overlay-leave-active .search-sheet {
    transition: none;
  }

  .search-overlay-enter-from .search-sheet,
  .search-overlay-leave-to .search-sheet {
    transform: none;
  }

  .header-action::after {
    transition: none;
  }
}
</style>
