import { request } from './request'
import type { StockVO } from './stock'

/** 近 7 日销售额趋势项 */
export interface SalesTrendVO {
  date: string
  amount: number
}

/** 订单状态分布项 */
export interface OrderStatusDistributionVO {
  status: number
  statusName: string
  count: number
}

/** 工作台统计视图对象 */
export interface DashboardStatsVO {
  salesTrend: SalesTrendVO[]
  orderStatusDistribution: OrderStatusDistributionVO[]
  lowStockTop10: StockVO[]
  agentTaskCompletionRate: number
}

/**
 * 查询工作台真实统计。
 *
 * 契约：GET /api/admin/dashboard/stats，返回 Result<DashboardStatsVO>。
 */
export function getDashboardStats(): Promise<DashboardStatsVO> {
  return request<DashboardStatsVO>({
    url: '/admin/dashboard/stats',
    method: 'get',
  })
}
