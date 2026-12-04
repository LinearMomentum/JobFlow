import { mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'

import MathText from '@/components/common/MathText.vue'

describe('MathText', () => {
  it('renders fraction and power delimiters with KaTeX', () => {
    const wrapper = mount(MathText, {
      props: {
        text: '8 進数は $8=2^3$ を基数とし、$\\dfrac{1}{2}$ のように表す。'
      }
    })

    expect(wrapper.findAll('.katex').length).toBeGreaterThanOrEqual(2)
    expect(wrapper.text()).toContain('8 進数は')
  })

  it('renders plain text without math', () => {
    const wrapper = mount(MathText, {
      props: {
        text: '通常の解説です。'
      }
    })

    expect(wrapper.text()).toBe('通常の解説です。')
    expect(wrapper.find('.katex').exists()).toBe(false)
  })
})
