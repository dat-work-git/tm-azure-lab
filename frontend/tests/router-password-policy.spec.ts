import { beforeEach, describe, expect, it, vi } from 'vitest'

const state = vi.hoisted(() => ({
  auth: {
    bootstrap: vi.fn().mockResolvedValue(undefined),
    unavailable: false,
    isAuthenticated: true,
    user: { role: 'USER', mustChangePassword: true }
  },
  guard: undefined as undefined | ((to: any) => Promise<unknown>)
}))

vi.mock('@/stores/auth', () => ({ useAuthStore: () => state.auth }))
vi.mock('vue-router', () => ({
  createWebHistory: vi.fn(),
  createRouter: () => ({ beforeEach: (guard: typeof state.guard) => { state.guard = guard } })
}))

import '@/router'

describe('routing without mandatory first-login password changes', () => {
  beforeEach(() => {
    state.auth.unavailable = false
    state.auth.isAuthenticated = true
    state.auth.user = { role: 'USER', mustChangePassword: true }
  })

  it.each(['dashboard', 'contracts', 'payroll', 'schedule'])('allows %s despite a legacy password-change flag', async (name) => {
    expect(await state.guard!({ name, fullPath: `/${name}`, meta: {} })).toBe(true)
    expect(state.auth.bootstrap).toHaveBeenCalled()
  })

  it('still redirects unauthenticated users to login', async () => {
    state.auth.isAuthenticated = false
    expect(await state.guard!({ name: 'contracts', fullPath: '/contracts', meta: {} }))
      .toEqual({ name: 'login', query: { redirect: '/contracts' } })
  })

  it('still enforces role-based page access', async () => {
    expect(await state.guard!({ name: 'teams', fullPath: '/teams', meta: { roles: ['SYSTEM_ADMIN', 'ADMIN'] } }))
      .toEqual({ name: 'dashboard' })
  })

  it('still handles an unavailable backend', async () => {
    state.auth.unavailable = true
    expect(await state.guard!({ name: 'contracts', fullPath: '/contracts', meta: {} }))
      .toEqual({ name: 'service-unavailable', query: { redirect: '/contracts' } })
  })
})
