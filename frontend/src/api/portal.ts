import { request } from './request'
import type { PageResult } from './request'
import type { OrderVO } from './order'

/** SKU 规格属性 */
export interface SkuSpecAttr {
  name: string
  value: string
}

/** 前台 SKU 视图对象（仅上架 SKU） */
export interface PortalSkuVO {
  id: number
  spuId: number
  skuCode: string
  skuName: string
  specName: string | null
  specAttrs: SkuSpecAttr[] | null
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

/** 前台分类视图对象（仅启用且含有上架商品的分类） */
export interface PortalCategoryVO {
  id: number
  name: string
  productCount: number
}

/** 多商品下单单项 */
export interface PortalOrderItemRequest {
  skuId: number
  quantity: number
}

/** 前台下单请求体（立即购买传 skuId/quantity；购物车传 items + cartItemIds） */
export interface PortalOrderCreateRequest {
  skuId?: number
  quantity?: number
  items?: PortalOrderItemRequest[]
  cartItemIds?: number[]
  receiverName: string
  receiverPhone: string
  receiverAddress: string
}

/** 购物车条目视图对象 */
export interface CartItemVO {
  id: number
  skuId: number
  spuId: number | null
  spuName: string | null
  categoryName: string | null
  coverPlaceholder: string | null
  skuName: string
  specName: string | null
  price: number | null
  quantity: number
  subtotal: number | null
  valid: boolean
  invalidReason: string | null
  availableStock: number | null
}

/** 购物车加入/修改数量请求体 */
export interface CartItemPayload {
  skuId?: number
  quantity: number
}

/** 收货地址视图对象 */
export interface UserAddressVO {
  id: number
  receiverName: string
  receiverPhone: string
  receiverAddress: string
  isDefault: number
  createdAt: string | null
  updatedAt: string | null
}

/** 收货地址新增/编辑请求体 */
export interface UserAddressPayload {
  receiverName: string
  receiverPhone: string
  receiverAddress: string
  isDefault?: number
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

/** 消息视图对象 */
export interface MessageVO {
  id: number
  title: string
  content: string
  messageType: string
  bizType: string | null
  bizId: string | null
  targetPath: string | null
  isRead: number
  readAt: string | null
  createdAt: string
}

/** 未读消息统计 */
export interface MessageUnreadVO {
  total: number
  orderCount: number
  couponCount: number
  systemCount: number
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

export function listPortalCategories(): Promise<PortalCategoryVO[]> {
  return request<PortalCategoryVO[]>({
    url: '/portal/categories',
    method: 'get',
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

export function listMyCart(): Promise<CartItemVO[]> {
  return request<CartItemVO[]>({
    url: '/portal/cart',
    method: 'get',
  })
}

export function addToCart(payload: CartItemPayload): Promise<number> {
  return request<number>({
    url: '/portal/cart/items',
    method: 'post',
    data: payload,
  })
}

export function updateCartItemQuantity(id: number, quantity: number): Promise<void> {
  return request<void>({
    url: `/portal/cart/items/${id}`,
    method: 'put',
    data: { quantity },
  })
}

export function deleteCartItem(id: number): Promise<void> {
  return request<void>({
    url: `/portal/cart/items/${id}`,
    method: 'delete',
  })
}

export function deleteCartItems(ids: number[]): Promise<void> {
  return request<void>({
    url: '/portal/cart/items',
    method: 'delete',
    params: { ids: ids.join(',') },
  })
}

export function pageMyOrders(params: {
  pageNum: number
  pageSize: number
  status?: number
}): Promise<PageResult<OrderVO>> {
  return request<PageResult<OrderVO>>({
    url: '/portal/orders/my',
    method: 'get',
    params,
  })
}

export function listMyAddresses(): Promise<UserAddressVO[]> {
  return request<UserAddressVO[]>({
    url: '/portal/addresses',
    method: 'get',
  })
}

export function createMyAddress(payload: UserAddressPayload): Promise<number> {
  return request<number>({
    url: '/portal/addresses',
    method: 'post',
    data: payload,
  })
}

export function updateMyAddress(id: number, payload: UserAddressPayload): Promise<void> {
  return request<void>({
    url: `/portal/addresses/${id}`,
    method: 'put',
    data: payload,
  })
}

export function setDefaultAddress(id: number): Promise<void> {
  return request<void>({
    url: `/portal/addresses/${id}/default`,
    method: 'put',
  })
}

export function deleteMyAddress(id: number): Promise<void> {
  return request<void>({
    url: `/portal/addresses/${id}`,
    method: 'delete',
  })
}

export function listMyCoupons(): Promise<UserCouponVO[]> {
  return request<UserCouponVO[]>({
    url: '/portal/coupons/my',
    method: 'get',
  })
}

export function pageMyMessages(params: {
  pageNum: number
  pageSize: number
  category?: string
}): Promise<PageResult<MessageVO>> {
  return request<PageResult<MessageVO>>({
    url: '/portal/messages',
    method: 'get',
    params,
  })
}

export function getUnreadMessageCount(): Promise<MessageUnreadVO> {
  return request<MessageUnreadVO>({
    url: '/portal/messages/unread-count',
    method: 'get',
  })
}

export function markMessageRead(id: number): Promise<void> {
  return request<void>({
    url: `/portal/messages/${id}/read`,
    method: 'put',
  })
}

export function markAllMessagesRead(): Promise<number> {
  return request<number>({
    url: '/portal/messages/read-all',
    method: 'put',
  })
}
