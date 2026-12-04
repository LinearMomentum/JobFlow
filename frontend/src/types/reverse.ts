export interface ReverseQuestion {
  id: number
  content: string
  note: string | null
  sortOrder: number
}

export interface ReverseQuestionList {
  items: ReverseQuestion[]
  canGenerate: boolean
  generateBlockedReason: string | null
  canRewrite: boolean
  rewriteBlockedReason: string | null
  previousRoundId: number | null
  previousReviewAvailable: boolean
}

export interface CandidateList {
  candidates: Array<{ content: string }>
}

export interface RewriteItems {
  items: Array<{ content: string }>
}

export interface ReverseQuestionSaveItem {
  content: string
  note?: string | null
  sortOrder?: number
}
