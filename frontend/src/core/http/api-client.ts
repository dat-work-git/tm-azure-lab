import axios, { AxiosError, type AxiosInstance, type AxiosRequestConfig } from 'axios'
import type { DataResponse } from '@/types'

export class ApiError extends Error {
  readonly status: number
  readonly code: string
  readonly path?: string
  readonly timestamp?: string
  readonly data?: unknown

  constructor(message: string, status = 0, code = 'UNKNOWN_ERROR', path?: string, timestamp?: string, data?: unknown) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.path = path
    this.timestamp = timestamp
    this.data = data
  }
}

const client: AxiosInstance = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '/service',
  withCredentials: true,
  timeout: 15_000,
  xsrfCookieName: 'XSRF-TOKEN',
  xsrfHeaderName: 'X-XSRF-TOKEN',
  headers: { 'X-Requested-With': 'XMLHttpRequest' }
})

function toApiError(error: unknown): ApiError {
  if (error instanceof ApiError) return error
  if (error instanceof AxiosError) {
    const body = error.response?.data as DataResponse<unknown> | undefined
    return new ApiError(
      body?.message || (error.response ? `Yêu cầu thất bại (${error.response.status})` : 'Không thể kết nối tới máy chủ'),
      error.response?.status ?? 0,
      body?.code || 'NETWORK_ERROR',
      body?.path,
      body?.timestamp,
      body?.data
    )
  }
  return new ApiError(error instanceof Error ? error.message : 'Đã xảy ra lỗi không xác định')
}

export async function request<T>(config: AxiosRequestConfig): Promise<T> {
  try {
    const response = await client.request<DataResponse<T>>(config)
    const envelope = response.data
    if (!envelope || envelope.status !== 'SUCCESS') {
      throw new ApiError(envelope?.message || 'Yêu cầu thất bại', response.status, envelope?.code, envelope?.path)
    }
    return envelope.data as T
  } catch (error) {
    const apiError = toApiError(error)
    const url = String(config.url ?? '')
    const isCurrentPasswordError = apiError.code === 'ERROR.AUTH.CURRENT_PASSWORD_INVALID'
    if (apiError.status === 401 && typeof window !== 'undefined'
      && !url.includes('/auth/login') && !url.includes('/auth/csrf') && !isCurrentPasswordError) {
      window.dispatchEvent(new CustomEvent('tm:auth-expired'))
    }
    throw apiError
  }
}

export async function ensureCsrf(): Promise<void> {
  await request<{ status: string }>({ method: 'GET', url: '/auth/csrf' })
}

export { client as apiClient }
