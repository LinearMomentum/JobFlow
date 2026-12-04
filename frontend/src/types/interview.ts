export interface QaTranslation {
  jpQuestionText: string
  jpAnswerText: string
  updatedAt: string
}

export interface QaItem {
  id: number
  questionText: string
  answerText: string
  sortOrder: number
  translation: QaTranslation | null
  createdAt: string
  updatedAt: string
}

export interface RoundReview {
  roundId: number
  content: string
  generatedAt: string
  updatedAt: string
}

export interface QaItemPayload {
  questionText: string
  answerText: string
  sortOrder?: number
}

export interface QaTranslationPayload {
  jpQuestionText: string
  jpAnswerText: string
}
