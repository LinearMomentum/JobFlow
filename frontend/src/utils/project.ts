import type { ProjectType, RoundStatus } from '@/types/project'

export type TagType = 'primary' | 'success' | 'info' | 'warning' | 'danger'

export function projectTypeTagType(type: ProjectType): TagType {
  return type === 'case_interview' ? 'warning' : 'primary'
}

export function roundStatusTagType(status: RoundStatus): TagType {
  if (status === 'reviewed') {
    return 'success'
  }
  if (status === 'recorded') {
    return 'warning'
  }
  return 'info'
}
