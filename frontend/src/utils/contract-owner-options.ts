import type { Team, User } from '@/types'

export function canOwnContract(
  user: Pick<User, 'id' | 'role' | 'status'>,
  teams: Pick<Team, 'leaderUserId' | 'status'>[]
): boolean {
  if (user.status !== 'ACTIVE') return false
  if (user.role === 'USER' || user.role === 'LEADER') return true
  return user.role === 'ADMIN'
    && teams.some((team) => team.status === 'ACTIVE' && team.leaderUserId === user.id)
}
