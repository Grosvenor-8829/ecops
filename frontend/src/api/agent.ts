import { request } from './request'
import type { PageResult } from './request'

/** Agent 任务视图对象 */
export interface AgentTaskVO {
  id: number
  orderNo: string
  anomalyType: string
  /** RUNNING / SUCCESS / FAILED / PENDING_MANUAL */
  status: string
  resultPlan: string | null
  createdAt: string
  updatedAt: string
}

/** GET /api/agent/tasks 查询参数 */
export interface AgentTaskQuery {
  pageNum: number
  pageSize: number
  status?: string
  orderNo?: string
}

/** T5 运营诊断请求体 */
export interface OperationDiagnosisPayload {
  goal: string
  scope?: string
}

/** 分页查询 Agent 任务 */
export function pageAgentTasks(params: AgentTaskQuery): Promise<PageResult<AgentTaskVO>> {
  return request<PageResult<AgentTaskVO>>({
    url: '/agent/tasks',
    method: 'get',
    params,
  })
}

/** 发起 T5 运营诊断，返回 taskId */
export function createOperationDiagnosis(payload: OperationDiagnosisPayload): Promise<number> {
  return request<number>({
    url: '/agent/operation-diagnosis',
    method: 'post',
    data: payload,
  })
}
