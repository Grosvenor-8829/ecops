import { request } from './request'

/** 审批结论，仅允许通过或拒绝 */
export type ApprovalResult = 'APPROVED' | 'REJECTED'

/** 审批记录展示对象，字段与后端 ApprovalVO 一一对应 */
export interface ApprovalVO {
  id: number
  actionId: string
  taskId: number
  orderNo: string | null
  actionType: string
  /** PENDING / APPROVED / REJECTED / EXECUTING / SUCCESS / FAILED */
  status: string
  createdAt: string
  /** 本次审批请求的处理说明（列表查询时为空） */
  message: string | null
}

/**
 * 查询审批列表。
 *
 * 契约：GET /api/agent/approvals?status=，返回 Result<List<ApprovalVO>>。
 */
export function listApprovals(status?: string): Promise<ApprovalVO[]> {
  return request<ApprovalVO[]>({
    url: '/agent/approvals',
    method: 'get',
    params: status ? { status } : undefined,
  })
}

/**
 * 审批任务动作。
 *
 * 契约：POST /api/agent/tasks/{id}/approve，body {actionId, result}，
 * 返回 Result<ApprovalVO>；非法状态流转返回 HTTP 409 + ILLEGAL_STATE_TRANSITION。
 */
export function approveTask(
  taskId: number,
  actionId: string,
  result: ApprovalResult,
): Promise<ApprovalVO> {
  return request<ApprovalVO>({
    url: `/agent/tasks/${taskId}/approve`,
    method: 'post',
    data: { actionId, result },
  })
}
