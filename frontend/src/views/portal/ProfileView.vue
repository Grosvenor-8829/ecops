<script setup lang="ts">
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '../../stores/auth'

interface OrderShortcut {
  label: string
  icon: string
  status: number
}

const router = useRouter()
const authStore = useAuthStore()

const orderShortcuts: OrderShortcut[] = [
  { label: '待付款', icon: '¥', status: 10 },
  { label: '待发货', icon: '包', status: 20 },
  { label: '已发货', icon: '运', status: 30 },
  { label: '已完成', icon: '✓', status: 40 },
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
  <div class="profile-page">
    <section class="profile-card">
      <div class="avatar">{{ avatarText }}</div>
      <div class="profile-main">
        <div class="profile-name-row">
          <h2 class="profile-name">{{ displayName }}</h2>
          <span class="role-badge">{{ roleLabel }}</span>
        </div>
        <div class="profile-username">账号：{{ user?.username || '-' }}</div>
        <div class="profile-contact">
          <span>手机号：{{ user?.phone || '未填写' }}</span>
          <span>邮箱：{{ user?.email || '未填写' }}</span>
        </div>
      </div>
    </section>

    <section class="panel">
      <div class="panel-head">
        <h3 class="panel-title">我的订单</h3>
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
          <span class="shortcut-icon">{{ item.icon }}</span>
          <span class="shortcut-label">{{ item.label }}</span>
        </button>
      </div>
    </section>

    <section class="panel menu-panel">
      <router-link class="menu-item" to="/portal/addresses">
        <span>收货地址管理</span>
        <span class="menu-arrow">›</span>
      </router-link>
      <router-link class="menu-item" to="/portal/coupons">
        <span>我的优惠券</span>
        <span class="menu-arrow">›</span>
      </router-link>
      <router-link class="menu-item" to="/portal/orders">
        <span>我的订单</span>
        <span class="menu-arrow">›</span>
      </router-link>
      <router-link v-if="authStore.isStaff" class="menu-item" to="/admin">
        <span>运营后台</span>
        <span class="menu-arrow">›</span>
      </router-link>
    </section>

    <el-button class="logout-button" plain type="danger" size="large" @click="handleLogout">
      退出登录
    </el-button>
  </div>
</template>

<style scoped>
.profile-page {
  max-width: 820px;
  margin: 0 auto;
  min-width: 0;
  --el-color-primary: #ff5000;
  --el-color-primary-light-3: #ff7a33;
  --el-color-primary-light-5: #ffa366;
  --el-color-primary-light-7: #ffc199;
  --el-color-primary-light-8: #ffd1b3;
  --el-color-primary-light-9: #fff0e6;
  --el-color-primary-dark-2: #cc4000;
}

.profile-card {
  display: flex;
  align-items: center;
  gap: 18px;
  padding: 22px 20px;
  border-radius: 12px;
  background: linear-gradient(135deg, #fff4ec 0%, #ffe6d5 100%);
  border: 1px solid #ffe0cc;
}

.avatar {
  flex: 0 0 64px;
  width: 64px;
  height: 64px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  background: linear-gradient(135deg, #ff7a33 0%, #ff5000 100%);
  color: #fff;
  font-size: 26px;
  font-weight: 700;
  box-shadow: 0 4px 12px rgba(255, 80, 0, 0.25);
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
  font-size: 20px;
  color: #303133;
  word-break: break-word;
}

.role-badge {
  padding: 2px 10px;
  border-radius: 999px;
  background: #fff;
  color: #ff5000;
  font-size: 12px;
  font-weight: 600;
}

.profile-username {
  margin-top: 4px;
  font-size: 13px;
  color: #606266;
}

.profile-contact {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 18px;
  margin-top: 6px;
  font-size: 12px;
  color: #909399;
}

.panel {
  margin-top: 14px;
  padding: 16px;
  border: 1px solid #ebeef5;
  border-radius: 10px;
  background: #fff;
}

.panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 14px;
}

.panel-title {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
  color: #303133;
}

.panel-more {
  font-size: 12px;
  color: #909399;
  text-decoration: none;
}

.panel-more:hover {
  color: #ff5000;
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
  padding: 10px 4px;
  border: none;
  border-radius: 8px;
  background: transparent;
  cursor: pointer;
}

.order-shortcut:hover {
  background: #fff7f1;
}

.shortcut-icon {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 38px;
  height: 38px;
  border-radius: 50%;
  background: #fff0e6;
  color: #ff5000;
  font-size: 16px;
  font-weight: 700;
}

.shortcut-label {
  font-size: 13px;
  color: #606266;
}

.menu-panel {
  padding: 4px 16px;
}

.menu-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 0;
  font-size: 14px;
  color: #303133;
  text-decoration: none;
}

.menu-item + .menu-item {
  border-top: 1px solid #f5f7fa;
}

.menu-item:hover {
  color: #ff5000;
}

.menu-arrow {
  font-size: 18px;
  color: #c0c4cc;
}

.logout-button {
  display: block;
  width: 100%;
  margin-top: 16px;
  min-height: 44px;
}

@media (max-width: 600px) {
  .profile-card {
    gap: 14px;
    padding: 18px 14px;
  }

  .avatar {
    flex-basis: 54px;
    width: 54px;
    height: 54px;
    font-size: 22px;
  }

  .profile-name {
    font-size: 18px;
  }

  .profile-contact {
    flex-direction: column;
    gap: 2px;
  }

  .panel {
    padding: 14px 12px;
  }

  .menu-panel {
    padding: 2px 12px;
  }

  .shortcut-icon {
    width: 34px;
    height: 34px;
    font-size: 15px;
  }
}
</style>
