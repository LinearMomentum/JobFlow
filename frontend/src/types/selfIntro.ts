export interface Attachment {
  id: number
  originalName: string
  contentType: string | null
  fileSizeBytes: number
  createdAt: string
  downloadUrl: string
}

export interface SelfIntro {
  finalContent: string | null
  pendingContent: string | null
  pendingSource: 'initial' | 'rewrite' | null
  draftStatus: 'none' | 'not_generated' | 'generating' | 'generated' | 'failed' | string
  pendingGeneratedAt: string | null
  draftTaskId: number | null
  attachments: Attachment[]
  updatedAt: string | null
}
