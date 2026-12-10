import axios, { AxiosError } from 'axios'
import type { AxiosRequestConfig } from 'axios'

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

const http = axios.create({
  baseURL: '/api',
  timeout: 10000,
})

/**
 * 统一解包 Result<T>：
 * - HTTP 200 且 code === 0 时返回 data；
 * - 业务错误（code !== 0）或 HTTP 4xx/5xx 抛出带后端 message 的 Error。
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
      const fallback = status
        ? `服务暂不可用（HTTP ${status}），请确认后端已启动`
        : '网络异常，请确认后端服务已启动'
      throw new Error(body?.message || fallback)
    }
    throw error
  }
}

export default http
