import { request } from './request'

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
