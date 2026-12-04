import { api } from './http'

import type { PageResponse } from '@/types/api'
import type { Qualification, QualificationPayload } from '@/types/qualification'

export const qualificationApi = {
  list(params: { page?: number; pageSize?: number }) {
    return api.get<PageResponse<Qualification>>('/qualifications', { params })
  },

  create(payload: QualificationPayload) {
    return api.post<Qualification>('/qualifications', payload)
  },

  update(qualificationId: number, payload: QualificationPayload) {
    return api.put<Qualification>(`/qualifications/${qualificationId}`, payload)
  },

  remove(qualificationId: number) {
    return api.delete<{ id: number }>(`/qualifications/${qualificationId}`)
  }
}
