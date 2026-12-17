<script setup lang="ts">
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '../../stores/auth'
import AccountShell from '../../components/AccountShell.vue'

interface OrderShortcut {
  label: string
  status: number
  icon: 'pay' | 'package' | 'truck' | 'done'
}

const router = useRouter()
const authStore = useAuthStore()

const orderShortcuts: OrderShortcut[] = [
  { label: '待付款', status: 10, icon: 'pay' },
  { label: '待发货', status: 20, icon: 'package' },
  { label: '已发货', status: 30, icon: 'truck' },
  { label: '已完成', status: 40, icon: 'done' },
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

function goOrders(status?: number) {
  if (status) {
    router.push({ path: '/portal/orders', query: { status: String(status) } })
  } else {
    router.push('/portal/orders')
  }
}

function handleLogout() {
  authStore.logout()
  ElMessage.success('已退出登录')
  router.replace('/portal')
}
</script>

<template>
  <AccountShell>
  <div class="profile-page">
    <section class="profile-card" aria-label="用户信息">
      <div class="avatar" aria-hidden="true">{{ avatarText }}</div>
      <div class="profile-main">
        <div class="profile-name-row">
          <h1 class="profile-name">{{ displayName }}</h1>
          <span class="role-badge">{{ roleLabel }}</span>
        </div>
        <div class="profile-username">账号：{{ user?.username || '-' }}</div>
        <div class="profile-contact">
          <span>手机号：{{ user?.phone || '未填写' }}</span>
          <span>邮箱：{{ user?.email || '未填写' }}</span>
        </div>
      </div>
    </section>

    <section class="panel" aria-label="我的订单">
      <div class="panel-head">
        <h2 class="panel-title">我的订单</h2>
        <router-link class="panel-more" to="/portal/orders">全部订单 ›</router-link>
      </div>
      <div class="order-shortcuts">
        <button
          v-for="item in orderShortcuts"
          :key="item.status"
          type="button"
          class="order-shortcut"
          @click="goOrders(item.status)"
        >
          <span class="shortcut-icon" aria-hidden="true">
            <svg v-if="item.icon === 'pay'" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
              <rect x="3" y="5.5" width="18" height="13" rx="2.5" />
              <path d="M3 10h18M7 15h3" />
            </svg>
            <svg v-else-if="item.icon === 'package'" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
              <path d="M12 3.5 20 7.5v9L12 20.5 4 16.5v-9l8-4Z" />
              <path d="m4 7.5 8 4 8-4M12 11.5v9" />
            </svg>
            <svg v-else-if="item.icon === 'truck'" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
              <path d="M3 6.5h11v9H3zM14 10h4l3 3v2.5h-7" />
              <circle cx="7" cy="17.5" r="1.8" />
              <circle cx="17.5" cy="17.5" r="1.8" />
            </svg>
            <svg v-else viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
              <circle cx="12" cy="12" r="9" />
              <path d="m8 12.5 2.7 2.7L16.5 9" />
            </svg>
          </span>
          <span class="shortcut-label">{{ item.label }}</span>
        </button>
      </div>
    </section>

    <section class="panel service-panel" aria-label="我的服务">
      <router-link class="service-item" to="/portal/coupons">
        <span class="service-icon" aria-hidden="true">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
            <path d="M4 7.5A1.5 1.5 0 0 1 5.5 6h13A1.5 1.5 0 0 1 20 7.5v2a2.5 2.5 0 0 0 0 5v2a1.5 1.5 0 0 1-1.5 1.5h-13A1.5 1.5 0 0 1 4 16.5v-2a2.5 2.5 0 0 0 0-5v-2Z" />
            <path d="M9.5 9v6" stroke-dasharray="2 2" />
          </svg>
        </span>
        <span class="service-text">
          <span class="service-name">我的优惠券</span>
          <span class="service-desc">查看可用与历史优惠券</span>
        </span>
        <svg class="menu-arrow" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
          <path d="m9 6 6 6-6 6" />
        </svg>
      </router-link>

      <router-link class="service-item" to="/portal/addresses">
        <span class="service-icon" aria-hidden="true">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
            <path d="M12 21s6.5-5.6 6.5-11a6.5 6.5 0 1 0-13 0c0 5.4 6.5 11 6.5 11Z" />
            <circle cx="12" cy="10" r="2.3" />
          </svg>
        </span>
        <span class="service-text">
          <span class="service-name">收货地址管理</span>
          <span class="service-desc">管理常用收货人与地址</span>
        </span>
        <svg class="menu-arrow" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
          <path d="m9 6 6 6-6 6" />
        </svg>
      </router-link>

      <router-link class="service-item" to="/portal/orders">
        <span class="service-icon" aria-hidden="true">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
            <path d="M6 3.5h12a1 1 0 0 1 1 1V21l-3-2-2 2-2-2-2 2-2-2-3 2V4.5a1 1 0 0 1 1-1Z" />
            <path d="M9 8.5h6M9 12.5h6" />
          </svg>
        </span>
        <span class="service-text">
          <span class="service-name">我的订单</span>
          <span class="service-desc">查看全部订单与支付状态</span>
        </span>
        <svg class="menu-arrow" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
          <path d="m9 6 6 6-6 6" />
        </svg>
      </router-link>

      <router-link v-if="authStore.isStaff" class="service-item" to="/admin">
        <span class="service-icon" aria-hidden="true">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
            <rect x="3.5" y="4" width="17" height="16" rx="2" />
            <path d="M3.5 9h17M9 9v11" />
          </svg>
        </span>
        <span class="service-text">
          <span class="service-name">运营后台</span>
          <span class="service-desc">进入 Admin / Agent 运营工作台</span>
        </span>
        <svg class="menu-arrow" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
          <path d="m9 6 6 6-6 6" />
        </svg>
      </router-link>
    </section>

    <button type="button" class="logout-button" @click="handleLogout">退出登录</button>
  </div>
  </AccountShell>
</template>

<style scoped>
.profile-page {
  display: grid;
  grid-template-columns: minmax(0, 1.05fr) minmax(0, 0.95fr);
  align-items: start;
  gap: 14px;
  min-width: 0;
}

.profile-page .profile-card {
  grid-column: 1 / -1;
}

.profile-page .panel {
  margin-top: 0;
}

.logout-button {
  display: none;
}

.profile-card {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 20px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-bg-surface);
}

