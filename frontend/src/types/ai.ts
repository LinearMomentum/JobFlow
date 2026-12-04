export interface AiConfig {
  configured: boolean
  endpoint: string | null
  model: string | null
  enabled: boolean
  hasApiKey: boolean
  lastTestStatus: 'not_tested' | 'success' | 'failed' | string
  lastTestedAt: string | null
  updatedAt: string | null
}

export interface AiConfigUpdatePayload {
  endpoint?: string | null
  apiKey?: string
  model?: string | null
  enabled: boolean
  clearApiKey?: boolean
}

export interface ConnectionTestResult {
  connected: boolean
  errorCode: string | null
  message: string
  testedAt: string
}

export interface AiRecord {
  id: number
  sceneType: string
  triggerText: string
  resultText: string
  createdAt: string
}

export interface AiTask {
  id: number
  taskType: string
  targetType: string
  targetId: number
  projectId: number | null
  status: 'pending' | 'running' | 'succeeded' | 'failed' | 'interrupted' | string
  errorCode: string | null
  errorMessage: string | null
  createdAt: string
  updatedAt: string
  startedAt: string | null
  finishedAt: string | null
}
