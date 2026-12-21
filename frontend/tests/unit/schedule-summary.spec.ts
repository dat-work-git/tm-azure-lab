import { describe, expect, it } from 'vitest'
import type { Schedule, Shift, Team, User } from '@/types'
import { buildRegisteredScheduleRows, groupSchedulesByTeam } from '@/utils/schedule-summary'

const users: User[] = [
  { id: 1, username: 'lan', fullName: 'Phạm Lan', email: 'lan@example.test', role: 'USER', teamId: 10, status: 'ACTIVE' },
  { id: 2, username: 'minh', fullName: 'Trần Minh', email: 'minh@example.test', role: 'LEADER', teamId: 10, status: 'ACTIVE' }
]
const shifts: Shift[] = [
  { id: 1, code: 'MORNING', name: 'Buổi sáng', startTime: '10:00:00', endTime: '13:00:00' },
  { id: 2, code: 'AFTERNOON', name: 'Buổi chiều', startTime: '14:30:00', endTime: '18:00:00' }
]
const days = [{ iso: '2026-09-14', label: 'T2' }, { iso: '2026-09-15', label: 'T3' }]

describe('registered schedule summary', () => {
  it('keeps every team available for selection, including an empty fourth team', () => {
    const teams = [10, 20, 30, 40].map((id) => ({ id, code: `T${id}`, name: `Team ${id}`, description: '', status: 'ACTIVE' as const }))
    const schedules: Schedule[] = [10, 20, 30].map((teamId) => ({ id: teamId, userId: teamId, teamId, weekStart: '2026-09-14', entries: [] }))
    const groups = groupSchedulesByTeam(schedules, teams)
    expect(groups).toHaveLength(4)
    expect(groups[3].schedules).toEqual([])
    for (const group of groups) expect(group.schedules.every((schedule) => schedule.teamId === group.id)).toBe(true)
  })

  it('retains schedules from a team absent from the current team directory', () => {
    const schedule: Schedule = { id: 1, userId: 1, teamId: 99, weekStart: '2026-09-14', entries: [] }
    expect(groupSchedulesByTeam([schedule], [])).toEqual([{ id: 99, name: 'Team 99', schedules: [schedule] }])
  })
  it('groups saved entries by member and day in shift order', () => {
    const schedules: Schedule[] = [{ id: 1, userId: 1, teamId: 10, weekStart: '2026-09-14', entries: [
      { id: 2, shiftDefinitionId: 2, workDate: '2026-09-14', note: null },
      { id: 1, shiftDefinitionId: 1, workDate: '2026-09-14', note: null },
      { id: 3, shiftDefinitionId: 2, workDate: '2026-09-15', note: null }
    ] }]

    const rows = buildRegisteredScheduleRows(schedules, users, shifts, days, [{ id: 10, code: 'T1', name: 'Team 1', description: '', status: 'ACTIVE' } as Team])

    expect(rows).toHaveLength(1)
    expect(rows[0].teamName).toBe('Team 1')
    expect(rows[0].days[0].shifts).toEqual(['Buổi sáng', 'Buổi chiều'])
    expect(rows[0].days[0].entries.map((entry) => entry.name)).toEqual(['Buổi sáng', 'Buổi chiều'])
    expect(rows[0].days[1].shifts).toEqual(['Buổi chiều'])
    expect(rows[0].total).toBe(3)
  })

  it('omits users with no saved entry in the selected week', () => {
    const schedules: Schedule[] = [{ id: null, userId: 2, teamId: 10, weekStart: '2026-09-14', entries: [] }]
    expect(buildRegisteredScheduleRows(schedules, users, shifts, days)).toEqual([])
  })

  it('shows OFF on empty days when a member has submitted their week', () => {
    const schedule: Schedule = { id: 4, userId: 1, teamId: 10, weekStart: '2026-09-14', entries: [] }
    const rows = buildRegisteredScheduleRows([schedule], users, shifts, days)
    expect(rows).toHaveLength(1)
    expect(rows[0].days.map((day) => day.entries)).toEqual([[], []])
    expect(rows[0].total).toBe(0)
  })

  it('preserves per-shift OFF state and counts it separately', () => {
    const schedule: Schedule = { id: 5, userId: 1, teamId: 10, weekStart: '2026-09-14', entries: [
      { id: 10, shiftDefinitionId: 1, workDate: '2026-09-14', note: null, off: true },
      { id: 11, shiftDefinitionId: 2, workDate: '2026-09-15', note: null, off: false }
    ] }
    const [row] = buildRegisteredScheduleRows([schedule], users, shifts, days)
    expect(row.days[0].entries[0]).toMatchObject({ id: 10, off: true })
    expect(row.total).toBe(2)
    expect(row.offTotal).toBe(1)
  })

  it('puts an admin assigned as team leader first', () => {
    const admin: User = { id: 3, username: 'admin-leader', fullName: 'Admin Leader', email: 'admin@example.test', role: 'ADMIN', teamId: 10, status: 'ACTIVE' }
    const member: User = { id: 4, username: 'member2', fullName: 'A Member', email: 'member2@example.test', role: 'USER', teamId: 10, status: 'ACTIVE' }
    const schedules: Schedule[] = [
      { id: 7, userId: member.id, teamId: 10, weekStart: '2026-09-14', entries: [] },
      { id: 8, userId: admin.id, teamId: 10, weekStart: '2026-09-14', entries: [] }
    ]
    const rows = buildRegisteredScheduleRows(schedules, [...users, admin, member], shifts, days,
      [{ id: 10, code: 'T1', name: 'Team 1', description: '', status: 'ACTIVE', leaderUserId: admin.id } as Team])
    expect(rows.map((row) => row.user.id)).toEqual([admin.id, member.id])
  })
})
