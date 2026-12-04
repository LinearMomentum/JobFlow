import { api } from './http'

import type { PageResponse } from '@/types/api'
import type {
  CheckResult,
  ImportResult,
  PracticeSessionDetail,
  PracticeSessionSummary,
  PracticeStats,
  QuestionBankSummary,
  QuestionCategoryList,
  QuestionDetail,
  StartPracticeSessionResponse,
  WrongItem
} from '@/types/bank'

export const bankApi = {
  summary() {
    return api.get<QuestionBankSummary>('/question-bank/summary')
  },

  categories(examCode: string) {
    return api.get<QuestionCategoryList>('/question-bank/categories', {
      params: { examCode }
    })
  },

  startSession(params: {
    examCode: string
    mode: string
    category?: string
    limit?: number
  }) {
    return api.post<StartPracticeSessionResponse>('/practice-sessions', params)
  },

  submitAnswer(sessionId: number, questionId: number, selectedAnswer: string) {
    return api.post<CheckResult>(`/practice-sessions/${sessionId}/answers`, {
      questionId,
      selectedAnswer
    })
  },

  endSession(sessionId: number) {
    return api.post<PracticeSessionSummary>(`/practice-sessions/${sessionId}/end`)
  },

  listSessions(params: { examCode?: string; page?: number; pageSize?: number }) {
    return api.get<PageResponse<PracticeSessionSummary>>('/practice-sessions', { params })
  },

  getSession(sessionId: number) {
    return api.get<PracticeSessionDetail>(`/practice-sessions/${sessionId}`)
  },

  stats() {
    return api.get<PracticeStats>('/question-bank/stats')
  },

  getQuestion(questionId: number) {
    return api.get<QuestionDetail>(`/questions/${questionId}`)
  },

  generateAiExplanation(questionId: number) {
    return api.post<QuestionDetail>(`/questions/${questionId}/ai-explanation`)
  },

  listWrongItems(params: { examCode?: string; page?: number; pageSize?: number }) {
    return api.get<PageResponse<WrongItem>>('/wrong-items', { params })
  },

  deleteWrongItem(wrongItemId: number) {
    return api.delete<{ id: number }>(`/wrong-items/${wrongItemId}`)
  },

  importCsv(file: File) {
    const form = new FormData()
    form.append('file', file)
    return api.post<ImportResult>('/questions/import', form)
  }
}
