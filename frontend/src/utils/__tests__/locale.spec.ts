import { describe, expect, it } from 'vitest'

import { normalizeLocale } from '@/utils/locale'

describe('normalizeLocale', () => {
  it('keeps Japanese', () => {
    expect(normalizeLocale('ja-JP')).toBe('ja-JP')
  })

  it('falls back to Chinese', () => {
    expect(normalizeLocale('en-US')).toBe('zh-CN')
    expect(normalizeLocale(null)).toBe('zh-CN')
    expect(normalizeLocale(undefined)).toBe('zh-CN')
  })
})
