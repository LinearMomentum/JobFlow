import { mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'
import { createI18n } from 'vue-i18n'

import QuestionPassageBlock from '@/components/common/QuestionPassageBlock.vue'
import zhCN from '@/locales/zh-CN'

const i18n = createI18n({
  legacy: false,
  locale: 'zh-CN',
  messages: { 'zh-CN': zhCN }
})

describe('QuestionPassageBlock', () => {
  it('renders the shared material label, text and images', () => {
    const wrapper = mount(QuestionPassageBlock, {
      props: {
        passage: {
          id: 1,
          text: '材料 {{fig:0}}',
          imageUrls: ['https://example.com/passage.png']
        }
      },
      global: { plugins: [i18n] }
    })

    expect(wrapper.text()).toContain('共用材料')
    expect(wrapper.text()).toContain('材料')
    expect(wrapper.find('img').attributes('src')).toBe('https://example.com/passage.png')
  })
})
