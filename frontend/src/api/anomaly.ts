import { request } from './request'
import type { PageResult } from './request'

/** 异常列表视图对象，字段与后端 AnomalyVO 一一对应 */
export interface AnomalyVO {
  anomalyId: number
  orderNo: string
  anomalyType: string
  detectTime: string
  status: number
}

/** GET /api/admin/anomalies 查询参数 */
export interface AnomalyQuery {
  pageNum: number
  pageSize: number
  /** 可选：0 未处理 / 1 处理中 / 2 已解决 */
  status?: number
}

/**
 * 分页查询异常记录。
 *
 * 契约：GET /api/admin/anomalies，返回 Result<PageResult<AnomalyVO>>。
 */
export function pageAnomalies(params: AnomalyQuery): Promise<PageResult<AnomalyVO>> {
  return request<PageResult<AnomalyVO>>({
    url: '/admin/anomalies',
    method: 'get',
    params,
  })
}
