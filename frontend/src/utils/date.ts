export function formatInterview(date?: string | null, time?: string | null): string {
  return date && time ? date + ' ' + time : formatDate(date)
}

function pad(value: number): string {
  return String(value).padStart(2, '0')
}

/**
 * 将 ISO 时间显示为本地时区的 YYYY-MM-DD HH:mm。
 */
export function formatDateTime(value: string | null | undefined): string {
  if (!value) {
    return '—'
  }
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) {
    return value
  }
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} `
    + `${pad(date.getHours())}:${pad(date.getMinutes())}`
}

/**
 * 日期字符串（YYYY-MM-DD）原样展示，缺失时显示占位符。
 */
export function formatDate(value: string | null | undefined): string {
  return value || '—'
}
