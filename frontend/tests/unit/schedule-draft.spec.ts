import { describe, expect, it } from 'vitest'
import type { ScheduleEntry } from '@/types'
import { hasScheduleEntry, toggleScheduleDay, toggleScheduleWeek } from '@/utils/schedule-draft'

describe('schedule draft helpers', () => {
  it('allows selecting multiple independent days and shifts before saving', () => {
    const monday = toggleScheduleDay([], 1, '2026-09-14')
    const tuesday = toggleScheduleDay(monday, 1, '2026-09-15')
    const afternoon = toggleScheduleDay(tuesday, 2, '2026-09-14')

    expect(afternoon).toHaveLength(3)
    expect(hasScheduleEntry(afternoon, 1, '2026-09-14')).toBe(true)
    expect(hasScheduleEntry(afternoon, 1, '2026-09-15')).toBe(true)
    expect(hasScheduleEntry(afternoon, 2, '2026-09-14')).toBe(true)
  })

  it('selects and removes a whole shift without changing another shift', () => {
    const dates = ['2026-09-14', '2026-09-15']
    const afternoon: ScheduleEntry = {
      id: 9,
      shiftDefinitionId: 2,
      workDate: '2026-09-14',
      note: null
    }

    const selected = toggleScheduleWeek([afternoon], 1, dates)
    expect(selected).toHaveLength(3)

    const removed = toggleScheduleWeek(selected, 1, dates)
    expect(removed).toEqual([afternoon])
  })
})
