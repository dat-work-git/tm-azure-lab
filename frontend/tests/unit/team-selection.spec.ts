import { describe, expect, it } from 'vitest'
import { onlySelectedTeam, resolveSelectedTeam } from '@/utils/team-selection'

const teams = [1, 2, 3, 4].map((id) => ({ id, name: `Team ${id}` }))

describe('single-team viewing', () => {
  it('defaults to the first team instead of showing all four', () => {
    const selected = resolveSelectedTeam(teams, null)
    expect(selected).toBe(1)
    expect(onlySelectedTeam(teams, selected)).toEqual([teams[0]])
  })

  it('shows only the newly selected team and keeps it on reload', () => {
    expect(onlySelectedTeam(teams, 2)).toEqual([teams[1]])
    expect(onlySelectedTeam(teams, 4)).toEqual([teams[3]])
    expect(resolveSelectedTeam(teams, 4)).toBe(4)
  })

  it('never treats missing or unknown selections as all teams', () => {
    expect(onlySelectedTeam(teams, null)).toEqual([])
    expect(onlySelectedTeam(teams, 99)).toEqual([])
  })

  it('falls back if a selected team is removed and handles an empty directory', () => {
    expect(resolveSelectedTeam(teams, 99)).toBe(1)
    expect(resolveSelectedTeam([], 1)).toBeNull()
    expect(onlySelectedTeam([], null)).toEqual([])
  })
})
