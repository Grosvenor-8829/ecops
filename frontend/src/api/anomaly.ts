import { request } from './request'
import type { PageResult } from './request'
import type { AgentTaskVO } from './agent'
import type { OrderVO } from './order'

/** 异常列表视图对象，字段与后端 AnomalyVO 一一对应 */
export interface AnomalyVO {
  anomalyId: number
  orderNo: string
  anomalyType: string
  detectTime: string
  status: number
}

/** 异常详情视图对象 */
export interface AnomalyDetailVO {
  anomalyId: number
  orderNo: string
  anomalyType: string
  detectTime: string
  /** 0未处理 1处理中 2已解决 */
  status: number
  createdAt: string
  updatedAt: string
  order: OrderVO | null
  relatedTasks: AgentTaskVO[]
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

/** 异常详情：异常信息 + 订单摘要 + 关联任务 */
export function getAnomalyDetail(id: number): Promise<AnomalyDetailVO> {
  return request<AnomalyDetailVO>({
    url: `/admin/anomalies/${id}`,
    method: 'get',
  })
}

/** 按异常类型发起 Agent 任务，返回 taskId */
export function createAnomalyAgentTask(id: number): Promise<number> {
  return request<number>({
    url: `/admin/anomalies/${id}/agent-task`,
    method: 'post',
  })
}
