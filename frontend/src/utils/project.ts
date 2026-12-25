import type { ProjectType, RoundStatus } from '@/types/project'

export type TagType = 'primary' | 'success' | 'info' | 'warning' | 'danger'

const postalCodePrefix = /^(?:〒\s*)?[0-9０-９]{3}\s*[-－‐‑−ー]?\s*[0-9０-９]{4}(?![0-9０-９])\s*/

export function formatAddressArea(address?: string | null): string {
  const withoutPostalCode = (address ?? '').trim().replace(postalCodePrefix, '')
  return withoutPostalCode.split(/[0-9０-９]/, 1)[0].trim() || '—'
}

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
