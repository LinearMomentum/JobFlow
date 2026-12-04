import { api } from './http'

import type {
  CandidateList,
  ReverseQuestionList,
  ReverseQuestionSaveItem,
  RewriteItems
} from '@/types/reverse'

export const reverseApi = {
  get(projectId: number, roundId: number) {
    return api.get<ReverseQuestionList>(
      `/projects/${projectId}/rounds/${roundId}/reverse-questions`
    )
  },

  save(projectId: number, roundId: number, items: ReverseQuestionSaveItem[]) {
    return api.put<Array<{ id: number; content: string; note: string | null; sortOrder: number }>>(
      `/projects/${projectId}/rounds/${roundId}/reverse-questions`,
      { items }
    )
  },

  generateCandidates(projectId: number, roundId: number) {
    return api.post<CandidateList>(
      `/projects/${projectId}/rounds/${roundId}/reverse-questions/candidates`
    )
  },

  rewrite(projectId: number, roundId: number) {
    return api.post<RewriteItems>(
      `/projects/${projectId}/rounds/${roundId}/reverse-questions/rewrite`
    )
  }
}
