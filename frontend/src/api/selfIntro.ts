import { api } from './http'

import type { AiTask } from '@/types/ai'
import type { Attachment, SelfIntro } from '@/types/selfIntro'

export const selfIntroApi = {
  get(projectId: number) {
    return api.get<SelfIntro>(`/projects/${projectId}/self-intro`)
  },

  saveFinal(projectId: number, content: string) {
    return api.put<SelfIntro>(`/projects/${projectId}/self-intro/final`, { content })
  },

  savePending(projectId: number, content: string) {
    return api.put<SelfIntro>(`/projects/${projectId}/self-intro/pending`, { content })
  },

  requestInitialDraft(projectId: number, overwritePending = false) {
    return api.post<AiTask>(`/projects/${projectId}/self-intro/initial-draft`, {
      overwritePending
    })
  },

  rewrite(projectId: number, overwritePending = false) {
    return api.post<SelfIntro>(`/projects/${projectId}/self-intro/rewrite`, {
      overwritePending
    })
  },

  adopt(projectId: number) {
    return api.post<SelfIntro>(`/projects/${projectId}/self-intro/adopt`)
  },

  discard(projectId: number) {
    return api.delete<SelfIntro>(`/projects/${projectId}/self-intro/pending`)
  },

  uploadAttachment(projectId: number, file: File) {
    const formData = new FormData()
    formData.append('file', file)
    return api.post<Attachment>(`/projects/${projectId}/attachments`, formData)
  },

  deleteAttachment(projectId: number, attachmentId: number) {
    return api.delete<{ id: number }>(
      `/projects/${projectId}/attachments/${attachmentId}`
    )
  }
}
