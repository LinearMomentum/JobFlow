import type { Round } from '@/types/project'

export function isInterviewUrl(value: string): boolean {
  if (!/^https?:\/\/[^/]/i.test(value) || /[\s\\]/.test(value) || value.length > 2048) return false
  try {
    const url = new URL(value)
    return !url.username && !url.password
  } catch {
    return false
  }
}

type Schedule = Pick<Round, 'interviewDate' | 'interviewTime' | 'roundNo' | 'interviewUrl'>

export function nextInterview(rounds: Schedule[], now = new Date()) {
  const today = [now.getFullYear(), now.getMonth() + 1, now.getDate()]
    .map(part => String(part).padStart(2, '0')).join('-')
  return rounds.filter(round => round.interviewDate >= today)
    .sort((a, b) => a.interviewDate.localeCompare(b.interviewDate)
      || (a.interviewTime ?? '24:00').localeCompare(b.interviewTime ?? '24:00')
      || a.roundNo - b.roundNo)[0]
}
