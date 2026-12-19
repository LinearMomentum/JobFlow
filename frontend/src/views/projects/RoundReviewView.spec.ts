import { flushPromises, mount } from '@vue/test-utils'
import { createRouter, createMemoryHistory, RouterView } from 'vue-router'
import { expect, it, vi } from 'vitest'
import RoundReviewView from './RoundReviewView.vue'

const { getReview, confirm } = vi.hoisted(() => ({ getReview: vi.fn(), confirm: vi.fn() }))
vi.mock('@/api/interview', () => ({ interviewApi: { getReview, listQa: async () => [] } }))
vi.mock('@/api/projects', () => ({ projectApi: { get: async () => ({}), getRound: async () => ({}) } }))
vi.mock('@/api/ai', () => ({ aiApi: { getConfig: async () => ({ configured: true }) } }))
vi.mock('element-plus', () => ({ ElMessageBox: { confirm }, ElMessage: {} }))
vi.mock('vue-i18n', () => ({ useI18n: () => ({ t: (key: string) => key }) }))
vi.mock('@/components/domain/RoundDetailHeader.vue', () => ({ default: { template: '<header />' } }))

async function openReview() {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [{ path: '/:id/:roundId', component: RoundReviewView }]
  })
  await router.push('/1/1')
  getReview.mockResolvedValueOnce({ content: 'first review' })
  const wrapper = mount(RouterView, {
    global: {
      plugins: [router],
      directives: { loading: () => {} },
      stubs: {
        ElCard: { template: '<div><slot name="header"/><slot/></div>' },
        ElButton: { template: '<button><slot/></button>' },
        ElInput: { template: '<textarea @input="$emit(\'update:modelValue\', $event.target.value)" />' },
        ElTag: true, ElEmpty: true, ElAlert: true, ElResult: true
      }
    }
  })
  await flushPromises()
  return { wrapper, router }
}

it('hides the previous review during navigation and ignores late responses', async () => {
  const { wrapper, router } = await openReview()
  expect(wrapper.text()).toContain('first review')
  let resolveSecond!: (value: unknown) => void
  getReview.mockReturnValueOnce(new Promise(resolve => { resolveSecond = resolve }))
  await router.push('/1/2')
  expect(wrapper.text()).not.toContain('first review')
  getReview.mockResolvedValueOnce({ content: 'third review' })
  await router.push('/1/3')
  await flushPromises()
  resolveSecond({ content: 'second review' })
  await flushPromises()
  expect(wrapper.get('article').text()).toBe('third review')
  wrapper.unmount()
})

it('preserves a dirty draft when the user cancels a round change', async () => {
  const { wrapper, router } = await openReview()
  await wrapper.get('button').trigger('click')
  await wrapper.get('textarea').setValue('draft')
  confirm.mockRejectedValueOnce('cancel')
  await router.push('/1/2')
  expect(router.currentRoute.value.path).toBe('/1/1')
  expect(wrapper.get('textarea').element.value).toBe('draft')
  wrapper.unmount()
})
