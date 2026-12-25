import { expect, it } from 'vitest'
import { formatAddressArea } from '../project'

it.each([
  ['〒107-0062 東京都港区南青山3-5-10', '東京都港区南青山'],
  [' 〒　１０７－００６２東京都港区南青山　３－５－１０ 第二蓮見ビル３Ｆ', '東京都港区南青山'],
  ['1070062 東京都港区南青山', '東京都港区南青山'],
  ['107-0062\n東京都港区南青山3丁目', '東京都港区南青山'],
  ['東京都渋谷区道玄坂1-2-3', '東京都渋谷区道玄坂'],
  [' 東京都新宿区西新宿 ', '東京都新宿区西新宿'],
  ['〒107-0062', '—'],
  ['1-2-3', '—'],
  [null, '—'],
  ['', '—']
])('formats the project list area for %s', (address, expected) => {
  expect(formatAddressArea(address)).toBe(expected)
})
