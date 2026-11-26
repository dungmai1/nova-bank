import { ApiError } from '@/lib/api'

export const isAuthError = (error: unknown) =>
  error instanceof ApiError && (error.status === 401)

export const errorMessage = (error: unknown, fallback: string) =>
  error instanceof ApiError
    ? error.code === 'rate_limited'
      ? 'Bạn thao tác quá nhanh. Vui lòng thử lại sau ít phút.'
      : error.message
    : fallback
