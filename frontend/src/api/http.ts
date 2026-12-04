import axios from 'axios'
import type { AxiosError, AxiosRequestConfig } from 'axios'

import type { ApiError, ApiErrorDetail, ApiResponse } from '@/types/api'

export class ApiRequestError extends Error {
  readonly code: string
  readonly details: ApiErrorDetail[]
  readonly requestId?: string

  constructor(error: ApiError, requestId?: string) {
    super(error.message)
    this.name = 'ApiRequestError'
    this.code = error.code
    this.details = error.details ?? []
    this.requestId = requestId
  }
}

const http = axios.create({
  baseURL: '/api/v1',
  timeout: 30_000
})

http.interceptors.response.use(
  (response): any => {
    if (response.config.responseType === 'blob') {
      return response.data
    }

    const body = response.data as ApiResponse<unknown> | undefined
    if (body && typeof body.success === 'boolean') {
      if (body.success) {
        return body.data
      }
      throw new ApiRequestError(
        body.error ?? { code: 'INTERNAL_ERROR', message: '请求失败', details: [] },
        body.requestId
      )
    }

    return response.data
  },
  (error: AxiosError<ApiResponse<unknown>>) => {
    const body = error.response?.data
    if (body?.error) {
      return Promise.reject(new ApiRequestError(body.error, body.requestId))
    }
    return Promise.reject(error)
  }
)

export const api = {
  get: <T>(url: string, config?: AxiosRequestConfig) => http.get<T, T>(url, config),
  post: <T>(url: string, data?: unknown, config?: AxiosRequestConfig) =>
    http.post<T, T>(url, data, config),
  put: <T>(url: string, data?: unknown, config?: AxiosRequestConfig) =>
    http.put<T, T>(url, data, config),
  patch: <T>(url: string, data?: unknown, config?: AxiosRequestConfig) =>
    http.patch<T, T>(url, data, config),
  delete: <T>(url: string, config?: AxiosRequestConfig) => http.delete<T, T>(url, config)
}

export { http }
export default api
