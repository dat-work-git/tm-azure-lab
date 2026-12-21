/** Keep a valid selection on reload; never use null to mean all teams. */
export function resolveSelectedTeam(teams: ReadonlyArray<{ id: number }>, selectedId: number | null): number | null {
  return teams.some((team) => team.id === selectedId) ? selectedId : teams[0]?.id ?? null
}

export function onlySelectedTeam<T extends { id: number }>(teams: readonly T[], selectedId: number | null): T[] {
  return selectedId == null ? [] : teams.filter((team) => team.id === selectedId)
}
