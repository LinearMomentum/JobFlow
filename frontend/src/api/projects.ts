import { api } from './http'

import type { PageResponse } from '@/types/api'
import type {
  CreateProjectResult,
  Project,
  ProjectListItem,
  ProjectListParams,
  ProjectOverview,
  ProjectPayload,
  Round,
  RoundPayload
} from '@/types/project'

export const projectApi = {
  list(params: ProjectListParams) {
    return api.get<PageResponse<ProjectListItem>>('/projects', { params })
  },

  get(projectId: number) {
    return api.get<Project>(`/projects/${projectId}`)
  },

  create(payload: ProjectPayload) {
    return api.post<CreateProjectResult>('/projects', payload)
  },

  update(projectId: number, payload: Partial<ProjectPayload>) {
    return api.patch<Project>(`/projects/${projectId}`, payload)
  },

  remove(projectId: number) {
    return api.delete<{ id: number }>(`/projects/${projectId}`)
  },

  overview(projectId: number) {
    return api.get<ProjectOverview>(`/projects/${projectId}/overview`)
  },

  rounds(projectId: number) {
    return api.get<Round[]>(`/projects/${projectId}/rounds`)
  },

  getRound(projectId: number, roundId: number) {
    return api.get<Round>(`/projects/${projectId}/rounds/${roundId}`)
  },

  createRound(projectId: number, payload: RoundPayload) {
    return api.post<Round>(`/projects/${projectId}/rounds`, payload)
  },

  updateRound(projectId: number, roundId: number, payload: Partial<RoundPayload>) {
    return api.patch<Round>(`/projects/${projectId}/rounds/${roundId}`, payload)
  },

  deleteRound(projectId: number, roundId: number) {
    return api.delete<{ id: number }>(`/projects/${projectId}/rounds/${roundId}`)
  }
}
