import axios, { AxiosError } from 'axios'
import type { AxiosRequestConfig } from 'axios'
import { ElMessage } from 'element-plus'

/** 后端统一返回体 Result<T> */
export interface ApiResult<T> {
  code: number
  message: string
  data: T
}

/** 后端统一分页返回体 PageResult<T> */
export interface PageResult<T> {
  records: T[]
  total: number
  pageNum: number
  pageSize: number
}

/** 登录态存储键：Pinia store 与 Axios 拦截器共用 */
export const TOKEN_STORAGE_KEY = 'ecops_token'
/** Sa-Token 默认请求头名，不使用 Bearer */
export const TOKEN_HEADER_NAME = 'satoken'

const http = axios.create({
  baseURL: '/api',
  timeout: 10000,
})

http.interceptors.request.use((config) => {
  const token = localStorage.getItem(TOKEN_STORAGE_KEY)
  if (token) {
    config.headers.set(TOKEN_HEADER_NAME, token)
  }
  return config
})

function isAuthFreeRequest(url?: string): boolean {
  if (!url) {
    return false
  }
  return url.startsWith('/auth/login')
    || url.startsWith('/auth/register')
    || url.startsWith('/auth/me')
}

function handleUnauthorized() {
  localStorage.removeItem(TOKEN_STORAGE_KEY)
  const current = window.location.pathname + window.location.search
  if (!current.startsWith('/login') && !current.startsWith('/register')) {
    window.location.href = `/login?redirect=${encodeURIComponent(current)}`
  }
}

/**
 * 统一解包 Result<T>：
 * - HTTP 200 且 code === 0 时返回 data；
 * - 业务错误（code !== 0）或 HTTP 4xx/5xx 抛出带后端 message 的 Error；
 * - 401 清理 token 并跳转登录；403 给出无权限提示。
 */
export async function request<T>(config: AxiosRequestConfig): Promise<T> {
  try {
    const response = await http.request<ApiResult<T>>(config)
    const result = response.data
    if (result.code !== 0) {
      throw new Error(result.message || '请求失败')
    }
    return result.data
  } catch (error) {
    if (error instanceof AxiosError) {
      const body = error.response?.data as ApiResult<unknown> | undefined
      const status = error.response?.status
      if (status === 401) {
        if (!isAuthFreeRequest(config.url)) {
          handleUnauthorized()
        } else if (!config.url?.startsWith('/auth/me')) {
          // 登录/注册接口的 401 不清 token、不跳转，直接提示错误信息
        } else {
          localStorage.removeItem(TOKEN_STORAGE_KEY)
        }
        throw new Error(body?.message || '未登录或登录已过期')
      }
      if (status === 403) {
        ElMessage.error('无权限访问')
        throw new Error(body?.message || '无权限访问')
      }
      const fallback = status
        ? `服务暂不可用（HTTP ${status}），请确认后端已启动`
        : '网络异常，请确认后端服务已启动'
      throw new Error(body?.message || fallback)
    }
    throw error
  }
}

export default http
