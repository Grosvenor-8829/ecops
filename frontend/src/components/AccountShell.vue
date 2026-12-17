<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { useAuthStore } from '../stores/auth'

const route = useRoute()
const authStore = useAuthStore()

const navRef = ref<HTMLElement | null>(null)
const indicatorStyle = ref<Record<string, string>>({
  transform: 'translateY(0px)',
  height: '0px',
  opacity: '0',
})

/** 让激活指示块在侧栏菜单之间平滑滑动（参考 Lucian 040 / 048 的局部指示器动效） */
function updateIndicator() {
  const nav = navRef.value
  if (!nav) {
    return
  }
  const active = nav.querySelector<HTMLElement>('.account-nav-link.is-active')
  if (!active) {
    indicatorStyle.value = { ...indicatorStyle.value, opacity: '0' }
    return
  }
  const navRect = nav.getBoundingClientRect()
  const activeRect = active.getBoundingClientRect()
  const top = activeRect.top - navRect.top - nav.clientTop
  indicatorStyle.value = {
    transform: `translateY(${top}px)`,
    height: `${activeRect.height}px`,
    opacity: '1',
  }
}

interface AccountNavItem {
  label: string
  to: string
  icon: 'user' | 'order' | 'coupon' | 'pin' | 'message'
}

const navItems: AccountNavItem[] = [
  { label: '个人中心', to: '/portal/profile', icon: 'user' },
  { label: '我的订单', to: '/portal/orders', icon: 'order' },
  { label: '我的优惠券', to: '/portal/coupons', icon: 'coupon' },
  { label: '收货地址', to: '/portal/addresses', icon: 'pin' },
  { label: '消息中心', to: '/portal/messages', icon: 'message' },
]

const user = computed(() => authStore.user)

const displayName = computed(() => user.value?.nickname || user.value?.username || '用户')

const avatarText = computed(() => {
  const name = displayName.value.trim()
  return name ? name.slice(0, 1).toUpperCase() : 'U'
})

const roleLabel = computed(() => {
  if (user.value?.roleName) {
    return user.value.roleName
  }
  return user.value?.roleCode || 'USER'
})

function isActive(path: string) {
  return route.path === path || route.path.startsWith(`${path}/`)
}

watch(
  () => route.fullPath,
  () => {
    nextTick(updateIndicator)
  },
)

onMounted(() => {
  nextTick(updateIndicator)
  window.addEventListener('resize', updateIndicator)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', updateIndicator)
})
</script>

<template>
  <div class="account-shell">
    <!-- PC 端账号中心侧栏；移动端隐藏，由底部 Tab 与页面入口承担 -->
    <aside class="account-aside" aria-label="个人中心导航">
      <div class="account-user">
        <span class="account-avatar" aria-hidden="true">{{ avatarText }}</span>
        <div class="account-user-main">
          <span class="account-user-name">{{ displayName }}</span>
          <span class="account-user-role">{{ roleLabel }}</span>
        </div>
      </div>

      <nav ref="navRef" class="account-nav">
        <span class="account-nav-indicator" :style="indicatorStyle" aria-hidden="true"></span>
        <router-link
          v-for="item in navItems"
          :key="item.to"
          :to="item.to"
          class="account-nav-link"
          :class="{ 'is-active': isActive(item.to) }"
          :aria-current="isActive(item.to) ? 'page' : undefined"
        >
          <svg class="nav-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
            <template v-if="item.icon === 'user'">
              <circle cx="12" cy="8" r="4" />
              <path d="M4.5 21c0-4 3.4-6.5 7.5-6.5s7.5 2.5 7.5 6.5" />
            </template>
            <template v-else-if="item.icon === 'order'">
              <path d="M6 3.5h12a1 1 0 0 1 1 1V21l-3-2-2 2-2-2-2 2-2-2-3 2V4.5a1 1 0 0 1 1-1Z" />
              <path d="M9 8.5h6M9 12.5h6" />
            </template>
            <template v-else-if="item.icon === 'coupon'">
              <path d="M4 7.5A1.5 1.5 0 0 1 5.5 6h13A1.5 1.5 0 0 1 20 7.5v2a2.5 2.5 0 0 0 0 5v2a1.5 1.5 0 0 1-1.5 1.5h-13A1.5 1.5 0 0 1 4 16.5v-2a2.5 2.5 0 0 0 0-5v-2Z" />
              <path d="M9.5 9v6" stroke-dasharray="2 2" />
            </template>
            <template v-else-if="item.icon === 'pin'">
              <path d="M12 21s6.5-5.6 6.5-11a6.5 6.5 0 1 0-13 0c0 5.4 6.5 11 6.5 11Z" />
              <circle cx="12" cy="10" r="2.3" />
            </template>
            <template v-else>
              <path d="M4 5h16a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1H9l-5 4V6a1 1 0 0 1 1-1z" />
              <path d="M8 9h8M8 13h5" />
            </template>
          </svg>
          <span>{{ item.label }}</span>
        </router-link>

        <router-link v-if="authStore.isStaff" to="/admin" class="account-nav-link account-nav-admin">
          <svg class="nav-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
            <rect x="3.5" y="4" width="17" height="16" rx="2" />
            <path d="M3.5 9h17M9 9v11" />
          </svg>
          <span>运营后台</span>
        </router-link>
      </nav>
    </aside>

    <div class="account-main">
      <slot />
    </div>
  </div>
