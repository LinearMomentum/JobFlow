import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { projectApi } from '@/api/projects'
import { createI18n } from 'vue-i18n'
import ja from '@/locales/ja-JP'
import zh from '@/locales/zh-CN'
import type { ProjectListItem, Round } from '@/types/project'
import ProjectsListView from '../ProjectsListView.vue'
import ProjectOverviewView from '../ProjectOverviewView.vue'

const push = vi.fn()
vi.mock('vue-router', () => ({
  useRouter: () => ({ push }),
  useRoute: () => ({ params: { id: '42' } })
}))
vi.mock('@/api/projects', () => ({ projectApi: { list: vi.fn(), overview: vi.fn() } }))

enableAutoUnmount(afterEach)
const i18n = createI18n({ legacy: false, locale: 'zh-CN', messages: { 'ja-JP': ja, 'zh-CN': zh } })
beforeEach(() => {
  vi.stubGlobal('ResizeObserver', class {
    observe() {}
    unobserve() {}
    disconnect() {}
  })
})
afterEach(() => {
  vi.unstubAllGlobals()
  vi.resetAllMocks()
  i18n.global.locale.value = 'zh-CN'
})

const item: ProjectListItem = {
  id: 42, projectType: 'company_interview', projectName: 'Example · Dev',
  companyName: 'Example', jobTitle: 'Dev', caseTitle: null,
  companyAddress: '〒107-0062 東京都港区南青山３－５－１０',
  applicationPlatform: 'paiza', roundCount: 1,
  nextInterviewDate: '2027-01-08', nextInterviewTime: '09:05',
  updatedAt: '2026-12-01T01:00:00Z'
}
const page = { items: [item], page: 1, pageSize: 20, total: 21, totalPages: 2 }
const global = { plugins: [ElementPlus, i18n] }

it.each([
  ['ja-JP', ['番号', 'プロジェクト名', '種別', '所在地', 'ラウンド進捗', '次回面接', '応募経路', '最終更新']],
  ['zh-CN', ['编号', '项目名称', '项目类型', '公司地址', '轮次进度', '下一轮面试', '应聘平台', '最近更新']]
] as const)('renders the project columns in order and opens the row (%s)', async (locale, labels) => {
  i18n.global.locale.value = locale
  vi.mocked(projectApi.list).mockResolvedValue(page)
  const view = mount(ProjectsListView, { global })
  await flushPromises()
  expect(view.findAll('thead th .cell').map(cell => cell.text())).toEqual(labels)
  const row = view.get('tbody tr')
  const cells = row.findAll('td').map(cell => cell.text())
  expect(cells[0]).toBe('1')
  expect(row.get('.project-name-position').text()).toBe('Dev')
  expect(cells[3]).toBe('東京都港区南青山')
  expect(cells[5]).toBe('2027-01-08 09:05')
  expect(cells[6]).toBe('paiza')
  await row.trigger('click')
  expect(push).toHaveBeenCalledWith('/projects/42/overview')
})

it('continues numbering on page two and handles missing fields on older projects', async () => {
  vi.mocked(projectApi.list).mockResolvedValueOnce(page).mockResolvedValueOnce({
    ...page, page: 2, items: [{ ...item, companyAddress: null, applicationPlatform: null, nextInterviewTime: null }]
  })
  const view = mount(ProjectsListView, { global })
  await flushPromises()
  await view.get('.btn-next').trigger('click')
  await flushPromises()
  expect(projectApi.list).toHaveBeenLastCalledWith(expect.objectContaining({ page: 2 }))
  const cells = view.findAll('tbody td').map(cell => cell.text())
  expect(cells[0]).toBe('21')
  expect(cells.slice(3, 7)).toEqual(['—', '1 / 3', '2027-01-08', '—'])
})

const round: Round = {
  id: 1, projectId: 42, roundNo: 1, name: 'First', interviewDate: '2099-01-08',
  interviewTime: '09:05', interviewUrl: 'https://example.org/first?a=1&b=2',
  plannedDurationMinutes: 60, status: 'not_recorded', qaCount: 0, hasReview: false,
  createdAt: item.updatedAt, updatedAt: item.updatedAt
}

it.each([round.interviewUrl, null])('keeps the full address and shows only the next meeting in the summary (%s)', async url => {
  vi.mocked(projectApi.overview).mockResolvedValue({
    project: { ...item, roundCount: 2, companyNature: null, companyScope: null,
      jobDescription: 'Java', caseDescription: null, createdAt: item.updatedAt },
    rounds: [
      { ...round, interviewUrl: url },
      { ...round, id: 2, roundNo: 2, name: 'Second', interviewDate: '2099-01-09', interviewUrl: 'https://example.org/second' }
    ],
    selfIntro: { draftStatus: 'none', hasFinal: false, hasPending: false, pendingGeneratedAt: null, draftTaskId: null },
    aiRecord: { count: 0, lastUpdatedAt: null }
  })
  const view = mount(ProjectOverviewView, {
    global: { ...global, stubs: { ProjectDetailHeader: true, RoundFormDialog: true } }
  })
  await flushPromises()
  const company = view.get('.el-descriptions')
  expect(company.text()).toContain(item.companyAddress)
  expect(company.text()).toContain('paiza')
  expect(view.get('.round-table a[href="https://example.org/second"]').text()).toBe('https://example.org/second')
  if (url) {
    const link = company.get('a')
    expect(link.text()).toBe(url)
    expect(link.attributes('href')).toBe(url)
    expect(link.attributes('target')).toBe('_blank')
  } else {
    expect(company.find('a').exists()).toBe(false)
  }
})
