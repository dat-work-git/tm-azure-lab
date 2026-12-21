import type { PayrollMember, PayrollPolicy } from '@/types'

export interface PayrollMemberDraft {
  policy: PayrollPolicy | ''
  baseSalaryInput: string
  included: boolean
  note: string
}

export function payrollMemberDraft(member: PayrollMember): PayrollMemberDraft {
  return {
    policy: member.policy ?? '', baseSalaryInput: member.baseSalaryInput ?? '',
    included: member.included, note: member.note ?? ''
  }
}

function comparableMoney(value: string) {
  return value.trim().replace(/^0+(?=\d)/, '').replace(/(\.\d*?)0+$/, '$1').replace(/\.$/, '')
}

export function hasPayrollMemberChanges(member: PayrollMember, draft: PayrollMemberDraft | undefined): boolean {
  if (!draft) return false
  return draft.policy !== (member.policy ?? '') || draft.included !== member.included
    || draft.note.trim() !== (member.note ?? '').trim()
    || (['BASE_PLUS_30', 'BASE_PLUS_25'].includes(draft.policy)
      && comparableMoney(draft.baseSalaryInput) !== comparableMoney(member.baseSalaryInput ?? ''))
}

/** Refresh saved rows while retaining edits to other people during save or synchronization. */
export function mergePayrollDrafts(previous: PayrollMember[], incoming: PayrollMember[],
  drafts: Record<number, PayrollMemberDraft>, savedUserId?: number): Record<number, PayrollMemberDraft> {
  const previousByUser = new Map(previous.map((member) => [member.userId, member]))
  return Object.fromEntries(incoming.map((member) => {
    const old = previousByUser.get(member.userId)
    const keepDraft = member.userId !== savedUserId && old && hasPayrollMemberChanges(old, drafts[member.userId])
    return [member.userId, keepDraft ? { ...drafts[member.userId] } : payrollMemberDraft(member)]
  }))
}
