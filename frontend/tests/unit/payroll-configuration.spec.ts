import { describe, expect, it } from 'vitest'
import type { PayrollMember } from '@/types'
import { hasPayrollMemberChanges, mergePayrollDrafts, payrollMemberDraft } from '@/utils/payroll-configuration'

const member = (userId: number, changes: Partial<PayrollMember> = {}): PayrollMember => ({
  id: userId, userId, username: `member${userId}`, fullName: `Member ${userId}`, role: 'USER',
  teamId: 1, teamName: 'Team 1', policy: 'PERCENT_50', baseSalaryInput: null, included: true, note: null,
  ...changes
})

describe('payroll configuration drafts', () => {
  it('detects policy and participation changes without mistaking money formatting for a salary change', () => {
    const employee = member(1, { policy: 'BASE_PLUS_30', baseSalaryInput: '4800000.00' })
    const draft = payrollMemberDraft(employee)
    expect(hasPayrollMemberChanges(employee, draft)).toBe(false)
    expect(hasPayrollMemberChanges(employee, { ...draft, baseSalaryInput: '04800000.0' })).toBe(false)
    expect(hasPayrollMemberChanges(employee, { ...draft, baseSalaryInput: '6000000' })).toBe(true)
    expect(hasPayrollMemberChanges(employee, { ...draft, policy: 'PERCENT_60' })).toBe(true)
    expect(hasPayrollMemberChanges(employee, { ...draft, included: false })).toBe(true)
  })

  it('saving one employee retains unsaved edits to another employee', () => {
    const first = member(1)
    const second = member(2)
    const drafts = {
      1: { ...payrollMemberDraft(first), policy: 'PERCENT_60' as const },
      2: { ...payrollMemberDraft(second), policy: 'BASE_PLUS_30' as const, baseSalaryInput: '5000000' }
    }
    const updatedFirst = member(1, { policy: 'PERCENT_60' })

    const merged = mergePayrollDrafts([first, second], [updatedFirst, second], drafts, 1)

    expect(hasPayrollMemberChanges(updatedFirst, merged[1])).toBe(false)
    expect(merged[2]).toEqual(drafts[2])
    expect(hasPayrollMemberChanges(second, merged[2])).toBe(true)
  })

  it('synchronizing new employees preserves edits and initializes the added employee', () => {
    const existing = member(1)
    const drafts = { 1: { ...payrollMemberDraft(existing), included: false } }
    const newcomer = member(2, { policy: null, included: false })

    const merged = mergePayrollDrafts([existing], [existing, newcomer], drafts)

    expect(merged[1].included).toBe(false)
    expect(merged[2]).toEqual({ policy: '', baseSalaryInput: '', included: false, note: '' })
  })

  it('refreshes untouched rows from the server and copies retained drafts independently', () => {
    const first = member(1)
    const second = member(2)
    const drafts = { 1: payrollMemberDraft(first), 2: { ...payrollMemberDraft(second), included: false } }
    const merged = mergePayrollDrafts([first, second], [member(1, { policy: 'PERCENT_45' }), second], drafts)

    expect(merged[1].policy).toBe('PERCENT_45')
    merged[2].policy = 'PERCENT_60'
    expect(drafts[2].policy).toBe('PERCENT_50')
  })
})
