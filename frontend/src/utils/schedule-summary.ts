import type { Schedule, Shift, Team, User } from '@/types'

export interface ScheduleSummaryDay {
  iso: string
  label: string
  shifts: string[]
  entries: Array<{ id: number; shiftDefinitionId: number; name: string; off: boolean }>
}

export interface RegisteredScheduleRow {
  user: Pick<User, 'id' | 'fullName' | 'teamId' | 'avatarUrl' | 'role'>
  scheduleId: number
  version: number | null
  teamName: string
  days: ScheduleSummaryDay[]
  total: number
  offTotal: number
}

export function groupSchedulesByTeam(schedules: Schedule[], teams: Team[]) {
  const names = new Map<number | null, string>(teams.map((team) => [team.id, team.name]))
  // Include empty teams, and retain historical teams missing from the current directory.
  for (const schedule of schedules) if (!names.has(schedule.teamId)) names.set(schedule.teamId,
    schedule.teamId == null ? 'Ban quản lý' : `Team ${schedule.teamId}`)
  return [...names].map(([id, name]) => ({ id, name, schedules: schedules.filter((schedule) => schedule.teamId === id) }))
}

export function buildRegisteredScheduleRows(
  schedules: Schedule[],
  users: User[],
  shifts: Shift[],
  days: Array<{ iso: string; label: string }>,
  teams: Team[] = []
): RegisteredScheduleRow[] {
  const usersById = new Map(users.map((user) => [user.id, user]))
  const shiftNames = new Map(shifts.map((shift) => [shift.id, shift.name]))
  const shiftOrder = new Map(shifts.map((shift, index) => [shift.id, index]))
  const teamNames = new Map(teams.map((team) => [team.id, team.name]))
  const teamLeaders = new Map(teams.filter((team) => team.leaderUserId != null).map((team) => [team.id, team.leaderUserId as number]))

  return schedules
    .map((schedule): RegisteredScheduleRow | null => {
      if (schedule.id == null) return null
      const currentUser = usersById.get(schedule.userId)
      const user: Pick<User, 'id' | 'fullName' | 'teamId' | 'avatarUrl' | 'role'> | undefined = currentUser ? { ...currentUser, teamId: schedule.teamId } : (schedule.userFullName
        ? { id: schedule.userId, fullName: schedule.userFullName, teamId: schedule.teamId, avatarUrl: schedule.userAvatarUrl, role: 'USER' }
        : undefined)
      if (!user) return null
      const entriesByDate = new Map<string, Map<number, Schedule['entries'][number]>>()
      schedule.entries.forEach((entry) => {
        if (!days.some((day) => day.iso === entry.workDate) || !shiftNames.has(entry.shiftDefinitionId)) return
        const entries = entriesByDate.get(entry.workDate) ?? new Map<number, Schedule['entries'][number]>()
        entries.set(entry.shiftDefinitionId, entry)
        entriesByDate.set(entry.workDate, entries)
      })

      const summaryDays = days.map((day) => {
        const entries = [...(entriesByDate.get(day.iso)?.values() ?? [])]
          .sort((left, right) => (shiftOrder.get(left.shiftDefinitionId) ?? Number.MAX_SAFE_INTEGER) - (shiftOrder.get(right.shiftDefinitionId) ?? Number.MAX_SAFE_INTEGER))
        return {
          iso: day.iso,
          label: day.label,
          shifts: entries.map((entry) => shiftNames.get(entry.shiftDefinitionId) as string),
          entries: entries.map((entry) => ({
            id: entry.id,
            shiftDefinitionId: entry.shiftDefinitionId,
            name: shiftNames.get(entry.shiftDefinitionId) as string,
            off: entry.off ?? false
          }))
        }
      })
      return {
        user,
        scheduleId: schedule.id,
        version: schedule.version ?? null,
        teamName: user.teamId == null ? 'Ban quản lý' : teamNames.get(user.teamId) ?? `Team ${user.teamId}`,
        days: summaryDays,
        total: summaryDays.reduce((count, day) => count + day.entries.length, 0),
        offTotal: summaryDays.reduce((count, day) => count + day.entries.filter((entry) => entry.off).length, 0)
      }
    })
    .filter((row): row is RegisteredScheduleRow => row !== null)
    .sort((left, right) => {
      const isLeader = (row: RegisteredScheduleRow) => row.user.role === 'LEADER' || teamLeaders.get(row.user.teamId ?? -1) === row.user.id
      const leaderOrder = Number(isLeader(right)) - Number(isLeader(left))
      return leaderOrder || left.user.fullName.localeCompare(right.user.fullName, 'vi')
    })
}
