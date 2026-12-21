import { describe, expect, it } from 'vitest'
import { currentRevenueMonth, formatTeamRevenueMoney, moveRevenueMonth, revenuePeriod } from '@/utils/revenue-period'

describe('team revenue periods', () => {
  it('uses the sixth through the following fifth', () => {
    expect(revenuePeriod('2026-10')).toEqual({ from: '2026-10-06', to: '2026-11-05', endExclusive: '2026-11-06' })
  })
  it('changes default period at Vietnamese midnight, independent of host timezone', () => {
    expect(currentRevenueMonth(new Date('2026-11-05T16:59:59Z'))).toBe('2026-10')
    expect(currentRevenueMonth(new Date('2026-11-05T17:00:00Z'))).toBe('2026-11')
    expect(currentRevenueMonth(new Date('2027-01-01T03:00:00Z'))).toBe('2026-12')
  })
  it('handles year boundaries and leap years', () => {
    expect(revenuePeriod('2024-02').to).toBe('2024-03-05')
    expect(moveRevenueMonth('2026-12', 1)).toBe('2027-01')
    expect(moveRevenueMonth('2026-01', -1)).toBe('2025-12')
  })
  it.each(['', '2026-00', '2026-13', '2026-1', '2026-10-06', '0000-01'])('rejects invalid month %s', (month) => {
    expect(() => revenuePeriod(month)).toThrow('tháng hợp lệ')
  })
  it('formats zero and very large totals without converting to JS number', () => {
    expect(formatTeamRevenueMoney('0.00')).toBe('0 ₫')
    expect(formatTeamRevenueMoney('9007199254740993.10')).toBe('9.007.199.254.740.993,10 ₫')
  })
})
