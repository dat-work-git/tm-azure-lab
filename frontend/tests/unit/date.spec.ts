import { describe, expect, it } from 'vitest'
import { formatDateOnly, parseDateOnly, startOfWeekMonday, weekRange } from '@/utils/date'

describe('date helpers', () => {
  it('keeps local date-only values stable in UTC+7', () => {
    const value = parseDateOnly('2026-09-17')
    expect(formatDateOnly(value)).toBe('2026-09-17')
  })

  it('calculates Monday-to-Sunday week ranges', () => {
    const monday = startOfWeekMonday(parseDateOnly('2026-09-17'))
    expect(formatDateOnly(monday)).toBe('2026-09-14')
    expect(weekRange(parseDateOnly('2026-09-17'))).toMatchObject({ from: '2026-09-14', to: '2026-09-20' })
  })
})
