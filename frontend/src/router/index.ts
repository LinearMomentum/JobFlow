import { createRouter, createWebHistory } from 'vue-router'
import type { RouteRecordRaw } from 'vue-router'

import i18n from '@/i18n'
import AppLayout from '@/layouts/AppLayout.vue'

const routes: RouteRecordRaw[] = [
  {
    path: '/',
    component: AppLayout,
    redirect: '/projects',
    children: [
      {
        path: 'projects',
        name: 'projects',
        component: () => import('@/views/projects/ProjectsListView.vue'),
        meta: { titleKey: 'page.projects' }
      },
      {
        path: 'projects/new',
        name: 'project-new',
        component: () => import('@/views/projects/ProjectFormView.vue'),
        meta: { titleKey: 'page.projectNew' }
      },
      {
        path: 'projects/:id(\\d+)/edit',
        name: 'project-edit',
        component: () => import('@/views/projects/ProjectFormView.vue'),
        meta: { titleKey: 'page.projectEdit' }
      },
      {
        path: 'projects/:id(\\d+)/overview',
        name: 'project-overview',
        component: () => import('@/views/projects/ProjectOverviewView.vue'),
        meta: { titleKey: 'page.projectOverview' }
      },
      {
        path: 'projects/:id(\\d+)/self-intro',
        name: 'project-self-intro',
        component: () => import('@/views/projects/ProjectSelfIntroView.vue'),
        meta: { titleKey: 'page.selfIntro' }
      },
      {
        path: 'projects/:id(\\d+)/rounds',
        name: 'project-rounds',
        component: () => import('@/views/projects/ProjectRoundsView.vue'),
        meta: { titleKey: 'page.rounds' }
      },
      {
        path: 'projects/:id(\\d+)/rounds/:roundId(\\d+)/reverse',
        name: 'round-reverse',
        component: () => import('@/views/projects/RoundReverseView.vue'),
        meta: { titleKey: 'page.reverse' }
      },
      {
        path: 'projects/:id(\\d+)/rounds/:roundId(\\d+)/interview',
        name: 'round-interview',
        component: () => import('@/views/projects/RoundInterviewView.vue'),
        meta: { titleKey: 'page.interview' }
      },
      {
        path: 'projects/:id(\\d+)/rounds/:roundId(\\d+)/review',
        name: 'round-review',
        component: () => import('@/views/projects/RoundReviewView.vue'),
        meta: { titleKey: 'page.review' }
      },
      {
        path: 'projects/:id(\\d+)/ai-records',
        name: 'project-ai-records',
        component: () => import('@/views/projects/ProjectAiRecordsView.vue'),
        meta: { titleKey: 'page.aiRecords' }
      },
      {
        path: 'mock',
        name: 'mock-list',
        component: () => import('@/views/mock/MockListView.vue'),
        meta: { titleKey: 'page.mock' }
      },
      {
        path: 'mock/:id(\\d+)',
        name: 'mock-session',
        component: () => import('@/views/mock/MockSessionView.vue'),
        meta: { titleKey: 'page.mockSession' }
      },
      {
        path: 'mock/:id(\\d+)/result',
        name: 'mock-result',
        component: () => import('@/views/mock/MockResultView.vue'),
        meta: { titleKey: 'page.mockResult' }
      },
      {
        path: 'bank',
        name: 'bank-home',
        component: () => import('@/views/bank/BankHomeView.vue'),
        meta: { titleKey: 'page.bank' }
      },
      {
        path: 'bank/import',
        name: 'bank-import',
        component: () => import('@/views/bank/BankImportView.vue'),
        meta: { titleKey: 'page.bankImport' }
      },
      {
        path: 'bank/history',
        name: 'bank-history',
        component: () => import('@/views/bank/BankHistoryView.vue'),
        meta: { titleKey: 'page.bankHistory' }
      },
      {
        path: 'bank/practice/setup',
        name: 'practice-setup',
        component: () => import('@/views/bank/PracticeSetupView.vue'),
        meta: { titleKey: 'page.practiceSetup' }
      },
      {
        path: 'bank/practice',
        name: 'practice',
        component: () => import('@/views/bank/PracticeView.vue'),
        meta: { titleKey: 'page.practice' }
      },
      {
        path: 'bank/wrong',
        name: 'wrong-book',
        component: () => import('@/views/bank/WrongBookView.vue'),
        meta: { titleKey: 'page.wrongBook' }
      },
      {
        path: 'qualifications',
        name: 'qualifications',
        component: () => import('@/views/qualifications/QualificationsView.vue'),
        meta: { titleKey: 'page.qualifications' }
      },
      {
        path: 'settings/ai',
        name: 'ai-settings',
        component: () => import('@/views/settings/AiSettingsView.vue'),
        meta: { titleKey: 'page.aiSettings' }
      }
    ]
  },
  {
    path: '/:pathMatch(.*)*',
    name: 'not-found',
    component: () => import('@/views/NotFoundView.vue'),
    meta: { titleKey: 'page.notFound' }
  }
]

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes,
  scrollBehavior: () => ({ top: 0 })
})

router.afterEach((to) => {
  const titleKey = to.meta.titleKey
  document.title = typeof titleKey === 'string'
    ? `${i18n.global.t(titleKey)} · JobFlow`
    : 'JobFlow'
})

export default router
