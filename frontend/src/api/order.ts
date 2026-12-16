import { request } from './request'
import type { PageResult } from './request'

/** POST /api/portal/orders 请求体 */
export interface OrderCreateRequest {
  skuId: number
  quantity: number
  addressId: number
}

/**
 * 提交订单。
 *
 * 契约：POST /api/portal/orders，返回 Result<Long>，data 为订单 id。
 */
export function createOrder(payload: OrderCreateRequest): Promise<number> {
  return request<number>({
    url: '/portal/orders',
    method: 'post',
    data: payload,
  })
}

/** 后台订单列表视图对象 */
export interface OrderVO {
  id: number
  orderNo: string
  userId: number | null
  totalAmount: number
  status: number
  statusName: string
  paidAt: string | null
  receiverName: string | null
  receiverPhone: string | null
  receiverAddress: string | null
  createdAt: string
  updatedAt: string
}

/** 订单明细视图对象 */
export interface OrderItemVO {
  id: number
  skuId: number
  skuCode: string | null
  skuName: string | null
  specName: string | null
  quantity: number
  price: number
  totalPrice: number
}

/** 订单支付流水视图对象 */
export interface OrderPaymentVO {
  id: number
  payNo: string
  status: string
  amount: number
  createdAt: string
}

/** 订单物流轨迹视图对象 */
export interface OrderLogisticsVO {
  id: number
  status: string
  lastTrackAt: string | null
  createdAt: string
}

/** 订单异常摘要视图对象 */
export interface OrderAnomalySummaryVO {
  id: number
  anomalyType: string
  status: number
  detectTime: string
}

/** 后台订单详情视图对象 */
export interface OrderDetailVO extends OrderVO {
  items: OrderItemVO[]
  payments: OrderPaymentVO[]
  logistics: OrderLogisticsVO | null
  anomalies: OrderAnomalySummaryVO[]
}

/** GET /api/admin/orders 查询参数 */
export interface OrderQuery {
  pageNum: number
  pageSize: number
  status?: number
  orderNo?: string
}

/** 后台订单分页查询 */
export function pageAdminOrders(params: OrderQuery): Promise<PageResult<OrderVO>> {
  return request<PageResult<OrderVO>>({
    url: '/admin/orders',
    method: 'get',
    params,
  })
}

/** 后台订单详情 */
export function getAdminOrderDetail(id: number): Promise<OrderDetailVO> {
  return request<OrderDetailVO>({
    url: `/admin/orders/${id}`,
    method: 'get',
  })
}

/** 后台订单发货 */
export function shipAdminOrder(id: number): Promise<OrderDetailVO> {
  return request<OrderDetailVO>({
    url: `/admin/orders/${id}/ship`,
    method: 'post',
  })
}

/** 后台订单取消 */
export function cancelAdminOrder(id: number): Promise<OrderDetailVO> {
  return request<OrderDetailVO>({
    url: `/admin/orders/${id}/cancel`,
    method: 'post',
  })
}

/** 后台模拟库存扣减失败（仅 ADMIN/OPERATOR） */
export function simulateDeductFailAdminOrder(id: number): Promise<OrderDetailVO> {
  return request<OrderDetailVO>({
    url: `/admin/orders/${id}/simulate-deduct-fail`,
    method: 'post',
  })
}
