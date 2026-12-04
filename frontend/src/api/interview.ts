import { api } from './http'

import type {
  QaItem,
  QaItemPayload,
  QaTranslationPayload,
  RoundReview
} from '@/types/interview'

export const interviewApi = {
  listQa(projectId: number, roundId: number) {
    return api.get<QaItem[]>(`/projects/${projectId}/rounds/${roundId}/qa-items`)
  },

  createQa(projectId: number, roundId: number, payload: QaItemPayload) {
    return api.post<QaItem>(`/projects/${projectId}/rounds/${roundId}/qa-items`, payload)
  },

  updateQa(projectId: number, roundId: number, qaItemId: number, payload: QaItemPayload) {
    return api.put<QaItem>(
      `/projects/${projectId}/rounds/${roundId}/qa-items/${qaItemId}`,
      payload
    )
  },

  deleteQa(projectId: number, roundId: number, qaItemId: number) {
    return api.delete<{ id: number }>(
      `/projects/${projectId}/rounds/${roundId}/qa-items/${qaItemId}`
    )
  },

  translateRound(projectId: number, roundId: number) {
    return api.post<QaItem[]>(
      `/projects/${projectId}/rounds/${roundId}/translations`
    )
  },

  updateTranslation(
    projectId: number,
    roundId: number,
    qaItemId: number,
    payload: QaTranslationPayload
  ) {
    return api.put<QaItem>(
      `/projects/${projectId}/rounds/${roundId}/qa-items/${qaItemId}/translation`,
      payload
    )
  },

  getReview(projectId: number, roundId: number) {
    return api.get<RoundReview | null>(`/projects/${projectId}/rounds/${roundId}/review`)
  },

  generateReview(projectId: number, roundId: number) {
    return api.post<RoundReview>(
      `/projects/${projectId}/rounds/${roundId}/review/generate`
    )
  },

  updateReview(projectId: number, roundId: number, content: string) {
    return api.put<RoundReview>(`/projects/${projectId}/rounds/${roundId}/review`, { content })
  }
}
