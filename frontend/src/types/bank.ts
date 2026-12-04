export const EXAM_CODES = ['ap', 'fe', 'toeic', 'spi', 'jlpt_n1'] as const

export type ExamCode = (typeof EXAM_CODES)[number]

export type PracticeMode = 'random' | 'category' | 'wrong'

/**
 * 暂时不在题库界面展示的资格；题库准备好后移除对应编码即可恢复入口。
 */
export const HIDDEN_EXAM_CODES: ReadonlySet<ExamCode> = new Set<ExamCode>(['spi'])

export function isExamCode(value: string): value is ExamCode {
  return (EXAM_CODES as readonly string[]).includes(value)
}

export function isVisibleExamCode(value: string): boolean {
  return isExamCode(value) && !HIDDEN_EXAM_CODES.has(value)
}

export interface QuestionPassage {
  id: number
  text: string | null
  imageUrls: string[]
}

export interface QuestionBankSummaryItem {
  examCode: ExamCode
  questionCount: number
  wrongCount: number
}

export interface QuestionBankSummary {
  items: QuestionBankSummaryItem[]
}

export interface QuestionCategoryItem {
  category: string
  questionCount: number
}

export interface QuestionCategoryList {
  items: QuestionCategoryItem[]
}

export interface PracticeQuestion {
  id: number
  examCode: ExamCode
  category: string | null
  passage: QuestionPassage | null
  questionText: string
  optionA: string
  optionB: string
  optionC: string
  optionD: string
  options: string[]
  imageUrls: string[]
  updatedAt: string
}

export interface QuestionDetail extends PracticeQuestion {
  sourceSection: string | null
  sourceYear: string | null
  sourceQuestionNo: string | null
  answer: string
  explanation: string | null
  aiExplanation: string | null
  createdAt: string
}

export interface CheckResult {
  correct: boolean
  correctAnswer: string
  explanation: string | null
  aiExplanation: string | null
  wrongItemId: number | null
}

export interface WrongItem {
  id: number
  questionId: number
  examCode: ExamCode
  category: string | null
  questionText: string
  createdAt: string
}

export interface ImportError {
  rowNumber: number
  field: string
  message: string
}

export interface ImportResult {
  total: number
  success: number
  skipped: number
  failed: number
  errors: ImportError[]
}

export interface StartPracticeSessionResponse {
  sessionId: number | null
  questions: PracticeQuestion[]
}

export type PracticeSessionStatus = 'in_progress' | 'completed'

export interface PracticeSessionSummary {
  id: number
  examCode: ExamCode
  mode: PracticeMode
  category: string | null
  status: PracticeSessionStatus
  startedAt: string
  endedAt: string | null
  requestedLimit: number
  questionCount: number
  answeredCount: number
  correctCount: number
  accuracy: number
}

export interface PracticeAnswerDetail {
  questionId: number
  category: string | null
  sourceSection: string | null
  questionText: string
  selectedAnswer: string
  selectedOptionText: string | null
  correctAnswer: string
  correctOptionText: string | null
  correct: boolean
  answeredAt: string
}

export interface PracticeSessionDetail {
  session: PracticeSessionSummary
  answers: PracticeAnswerDetail[]
}

export interface ExamPracticeStat {
  examCode: ExamCode
  totalQuestions: number
  practicedQuestions: number
  unseenQuestions: number
  coverageRate: number
  totalAnswers: number
  correctAnswers: number
  accuracyRate: number
}

export interface CategoryPracticeStat {
  examCode: ExamCode
  category: string | null
  totalQuestions: number
  practicedQuestions: number
  unseenQuestions: number
  coverageRate: number
  totalAnswers: number
  correctAnswers: number
  accuracyRate: number
}

export interface PracticeStats {
  exams: ExamPracticeStat[]
  categories: CategoryPracticeStat[]
}
