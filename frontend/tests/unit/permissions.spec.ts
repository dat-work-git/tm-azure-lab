import { describe, expect, it } from 'vitest'
import { isAdminRole } from '@/utils/permissions'

describe('member management permission', () => {
  it('allows management controls for admin roles only', () => {
    expect(isAdminRole('ADMIN')).toBe(true)
    expect(isAdminRole('SYSTEM_ADMIN')).toBe(true)
    expect(isAdminRole('LEADER')).toBe(false)
    expect(isAdminRole('USER')).toBe(false)
    expect(isAdminRole(null)).toBe(false)
  })
})
