import type { Role } from '@/types'

export function isAdminRole(role: Role | null | undefined): boolean {
  return role === 'SYSTEM_ADMIN' || role === 'DIRECTOR' || role === 'ADMIN'
}
