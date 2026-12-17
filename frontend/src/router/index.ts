import { createRouter, createWebHistory } from 'vue-router'
import type { RouteRecordRaw } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '../stores/auth'

const routes: RouteRecordRaw[] = [
  { path: '/', redirect: '/portal' },
  {
    path: '/login',
    name: 'Login',
    component: () => import('../views/auth/LoginView.vue'),
    meta: { title: '登录', guestOnly: true },
  },
  {
    path: '/register',
    name: 'Register',
    component: () => import('../views/auth/RegisterView.vue'),
    meta: { title: '注册', guestOnly: true },
  },
  {
    path: '/portal',
    component: () => import('../layout/PortalLayout.vue'),
    children: [
      {
        path: '',
        name: 'PortalHome',
        component: () => import('../views/portal/HomeView.vue'),
        meta: { title: '商城首页' },
      },
      {
        path: 'products/:spuId',
        name: 'PortalProductDetail',
        component: () => import('../views/portal/ProductDetail.vue'),
        meta: { title: '商品详情' },
      },
      {
        path: 'cart',
        name: 'PortalCart',
        component: () => import('../views/portal/CartView.vue'),
        meta: { title: '购物车', requiresAuth: true },
      },
      {
        path: 'messages',
        name: 'PortalMessages',
        component: () => import('../views/portal/MessagesView.vue'),
        meta: { title: '消息中心', requiresAuth: true },
      },
      {
        path: 'order/confirm',
        name: 'PortalOrderConfirm',
        component: () => import('../views/portal/OrderConfirm.vue'),
        meta: { title: '确认订单', requiresAuth: true },
      },
      {
        path: 'orders',
        name: 'PortalMyOrders',
        component: () => import('../views/portal/MyOrders.vue'),
        meta: { title: '我的订单', requiresAuth: true },
      },
      {
        path: 'coupons',
        name: 'PortalMyCoupons',
        component: () => import('../views/portal/MyCoupons.vue'),
        meta: { title: '我的优惠券', requiresAuth: true },
      },
      {
        path: 'profile',
        name: 'PortalProfile',
        component: () => import('../views/portal/ProfileView.vue'),
        meta: { title: '个人中心', requiresAuth: true },
      },
      {
        path: 'addresses',
        name: 'PortalAddresses',
        component: () => import('../views/portal/AddressList.vue'),
        meta: { title: '收货地址', requiresAuth: true },
      },
    ],
  },
  {
    path: '/admin',
    component: () => import('../layout/AdminLayout.vue'),
    meta: { title: '运营后台', requiresAuth: true, roles: ['ADMIN', 'OPERATOR'] },
    children: [
      {
        path: '',
        name: 'AdminDashboard',
        component: () => import('../views/admin/Workbench.vue'),
        meta: { title: '工作台' },
      },
      {
        path: 'products',
        name: 'AdminProductList',
        component: () => import('../views/admin/ProductList.vue'),
        meta: { title: '商品管理' },
      },
      {
        path: 'categories',
        name: 'AdminCategoryList',
        component: () => import('../views/admin/CategoryList.vue'),
        meta: { title: '分类管理' },
      },
      {
        path: 'stocks',
        name: 'AdminStockList',
        component: () => import('../views/admin/StockList.vue'),
        meta: { title: '库存管理' },
      },
      {
        path: 'orders',
        name: 'AdminOrderList',
        component: () => import('../views/admin/OrderList.vue'),
        meta: { title: '订单管理' },
      },
      {
        path: 'anomalies',
        name: 'AdminAnomalyList',
        component: () => import('../views/admin/AnomalyList.vue'),
        meta: { title: '异常订单' },
      },
      {
        path: 'anomalies/:id',
        name: 'AdminAnomalyDetail',
        component: () => import('../views/admin/AnomalyDetail.vue'),
        meta: { title: '异常详情' },
      },
      {
        path: 'tasks',
        name: 'AdminTaskList',
        component: () => import('../views/agent/TaskList.vue'),
        meta: { title: 'Agent 任务' },
      },
      {
        path: 'tasks/timeline',
        name: 'AdminTaskTimeline',
        component: () => import('../views/agent/TaskTimeline.vue'),
        meta: { title: '任务时间线' },
      },
      {
        path: 'approvals',
        name: 'AdminApprovalCenter',
        component: () => import('../views/agent/ApprovalCenter.vue'),
        meta: { title: '审批中心' },
      },
      {
        path: 'replay',
        name: 'AdminReplay',
        component: () => import('../views/agent/TaskTimeline.vue'),
        meta: { title: '回放' },
      },
      {
        path: 'users',
        name: 'AdminUserList',
        component: () => import('../views/admin/UserList.vue'),
        meta: { title: '用户权限', roles: ['ADMIN'] },
      },
      {
        path: 'messages',
        name: 'AdminMessageManage',
        component: () => import('../views/admin/MessageManage.vue'),
        meta: { title: '消息管理' },
      },
    ],
  },
  { path: '/:pathMatch(.*)*', redirect: '/portal' },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
})

router.beforeEach(async (to) => {
  const authStore = useAuthStore()
  if (authStore.token) {
    await authStore.ensureLoaded()
  }
  const logged = authStore.isLoggedIn

  if (to.meta.guestOnly) {
    return logged ? authStore.homePath : true
  }

  const requiresAuth = to.matched.some((record) => record.meta.requiresAuth)
  if (requiresAuth && !logged) {
    ElMessage.warning('请先登录')
    return { path: '/login', query: { redirect: to.fullPath } }
  }

  if (logged) {
    const role = authStore.roleCode
    const allowed = to.matched.every((record) => {
      const roles = record.meta.roles as string[] | undefined
      return !roles || roles.includes(role)
    })
    if (!allowed) {
      ElMessage.error('无权限访问')
      return authStore.homePath
    }
  }
  return true
})

export default router
