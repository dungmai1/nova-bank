export const formatNumber = (value: number | string) =>
  new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 0 }).format(Number(value))

export const formatVnd = (value: number | string) => `${formatNumber(value)}\u00A0₫`

export const formatDateTime = (value: string | Date) => {
  const date = value instanceof Date ? value : new Date(value)
  return new Intl.DateTimeFormat('vi-VN', {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  }).format(date)
}

export const formatShortDateTime = (value: string | Date) => {
  const date = value instanceof Date ? value : new Date(value)
  return new Intl.DateTimeFormat('vi-VN', {
    day: '2-digit',
    month: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  }).format(date)
}

export const formatDate = (value: string | Date) => {
  const date = value instanceof Date ? value : new Date(value)
  const today = new Date()
  const yesterday = new Date(today)
  yesterday.setDate(yesterday.getDate() - 1)

  if (date.toDateString() === today.toDateString()) return 'Hôm nay'
  if (date.toDateString() === yesterday.toDateString()) return 'Hôm qua'
  return new Intl.DateTimeFormat('vi-VN').format(date)
}

export const formatTime = (value: string | Date) => {
  const date = value instanceof Date ? value : new Date(value)
  return new Intl.DateTimeFormat('vi-VN', { hour: '2-digit', minute: '2-digit' }).format(date)
}

export const maskAccountId = (id: string) => {
  const digits = id.replace(/-/g, '').slice(-4).toUpperCase()
  return `**** ${digits}`
}

export const userStatusLabel = (value?: string) => {
  if (!value) return 'Đang tải'
  if (value === 'ACTIVE') return 'Đang hoạt động'
  if (value === 'VERIFIED') return 'Đã xác minh'
  return value
}

export const transferStatusLabel = (status: string) =>
  status === 'COMPLETED' ? 'Thành công' : 'Thất bại'
