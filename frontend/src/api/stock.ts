import { request } from './request'
import type { PageResult } from './request'

/** 库存列表视图对象 */
export interface StockVO {
  id: number
  skuId: number
  spuId: number
  spuName: string | null
  skuCode: string
  skuName: string
  specName: string | null
  availableQty: number
  lockedQty: number
  version: number
  lowStock: boolean
  updatedAt: string
}

/** 库存流水视图对象 */
export interface StockFlowVO {
  id: number
  skuId: number
  orderNo: string
  bizType: string
  changeQty: number
  beforeQty: number
  afterQty: number
  createdAt: string
}

/** 库存列表查询参数 */
export interface StockQuery {
  pageNum: number
  pageSize: number
  skuId?: number
  lowStock?: boolean
  threshold?: number
}

/** 库存调整请求体 */
export interface StockAdjustPayload {
  skuId: number
  delta: number
  reason: string
}

export function pageStocks(params: StockQuery): Promise<PageResult<StockVO>> {
  return request<PageResult<StockVO>>({
    url: '/admin/stocks',
    method: 'get',
    params,
  })
}

export function pageStockFlows(
  skuId: number,
  params: { pageNum: number; pageSize: number },
): Promise<PageResult<StockFlowVO>> {
  return request<PageResult<StockFlowVO>>({
    url: `/admin/stocks/${skuId}/flows`,
    method: 'get',
    params,
  })
}

export function adjustStock(payload: StockAdjustPayload): Promise<StockVO> {
  return request<StockVO>({
    url: '/admin/stocks/adjust',
    method: 'post',
    data: payload,
  })
}
