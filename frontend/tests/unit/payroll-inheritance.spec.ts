import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

describe('automatic payroll periods', () => {
  let api: typeof import('@/mocks/api')

  beforeEach(async () => {
    vi.resetModules()
    vi.useFakeTimers({ toFake: ['Date'] })
    vi.setSystemTime(new Date('2026-11-05T17:00:00Z'))
    api = await import('@/mocks/api')
    await api.mockLogin('admin.demo', 'Demo@12345')
  })

  afterEach(async () => {
    await api.mockLogout()
    vi.useRealTimers()
  })

  it('automatically starts a new period at midnight on the sixth in Vietnam and reuses it on reload', async () => {
    vi.setSystemTime(new Date('2026-11-05T16:59:59Z'))
    const previous = await api.mockEnsureCurrentPayrollPeriod()
    expect(previous.periodStart).toBe('2026-10-06')
    expect(previous.periodEndExclusive).toBe('2026-11-06')

    vi.setSystemTime(new Date('2026-11-05T17:00:00Z'))
    const current = await api.mockEnsureCurrentPayrollPeriod()
    expect(current.periodStart).toBe('2026-11-06')
    expect(current.periodEndExclusive).toBe('2026-12-06')
    expect((await api.mockEnsureCurrentPayrollPeriod()).id).toBe(current.id)
    expect((await api.mockGetCurrentPayrollPeriod()).id).toBe(current.id)
    expect(await api.mockListPayrollPeriods()).toHaveLength(2)
  })

  it('inherits base salary and participation across skipped months and preserves earlier salary snapshots', async () => {
    const previous = await api.mockEnsureCurrentPayrollPeriod()
    let config = await api.mockGetPayrollConfiguration(previous.id)
    config = await api.mockUpdatePayrollMember(previous.id, 111, {
      policy: 'BASE_PLUS_30', baseSalaryInput: '4800000.00', included: true,
      note: 'Mức lương hiện tại', expectedVersion: config.period.version
    })
    const excludedUser = config.members.find((member) => member.role === 'USER' && member.userId !== 111)!
    config = await api.mockUpdatePayrollMember(previous.id, excludedUser.userId, {
      policy: 'PERCENT_45', baseSalaryInput: null, included: false, expectedVersion: config.period.version
    })
    const oldRun = await api.mockCalculatePayroll(previous.id, config.period.version)
    const oldItems = await api.mockListPayrollItems(previous.id, { runId: oldRun.id })

    // No December payroll was opened. January still inherits the nearest earlier policy.
    vi.setSystemTime(new Date('2027-01-06T05:00:00Z'))
    const january = await api.mockEnsureCurrentPayrollPeriod()
    config = await api.mockGetPayrollConfiguration(january.id)
    expect(config.members.find((member) => member.userId === 111)).toMatchObject({
      policy: 'BASE_PLUS_30', baseSalaryInput: '4800000.00', included: true, note: 'Mức lương hiện tại'
    })
    expect(config.members.find((member) => member.userId === excludedUser.userId)).toMatchObject({
      policy: 'PERCENT_45', included: false
    })
    expect(january.currentRunId).toBeNull()

    config = await api.mockUpdatePayrollMember(january.id, 111, {
      policy: 'PERCENT_60', baseSalaryInput: null, included: true, expectedVersion: config.period.version
    })
    // Reloading must not replace this month's change with the older 4.8m salary.
    await api.mockEnsureCurrentPayrollPeriod()
    expect((await api.mockGetPayrollConfiguration(january.id)).members.find((member) => member.userId === 111)?.policy)
      .toBe('PERCENT_60')
    expect((await api.mockGetPayrollConfiguration(previous.id)).members.find((member) => member.userId === 111)?.baseSalaryInput)
      .toBe('4800000.00')
    expect(await api.mockListPayrollItems(previous.id, { runId: oldRun.id })).toEqual(oldItems)

    vi.setSystemTime(new Date('2027-02-06T05:00:00Z'))
    const february = await api.mockEnsureCurrentPayrollPeriod()
    expect((await api.mockGetPayrollConfiguration(february.id)).members.find((member) => member.userId === 111))
      .toMatchObject({ policy: 'PERCENT_60', baseSalaryInput: null, included: true })
  })

  it('rejects initialization by a member or leader', async () => {
    await api.mockLogin('member.team1', 'Demo@12345')
    await expect(api.mockEnsureCurrentPayrollPeriod()).rejects.toThrow('Truy cập bị từ chối')
    await api.mockLogin('leader.team1', 'Demo@12345')
    await expect(api.mockEnsureCurrentPayrollPeriod()).rejects.toThrow('Truy cập bị từ chối')
  })
})
