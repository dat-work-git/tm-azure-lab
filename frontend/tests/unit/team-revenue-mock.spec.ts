import { afterEach, describe, expect, it, vi } from 'vitest'

describe('team revenue summary', () => {
  afterEach(() => vi.resetModules())

  it('counts active contracts on the sixth and fifth, excludes next sixth and cancelled contracts, and includes empty teams', async () => {
    vi.resetModules()
    const api = await import('@/mocks/api')
    await api.mockLogin('admin.demo', 'Demo@12345')
    const payload = { ownerUserId: 111, address: 'Revenue boundary test', roomPrice: 10000000, commission: 10, discountAmount: 0, depositType: 'MONTH' as const, deposit: 1.5, contractDuration: 12 }
    const before = await api.getTeamRevenue('2028-10-06')
    await api.createContract({ ...payload, closedDate: '2028-10-06' })
    await api.createContract({ ...payload, closedDate: '2028-11-05' })
    await api.createContract({ ...payload, closedDate: '2028-11-06' })
    await api.createContract({ ...payload, closedDate: null })
    const cancelled = await api.createContract({ ...payload, closedDate: '2028-10-20' })
    await api.cancelContract(cancelled.id)
    const summary = await api.getTeamRevenue('2028-10-06')
    expect(summary.teams).toHaveLength(before.teams.length)
    expect(summary.totalContracts).toBe(2)
    expect(summary.totalRevenue).toBe('2000000.00')
    expect(summary.teams.some(team => team.revenue === '0.00')).toBe(true)
    const details = await api.getTeamRevenueDetails(1, '2028-10-06')
    expect(details.team.contractCount).toBe(2)
    expect(details.members.find(member => member.userId === 111)?.revenue).toBe('2000000.00')
    expect((await api.listContracts({ status: 'ACTIVE', teamId: 1, from: '2028-10-06', to: '2028-11-05' })).map(contract => contract.closedDate))
      .toEqual(expect.arrayContaining(['2028-10-06', '2028-11-05']))
    await api.mockLogout()
  })

  it('denies both manager endpoints to leaders and members', async () => {
    const api = await import('@/mocks/api')
    for (const account of ['leader.team1', 'member.team1']) {
      await api.mockLogin(account, 'Demo@12345')
      await expect(api.getTeamRevenue('2026-10-06')).rejects.toThrow('Không có quyền')
      await expect(api.getTeamRevenueDetails(2, '2026-10-06')).rejects.toThrow('Không có quyền')
    }
    await api.mockLogout()
  })
})
