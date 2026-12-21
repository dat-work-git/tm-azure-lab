import { describe, expect, it, vi } from 'vitest'

describe('live payroll viewing', () => {
  it('never saves by viewing, reflects contract changes and keeps saved history unchanged', async () => {
    vi.resetModules()
    const api = await import('@/mocks/api')
    await api.mockLogin('admin.demo', 'Demo@12345')
    const period = await api.mockCreatePayrollPeriod('2026-09-06')
    let config = await api.mockGetPayrollConfiguration(period.id)
    for (const member of config.members) {
      if (member.role === 'SYSTEM_ADMIN') continue
      config = await api.mockUpdatePayrollMember(period.id, member.userId, {
        policy: member.role === 'ADMIN' ? 'DEPARTMENT_HEAD' : member.role === 'LEADER' ? 'LEADER' : 'PERCENT_50',
        baseSalaryInput: null, included: true, expectedVersion: config.period.version
      })
    }
    const first = await api.mockPreviewPayroll(period.id)
    expect(first.complete).toBe(true)
    expect(first.summary.run).toBeNull()
    expect(first.page.content.every(item => item.id == null && item.runId == null && item.revision == null)).toBe(true)
    await api.mockPreviewPayroll(period.id)
    expect(await api.mockListPayrollRuns(period.id)).toEqual([])
    expect((await api.mockGetPayrollConfiguration(period.id)).period.version).toBe(config.period.version)

    const saved = await api.mockCalculatePayroll(period.id, config.period.version)
    const savedSummary = await api.mockGetPayrollSummary(period.id, saved.id)
    const source = await api.mockListLivePayrollContracts(period.id, 111)
    expect(source.content.length).toBeGreaterThan(0)
    await api.cancelContract(source.content[0].contractId)
    const afterCancellation = await api.mockPreviewPayroll(period.id)
    expect(afterCancellation.summary.dealCount).toBe(first.summary.dealCount - 1)
    expect(afterCancellation.summary.revenue).not.toBe(first.summary.revenue)
    expect((await api.mockGetPayrollSummary(period.id, saved.id)).revenue).toBe(savedSummary.revenue)
    expect(await api.mockListPayrollRuns(period.id)).toHaveLength(1)

    await api.mockLogin('member.team1', 'Demo@12345')
    const own = await api.mockPreviewPayroll(period.id)
    expect(own.page.content.map(item => item.userId)).toEqual([111])
    expect(own.page.content[0].teamRevenue).toBeNull()
    expect(own.page.content[0].departmentRevenueBasis).toBeNull()
    await expect(api.mockListLivePayrollContracts(period.id, 112)).rejects.toThrow('không tồn tại')
    await expect(api.mockCalculatePayroll(period.id, config.period.version)).rejects.toThrow()
    const actor = await api.mockLogin('leader.team1', 'Demo@12345')
    const leader = await api.mockPreviewPayroll(period.id)
    expect(leader.page.content.every(item => item.teamId === actor.teamId || item.userId === actor.id)).toBe(true)
    await api.mockLogout()
  })
})
