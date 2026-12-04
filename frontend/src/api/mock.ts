import { api } from './http'

import type { PageResponse } from '@/types/api'
import type {
  EndMockSessionResult,
  MockMessage,
  MockSessionDetail,
  MockSessionListParams,
  MockSessionSummary,
  MockText
} from '@/types/mock'

export const mockApi = {
  list(params: MockSessionListParams) {
    return api.get<PageResponse<MockSessionSummary>>('/mock-sessions', { params })
  },

  create() {
    return api.post<MockSessionSummary>('/mock-sessions')
  },

  get(sessionId: number) {
    return api.get<MockSessionDetail>(`/mock-sessions/${sessionId}`)
  },

  saveAnswer(sessionId: number, answerText: string) {
    return api.post<MockMessage>(`/mock-sessions/${sessionId}/answers`, { answerText })
  },

  generateQuestion(sessionId: number) {
    return api.post<MockMessage>(`/mock-sessions/${sessionId}/questions`)
  },

  end(sessionId: number) {
    return api.post<EndMockSessionResult>(`/mock-sessions/${sessionId}/end`)
  },

  updateFeedback(sessionId: number, content: string) {
    return api.put<MockText>(`/mock-sessions/${sessionId}/feedback`, { content })
  },

  updateReport(sessionId: number, content: string) {
    return api.put<MockText>(`/mock-sessions/${sessionId}/report`, { content })
  },

  translate(sessionId: number) {
    return api.post<MockMessage[]>(`/mock-sessions/${sessionId}/translations`)
  },

  updateMessageTranslation(sessionId: number, messageId: number, translatedText: string) {
    return api.put<MockMessage>(
      `/mock-sessions/${sessionId}/messages/${messageId}/translation`,
      { translatedText }
    )
  }
}
