export type MockSessionStatus = 'in_progress' | 'ended'

export type MockGenerationStatus = 'not_started' | 'generating' | 'generated' | 'failed'

export type MockMessageType = 'question' | 'answer'

export interface MockMessage {
  id: number
  messageType: MockMessageType
  content: string
  translatedText: string | null
  sortOrder: number
  createdAt: string
  updatedAt: string
}

export interface MockText {
  content: string
  generatedAt: string
  updatedAt: string
}

export interface MockSessionSummary {
  id: number
  status: MockSessionStatus
  startedAt: string
  endedAt: string | null
  answeredCount: number
  feedbackStatus: MockGenerationStatus
  reportStatus: MockGenerationStatus
  createdAt: string
}

export interface MockSessionDetail extends MockSessionSummary {
  messages: MockMessage[]
  feedback: MockText | null
  report: MockText | null
  feedbackTaskId: number | null
  reportTaskId: number | null
  updatedAt: string
}

export interface EndMockSessionResult {
  session: MockSessionSummary
  feedbackTaskId: number | null
  noticeCode: string | null
}

export interface MockSessionListParams {
  status?: MockSessionStatus
  page?: number
  pageSize?: number
}