.avatar {
  flex: 0 0 58px;
  width: 58px;
  height: 58px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  background: var(--portal-brand-soft);
  border: 1px solid var(--portal-brand-border);
  color: var(--portal-brand-ink);
  font-size: 22px;
  font-weight: 700;
}

.profile-main {
  flex: 1;
  min-width: 0;
}

.profile-name-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.profile-name {
  margin: 0;
  font-size: var(--text-xl);
  line-height: 1.35;
  font-weight: 700;
  color: var(--color-text-1);
  overflow-wrap: anywhere;
}

.role-badge {
  padding: 2px 10px;
  border-radius: var(--radius-xs);
  background: var(--portal-brand-soft);
  color: var(--portal-brand-ink);
  font-size: var(--text-xs);
  font-weight: 600;
  line-height: 1.6;
}

.profile-username {
  margin-top: 4px;
  font-size: var(--text-sm);
  color: var(--color-text-2);
  overflow-wrap: anywhere;
}

.profile-contact {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 18px;
  margin-top: 6px;
  font-size: var(--text-sm);
  color: var(--color-text-3);
  overflow-wrap: anywhere;
}

.panel {
  margin-top: 14px;
  padding: 16px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-bg-surface);
}

.panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.panel-title {
  margin: 0;
  font-size: var(--text-md);
  font-weight: 600;
  color: var(--color-text-1);
}

