import { request } from './request'

/** 回放事件，字段与后端 ReplayEventVO 一一对应 */
export interface ReplayEventVO {
  id: number
  snapshotId: number
  taskId: number
  eventType: string
  /** JSON 文本，含当时的业务状态快照 */
  payload: string
  createdAt: string
}

/**
 * 按任务 ID 查询回放事件列表（后端按事件发生顺序升序返回）。
 *
 * 契约：GET /api/agent/tasks/{id}/replay，返回 Result<List<ReplayEventVO>>。
 */
export function listReplayEvents(taskId: number): Promise<ReplayEventVO[]> {
  return request<ReplayEventVO[]>({
    url: `/agent/tasks/${taskId}/replay`,
    method: 'get',
  })
}