</template>

<style scoped>
.account-shell {
  display: grid;
  grid-template-columns: 216px minmax(0, 1fr);
  align-items: start;
  gap: 20px;
  min-width: 0;
}

.account-aside {
  position: sticky;
  top: 84px;
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-width: 0;
}

.account-user {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 14px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-bg-surface);
}

.account-avatar {
  flex: 0 0 42px;
  width: 42px;
  height: 42px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  border: 1px solid var(--portal-brand-border);
  background: var(--portal-brand-soft);
  color: var(--portal-brand-ink);
  font-size: var(--text-lg);
  font-weight: 700;
}

.account-user-main {
  display: flex;
  flex-direction: column;
  min-width: 0;
  gap: 2px;
}

.account-user-name {
  font-size: var(--text-base);
  font-weight: 600;
  color: var(--color-text-1);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.account-user-role {
  font-size: var(--text-xs);
  color: var(--color-text-3);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.account-nav {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 6px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-bg-surface);
}

.account-nav-indicator {
  position: absolute;
  top: 0;
  right: 6px;
  left: 6px;
  z-index: 0;
  border-radius: var(--radius-sm);
  background: var(--portal-brand-soft);
  pointer-events: none;
  transition:
    transform 180ms var(--ease-out),
    height 180ms var(--ease-out),
    opacity 120ms linear;
}

.account-nav-link {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: center;
  gap: 10px;
  min-height: 42px;
  padding: 0 12px;
  border-radius: var(--radius-sm);
  background: transparent;
  font-size: var(--text-base);
  font-weight: 500;
  color: var(--color-text-2);
  text-decoration: none;
  transition:
    background-color var(--dur-fast) var(--ease-out),
    color var(--dur-fast) var(--ease-out);
}

.account-nav-link:hover {
  background: var(--color-bg-hover);
  color: var(--color-text-1);
}

.account-nav-link.is-active {
  background: transparent;
  color: var(--portal-brand-ink);
  font-weight: 600;
}

.account-nav-link.is-active:hover {
  background: transparent;
}

.nav-icon {
  width: 18px;
  height: 18px;
  flex-shrink: 0;
  color: var(--color-text-3);
}

.account-nav-link.is-active .nav-icon,
.account-nav-link:hover .nav-icon {
  color: var(--portal-brand-ink);
}

.account-nav-admin {
  margin-top: 4px;
  border-top: 1px solid var(--color-border);
  border-radius: 0 0 var(--radius-sm) var(--radius-sm);
  padding-top: 4px;
  min-height: 46px;
}

.account-main {
  min-width: 0;
}

@media (max-width: 767px) {
  .account-shell {
    display: block;
  }

  .account-aside {
    display: none;
  }
}

@media (prefers-reduced-motion: reduce) {
  .account-nav-link,
  .account-nav-indicator {
    transition: none;
  }
}
</style>
