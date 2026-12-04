import { describe, expect, it } from 'vitest'

import jaJP from '@/locales/ja-JP'
import zhCN from '@/locales/zh-CN'

function collectKeys(value: unknown, prefix = ''): string[] {
  if (value === null || typeof value !== 'object') {
    return [prefix]
  }
  return Object.entries(value as Record<string, unknown>)
    .flatMap(([key, child]) => collectKeys(child, prefix ? `${prefix}.${key}` : key))
}

describe('locale resources', () => {
  it('keeps Chinese and Japanese keys aligned', () => {
    const zhKeys = collectKeys(zhCN).sort()
    const jaKeys = collectKeys(jaJP).sort()

    expect(jaKeys.filter((key) => !zhKeys.includes(key))).toEqual([])
    expect(zhKeys.filter((key) => !jaKeys.includes(key))).toEqual([])
  })
})
