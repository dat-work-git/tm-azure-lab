import { describe, expect, it } from 'vitest'
import type { Team, User } from '@/types'
import { canOwnContract } from '@/utils/contract-owner-options'

const activeTeam: Pick<Team, 'leaderUserId' | 'status'> = { leaderUserId: 12, status: 'ACTIVE' }
const user = (id: number, role: User['role'], status: User['status'] = 'ACTIVE') => ({ id, role, status })

describe('contract owner options', () => {
  it.each(['USER', 'LEADER'] as const)('allows an active %s', (role) => {
    expect(canOwnContract(user(3, role), [])).toBe(true)
  })

  it('allows an admin assigned as leader of an active team', () => {
    expect(canOwnContract(user(12, 'ADMIN'), [activeTeam])).toBe(true)
  })

  it('does not allow an admin who is not a team leader', () => {
    expect(canOwnContract(user(13, 'ADMIN'), [activeTeam])).toBe(false)
  })

  it('does not allow an admin assigned only to an inactive team', () => {
    expect(canOwnContract(user(12, 'ADMIN'), [{ ...activeTeam, status: 'INACTIVE' }])).toBe(false)
  })

  it.each(['DIRECTOR', 'SYSTEM_ADMIN'] as const)('does not allow %s as a contract owner', (role) => {
    expect(canOwnContract(user(12, role), [activeTeam])).toBe(false)
  })

  it('does not allow an inactive member or leader', () => {
    expect(canOwnContract(user(3, 'USER', 'INACTIVE'), [])).toBe(false)
    expect(canOwnContract(user(4, 'LEADER', 'INACTIVE'), [])).toBe(false)
  })
})
