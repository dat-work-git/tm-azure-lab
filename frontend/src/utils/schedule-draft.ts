import type { ScheduleEntry } from '@/types'

export function hasScheduleEntry(entries: ScheduleEntry[], shiftId: number, workDate: string): boolean {
  return entries.some((entry) => entry.shiftDefinitionId === shiftId && entry.workDate === workDate)
}

export function toggleScheduleDay(entries: ScheduleEntry[], shiftId: number, workDate: string): ScheduleEntry[] {
  if (hasScheduleEntry(entries, shiftId, workDate)) {
    return entries.filter((entry) => entry.shiftDefinitionId !== shiftId || entry.workDate !== workDate)
  }
  return [...entries, { id: 0, shiftDefinitionId: shiftId, workDate, note: null }]
}

export function toggleScheduleWeek(entries: ScheduleEntry[], shiftId: number, workDates: string[]): ScheduleEntry[] {
  const hasWholeWeek = workDates.every((workDate) => hasScheduleEntry(entries, shiftId, workDate))
  if (hasWholeWeek) {
    const selectedDates = new Set(workDates)
    return entries.filter((entry) => entry.shiftDefinitionId !== shiftId || !selectedDates.has(entry.workDate))
  }
  const nextEntries = [...entries]
  workDates.forEach((workDate) => {
    if (!hasScheduleEntry(nextEntries, shiftId, workDate)) {
      nextEntries.push({ id: 0, shiftDefinitionId: shiftId, workDate, note: null })
    }
  })
  return nextEntries
}
