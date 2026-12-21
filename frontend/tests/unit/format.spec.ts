import { describe, expect, it } from 'vitest'
import { formatDate, formatMoney } from '@/utils/format'

describe('format helpers', () => {
  it('formats VND without decimal digits', () => {
    expect(formatMoney(4500000)).toContain('4.500.000')
  })

  it('formats ISO date for Vietnamese users', () => {
    expect(formatDate('2026-09-17')).toBe('17/09/2026')
    expect(formatDate(null)).toBe('—')
  })
})