.panel-more {
  display: inline-flex;
  align-items: center;
  min-height: 36px;
  padding: 0 2px;
  font-size: var(--text-sm);
  color: var(--color-text-3);
  text-decoration: none;
  transition: color var(--dur-fast) var(--ease-out);
}

.panel-more:hover {
  color: var(--portal-brand-ink);
}

.order-shortcuts {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px;
}

.order-shortcut {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  min-height: 76px;
  padding: 10px 4px;
  border: none;
  border-radius: var(--radius-sm);
  background: transparent;
  cursor: pointer;
  transition: background-color var(--dur-fast) var(--ease-out);
}

.order-shortcut:hover {
  background: var(--portal-brand-soft);
}

.shortcut-icon {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 38px;
  height: 38px;
  border-radius: var(--radius-pill);
  background: var(--portal-brand-soft);
  color: var(--portal-brand-ink);
}

.shortcut-icon svg {
  width: 20px;
  height: 20px;
}

.shortcut-label {
  font-size: var(--text-sm);
  color: var(--color-text-2);
}

.service-panel {
  padding: 4px 16px;
}

.service-item {
  display: flex;
  align-items: center;
  gap: 12px;
  min-height: 64px;
  padding: 10px 0;
  color: inherit;
  text-decoration: none;
}

.service-item + .service-item {
  border-top: 1px solid var(--color-border);
}

.service-icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex: 0 0 36px;
  width: 36px;
  height: 36px;
  border-radius: var(--radius-sm);
  background: var(--color-bg-subtle);
  color: var(--color-text-2);
  transition:
    background-color var(--dur-fast) var(--ease-out),
    color var(--dur-fast) var(--ease-out);
}

.service-icon svg {
  width: 20px;
  height: 20px;
}

.service-item:hover .service-icon {
  background: var(--portal-brand-soft);
  color: var(--portal-brand-ink);
}

.service-text {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-width: 0;
  gap: 2px;
}

.service-name {
  font-size: var(--text-base);
  font-weight: 600;
  color: var(--color-text-1);
}

.service-desc {
  font-size: var(--text-sm);
  color: var(--color-text-3);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.menu-arrow {
  width: 18px;
  height: 18px;
  flex-shrink: 0;
  color: var(--color-text-3);
  transition:
    transform var(--dur-fast) var(--ease-out),
    color var(--dur-fast) var(--ease-out);
}

.service-item:hover .menu-arrow {
  color: var(--portal-brand-ink);
  transform: translateX(2px);
}

.logout-button {
  display: none;
  align-items: center;
  justify-content: center;
  width: 100%;
  min-height: 46px;
  margin-top: 4px;
  padding: 0 16px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  background: var(--color-bg-surface);
  color: var(--status-danger-fg);
  font-size: var(--text-base);
  font-weight: 500;
  cursor: pointer;
  transition: background-color var(--dur-fast) var(--ease-out);
}

.logout-button:hover {
  background: var(--status-danger-bg);
  border-color: var(--status-danger-border);
}

@media (max-width: 900px) {
  .profile-page {
    grid-template-columns: minmax(0, 1fr);
  }

  .logout-button {
    display: flex;
  }
}

@media (max-width: 600px) {
  .profile-card {
    gap: 12px;
    padding: 16px 14px;
  }

  .avatar {
    flex-basis: 50px;
    width: 50px;
    height: 50px;
    font-size: 20px;
  }

  .profile-name {
    font-size: var(--text-lg);
  }

  .profile-contact {
    flex-direction: column;
    gap: 2px;
  }

  .panel {
    padding: 14px 12px;
  }

  .service-panel {
    padding: 2px 12px;
  }

  .panel-more {
    min-height: 44px;
  }

  .order-shortcut {
    min-height: 84px;
  }

  .shortcut-icon {
    width: 36px;
    height: 36px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .order-shortcut,
  .service-icon,
  .menu-arrow,
  .panel-more,
  .logout-button {
    transition: none;
  }

  .service-item:hover .menu-arrow {
    transform: none;
  }
}
</style>
