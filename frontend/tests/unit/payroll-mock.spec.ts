import { describe, expect, it } from 'vitest'
import {
  mockCalculatePayroll,
  mockCreatePayrollPeriod,
  mockGetPayrollConfiguration,
  mockListPayrollContracts,
  mockListPayrollItems,
  mockLogin,
  mockLogout,
  mockUpdatePayrollMember
} from '@/mocks/api'

describe('mock payroll', () => {
  it('calculates a period and keeps source contracts scoped to the selected employee', async () => {
    await mockLogin('admin.demo', 'Demo@12345')
    const period = await mockCreatePayrollPeriod('2026-09-06')
    let configuration = await mockGetPayrollConfiguration(period.id)

    for (const member of configuration.members) {
      if (member.role === 'SYSTEM_ADMIN') continue
      const policy = member.role === 'ADMIN' ? 'DEPARTMENT_HEAD'
        : member.role === 'LEADER' ? 'LEADER' : 'PERCENT_50'
      configuration = await mockUpdatePayrollMember(period.id, member.userId, {
        policy,
        baseSalaryInput: null,
        included: true,
        expectedVersion: configuration.period.version
      })
    }

    const run = await mockCalculatePayroll(period.id, configuration.period.version)
    const headItem = (await mockListPayrollItems(period.id, { runId: run.id, size: 100 })).content
      .find((item) => item.userId === 2)
    expect(headItem?.departmentRevenueBasis).toBe('26872000.00')
    expect(headItem?.totalSalary).toBe('2400000.00')

    const memberItem = (await mockListPayrollItems(period.id, { runId: run.id, size: 100 })).content
      .find((item) => item.userId === 111)
    expect(memberItem).toBeDefined()
    const source = await mockListPayrollContracts(memberItem!.id, 0, 100)
    expect(source.content).toHaveLength(2)
    expect(source.content.every((contract) => contract.ownerUserId === 111)).toBe(true)

    const otherPeriod = await mockCreatePayrollPeriod('2026-10-06')
    await expect(mockListPayrollItems(otherPeriod.id, { runId: run.id })).rejects.toThrow('không thuộc kỳ')

    await mockLogin('member.team1', 'Demo@12345')
    const memberView = (await mockListPayrollItems(period.id, { runId: run.id, size: 100 })).content
    expect(memberView.map((item) => item.userId)).toEqual([111])
    expect(memberView[0].teamRevenue).toBeNull()
    expect(memberView[0].departmentRevenueBasis).toBeNull()
    await mockLogout()
  })
})
