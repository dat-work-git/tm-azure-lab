import { beforeEach, describe, expect, it, vi } from 'vitest'
const request = vi.hoisted(() => vi.fn().mockResolvedValue({}))
vi.mock('@/core/http/api-client', () => ({ request, apiClient: {}, ensureCsrf: vi.fn() }))
import { realGetTeamRevenue, realGetTeamRevenueDetails, realListContracts } from '@/services/real-api'

describe('team revenue API parameters', () => {
  beforeEach(() => request.mockClear())
  it('sends the explicit cycle to the summary and selected team endpoints', async () => {
    await realGetTeamRevenue('2026-10-06')
    expect(request).toHaveBeenLastCalledWith({ method: 'GET', url: '/dashboard/team-revenue', params: { periodStart: '2026-10-06' } })
    await realGetTeamRevenueDetails(3, '2026-10-06')
    expect(request).toHaveBeenLastCalledWith({ method: 'GET', url: '/dashboard/team-revenue/3', params: { periodStart: '2026-10-06' } })
  })
  it('loads contract sources with active status, exact team, and inclusive closing-date range', async () => {
    request.mockResolvedValueOnce({ content: [], last: true })
    await realListContracts({ status: 'ACTIVE', teamId: 3, from: '2026-10-06', to: '2026-11-05' })
    expect(request).toHaveBeenCalledTimes(1)
    expect(request).toHaveBeenCalledWith(expect.objectContaining({ url: '/contracts', params: expect.objectContaining({ status: 'ACTIVE', teamId: 3, from: '2026-10-06', to: '2026-11-05' }) }))
  })
})
