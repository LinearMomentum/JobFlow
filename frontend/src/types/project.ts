export type ProjectType = 'company_interview' | 'case_interview'

export type ProjectTypeFilter = 'all' | ProjectType

export type RoundStatus = 'not_recorded' | 'recorded' | 'reviewed'

export interface ProjectListItem {
  id: number
  projectName: string
  projectType: ProjectType
  companyName: string
  jobTitle: string | null
  caseTitle: string | null
  roundCount: number
  nextInterviewDate: string | null
  updatedAt: string
}

export interface Project {
  id: number
  projectType: ProjectType
  companyName: string
  companyNature: string | null
  companyAddress: string | null
  companyScope: string | null
  jobTitle: string | null
  jobDescription: string | null
  caseTitle: string | null
  caseDescription: string | null
  projectName: string
  roundCount: number
  createdAt: string
  updatedAt: string
}

export interface SelfIntroSummary {
  draftStatus: string
  hasFinal: boolean
  hasPending: boolean
  pendingGeneratedAt: string | null
  draftTaskId: number | null
}

export interface AiRecordSummary {
  lastUpdatedAt: string | null
  count: number
}

export interface Round {
  id: number
  projectId: number
  roundNo: number
  name: string
  interviewDate: string
  plannedDurationMinutes: number
  status: RoundStatus
  qaCount: number
  hasReview: boolean
  createdAt: string
  updatedAt: string
}

export interface ProjectOverview {
  project: Project
  rounds: Round[]
  selfIntro: SelfIntroSummary
  aiRecord: AiRecordSummary
}

export interface CreateProjectResult {
  project: Project
  selfIntroDraftTaskId: number | null
}

export interface ProjectPayload {
  projectType: ProjectType
  companyName: string
  companyNature?: string | null
  companyAddress?: string | null
  companyScope?: string | null
  jobTitle?: string | null
  jobDescription?: string | null
  caseTitle?: string | null
  caseDescription?: string | null
}

export interface RoundPayload {
  name?: string
  interviewDate: string
  plannedDurationMinutes: number
}

export interface ProjectListParams {
  keyword?: string
  type?: ProjectTypeFilter
  page?: number
  pageSize?: number
}
