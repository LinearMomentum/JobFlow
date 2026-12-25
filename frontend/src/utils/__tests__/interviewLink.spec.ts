import { expect, it } from 'vitest'
import { isInterviewUrl, nextInterview } from '../interviewLink'

const today = new Date(2027, 0, 8)
const first = { roundNo: 1, interviewDate: '2027-01-08', interviewTime: '09:00', interviewUrl: null }
const second = { ...first, roundNo: 2, interviewTime: '14:00', interviewUrl: 'https://example.org/room?a=5' }

it('selects by schedule without substituting a later link', () => {
  expect(nextInterview([second, first], today)).toBe(first)
  expect(nextInterview([{ ...first, interviewTime: null }, second], today)).toBe(second)
  expect(nextInterview([second], new Date(2027, 0, 9))).toBeUndefined()
})

it('only accepts web meeting URLs', () => {
  expect(isInterviewUrl(second.interviewUrl)).toBe(true)
  for (const url of ['javascript:alert(1)', '//host', 'https://', 'https://a:b@host', 'bad']) {
    expect(isInterviewUrl(url)).toBe(false)
  }
})
