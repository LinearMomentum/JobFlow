import { api } from './http'

import type { PageResponse } from '@/types/api'
import type {
  AiConfig,
  AiConfigUpdatePayload,
  AiRecord,
  AiTask,
  ConnectionTestResult
} from '@/types/ai'

export const aiApi = {
  getConfig() {
    return api.get<AiConfig>('/settings/ai')
  },

  updateConfig(payload: AiConfigUpdatePayload) {
    return api.put<AiConfig>('/settings/ai', payload)
  },

  testConnection() {
    return api.post<ConnectionTestResult>('/settings/ai/test')
  },

  getTask(taskId: number) {
    return api.get<AiTask>(`/ai-tasks/${taskId}`)
  },

  retryTask(taskId: number) {
    return api.post<AiTask>(`/ai-tasks/${taskId}/retry`)
  },

  listRecords(
    projectId: number,
    params: { sceneType?: string; page?: number; pageSize?: number }
  ) {
    return api.get<PageResponse<AiRecord>>(`/projects/${projectId}/ai-records`, { params })
  }
}
