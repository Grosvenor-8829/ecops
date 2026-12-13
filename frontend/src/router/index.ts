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
        component: () => import('../views/admin/DashboardView.vue'),
        meta: { title: '工作台' },
      },
      {
        path: 'anomalies',
        name: 'AdminAnomalyList',
        component: () => import('../views/admin/AnomalyList.vue'),
        meta: { title: '异常订单' },
      },
      {
        path: 'approvals',
        name: 'AdminApprovalCenter',
        component: () => import('../views/agent/ApprovalCenter.vue'),
        meta: { title: '审批中心' },
      },
      {
        path: 'tasks/timeline',
        name: 'AdminTaskTimeline',
        component: () => import('../views/agent/TaskTimeline.vue'),
        meta: { title: '任务时间线' },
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
