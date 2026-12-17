import { request } from './request'
import type { PageResult } from './request'
import type { AuthUser } from './auth'

/** 后台手动发送消息记录视图对象 */
export interface AdminMessageVO {
  id: number
  userId: number
  username: string | null
  nickname: string | null
  title: string
  content: string
  messageType: string
  targetPath: string | null
  isRead: number
  readAt: string | null
  createdAt: string
}

/** 后台发送消息请求体 */
export interface AdminMessageSendPayload {
  userIds?: number[]
  sendToAllUsers?: boolean
  title: string
  content: string
  messageType: string
  targetPath?: string
}

export function listMessageRecipients(): Promise<AuthUser[]> {
  return request<AuthUser[]>({
    url: '/admin/messages/recipients',
    method: 'get',
  })
}

export function sendAdminMessage(payload: AdminMessageSendPayload): Promise<number> {
  return request<number>({
    url: '/admin/messages',
    method: 'post',
    data: payload,
  })
}

export function pageAdminMessages(params: {
  pageNum: number
  pageSize: number
}): Promise<PageResult<AdminMessageVO>> {
  return request<PageResult<AdminMessageVO>>({
    url: '/admin/messages',
    method: 'get',
    params,
  })
}
