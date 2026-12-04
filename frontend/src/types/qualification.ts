export interface Qualification {
  id: number
  name: string
  acquiredDate: string
  score: string | null
  createdAt: string
  updatedAt: string
}

export interface QualificationPayload {
  name: string
  acquiredDate: string
  score?: string | null
}
