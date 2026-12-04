export interface ApiErrorDetail {
  field: string
  reason: string
}

export interface ApiError {
  code: string
  message: string
  details: ApiErrorDetail[]
}

export interface ApiResponse<T> {
  success: boolean
  data: T
  error: ApiError | null
  requestId: string
}

export interface PageResponse<T> {
  items: T[]
  page: number
  pageSize: number
  total: number
  totalPages: number
}

export interface PageQuery {
  page?: number
  pageSize?: number
}
