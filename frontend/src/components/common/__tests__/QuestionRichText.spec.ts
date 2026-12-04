import { mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'

import QuestionRichText from '@/components/common/QuestionRichText.vue'

describe('QuestionRichText', () => {
  it('renders figure placeholders as images', () => {
    const wrapper = mount(QuestionRichText, {
      props: {
        text: '図を見よ {{fig:0}} 以上',
        imageUrls: ['https://example.com/fig.png']
      }
    })

    expect(wrapper.text()).toContain('図を見よ')
    expect(wrapper.text()).toContain('以上')
    expect(wrapper.find('img').attributes('src')).toBe('https://example.com/fig.png')
  })

  it('renders the matching image for choice text', () => {
    const wrapper = mount(QuestionRichText, {
      props: {
        text: '{{fig:1}}',
        imageUrls: ['https://example.com/a.png', 'https://example.com/b.png']
      }
    })

    expect(wrapper.findAll('img')).toHaveLength(1)
    expect(wrapper.find('img').attributes('src')).toBe('https://example.com/b.png')
  })

  it('appends images when the text has no placeholder', () => {
    const wrapper = mount(QuestionRichText, {
      props: {
        text: 'テキストのみ',
        imageUrls: ['https://example.com/fig.png']
      }
    })

    expect(wrapper.findAll('img')).toHaveLength(1)
    expect(wrapper.text()).toContain('テキストのみ')
  })

  it('keeps a placeholder when the image is missing', () => {
    const wrapper = mount(QuestionRichText, {
      props: {
        text: '前 {{fig:2}} 後',
        imageUrls: []
      }
    })

    expect(wrapper.findAll('img')).toHaveLength(0)
    expect(wrapper.text()).toContain('{{fig:2}}')
  })
})
