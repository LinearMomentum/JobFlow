export type UiLocale = 'zh-CN' | 'ja-JP'

export const LOCALE_STORAGE_KEY = 'jobflow.locale'

export function normalizeLocale(value: string | null | undefined): UiLocale {
  return value === 'ja-JP' ? 'ja-JP' : 'zh-CN'
}
