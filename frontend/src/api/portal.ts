import { request } from './request'
import type { PageResult } from './request'
import type { OrderVO } from './order'

/** 前台 SKU 视图对象（仅上架 SKU） */
export interface PortalSkuVO {
  id: number
  spuId: number
  skuCode: string
  skuName: string
  specName: string | null
  price: number
}

/** 前台商品列表视图对象（仅上架 SPU） */
export interface PortalProductVO {
  id: number
  categoryId: number
  categoryName: string | null
  spuName: string
  subtitle: string | null
  description: string | null
  coverPlaceholder: string | null
  minPrice: number | null
}

/** 前台商品详情视图对象 */
export interface PortalProductDetailVO extends PortalProductVO {
  skus: PortalSkuVO[]
}

/** 前台商品分页查询参数 */
export interface PortalProductQuery {
  pageNum: number
  pageSize: number
  categoryId?: number
  keyword?: string
}

/** 前台下单请求体 */
export interface PortalOrderCreateRequest {
  skuId: number
  quantity: number
  receiverName: string
  receiverPhone: string
  receiverAddress: string
}

/** 用户优惠券视图对象 */
export interface UserCouponVO {
  id: number
  userId: number
  couponTemplateId: number
  couponName: string | null
  amount: number | null
  threshold: number | null
  status: string
  source: string
  receivedAt: string | null
  usedAt: string | null
  createdAt: string
}

export function pagePortalProducts(
  params: PortalProductQuery,
): Promise<PageResult<PortalProductVO>> {
  return request<PageResult<PortalProductVO>>({
    url: '/portal/products',
    method: 'get',
    params,
  })
}

export function getPortalProductDetail(spuId: number): Promise<PortalProductDetailVO> {
  return request<PortalProductDetailVO>({
    url: `/portal/products/${spuId}`,
    method: 'get',
  })
}

export function createPortalOrder(payload: PortalOrderCreateRequest): Promise<number> {
  return request<number>({
    url: '/portal/orders',
    method: 'post',
    data: payload,
  })
}

export function payPortalOrder(orderId: number): Promise<void> {
  return request<void>({
    url: `/portal/orders/${orderId}/pay`,
    method: 'post',
  })
}

export function pageMyOrders(params: {
  pageNum: number
  pageSize: number
}): Promise<PageResult<OrderVO>> {
  return request<PageResult<OrderVO>>({
    url: '/portal/orders/my',
    method: 'get',
    params,
  })
}

export function listMyCoupons(): Promise<UserCouponVO[]> {
  return request<UserCouponVO[]>({
    url: '/portal/coupons/my',
    method: 'get',
  })
}
