import { createRouter, createWebHistory } from 'vue-router'
import type { RouteRecordRaw } from 'vue-router'

const routes: RouteRecordRaw[] = [
  { path: '/', redirect: '/portal' },
  {
    path: '/portal',
    component: () => import('../layout/PortalLayout.vue'),
    children: [
      {
        path: '',
        name: 'PortalHome',
        component: () => import('../views/portal/HomeView.vue'),
        meta: { title: '门户首页' },
      },
      {
        path: 'order/confirm',
        name: 'PortalOrderConfirm',
        component: () => import('../views/portal/OrderConfirm.vue'),
        meta: { title: '确认订单' },
      },
    ],
  },
  {
    path: '/admin',
    component: () => import('../layout/AdminLayout.vue'),
    meta: { title: '运营后台' },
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
    ],
  },
  { path: '/:pathMatch(.*)*', redirect: '/portal' },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
})

export default router
