import { describe, expect, it } from 'vitest'
import type { ContractPayload } from '@/services/real-api'
import { hasContractFieldErrors, normalizeContractPayload, validateContractPayload } from '@/utils/contract-validation'

const basePayload = (): ContractPayload => ({
  ownerUserId: 5,
  address: '1234',
  closedDate: '2026-12-12',
  cleanDate: '2026-12-31',
  roomPrice: 12341234,
  depositType: 'MONTH',
  deposit: 1,
  contractDuration: 12,
  source: ' Facebook ',
  customerSupport: ' ',
  commission: 1,
  discountAmount: 0
})

describe('contract validation', () => {
  it('rejects a month deposit outside the backend range', () => {
    const errors = validateContractPayload({ ...basePayload(), deposit: 1123 })

    expect(errors.deposit).toContain('1 tháng hoặc 1,5 tháng')
    expect(hasContractFieldErrors(errors)).toBe(true)
  })

  it('does not allow selecting a new money deposit', () => {
    const errors = validateContractPayload({ ...basePayload(), depositType: 'MONEY', deposit: 1123 })

    expect(errors).toHaveProperty('deposit')
  })

  it.each([1, 1.5])('allows the supported %s month deposit', (deposit) => {
    expect(validateContractPayload({ ...basePayload(), deposit })).toEqual({})
  })

  it('accepts a positive discount amount with two decimal places', () => {
    expect(validateContractPayload({ ...basePayload(), discountAmount: 1000000 })).toEqual({})
  })

  it.each([-1, 0.001, Number.NaN, Number.POSITIVE_INFINITY])('rejects an invalid discount amount of %s', (discountAmount) => {
    expect(validateContractPayload({ ...basePayload(), discountAmount })).toHaveProperty('discountAmount')
  })

  it.each([0, 2, 12, -1, 1.25])('rejects an unsupported new deposit of %s', (deposit) => {
    expect(validateContractPayload({ ...basePayload(), deposit })).toHaveProperty('deposit')
  })

  it('preserves a legacy deposit and allows its discount to be edited', () => {
    const legacy = { ...basePayload(), depositType: 'MONEY' as const, deposit: 5000000, discountAmount: 1234 }
    expect(validateContractPayload({ ...legacy, address: 'New address' }, legacy)).toEqual({})
    expect(validateContractPayload({ ...legacy, deposit: 4000000 }, legacy)).toHaveProperty('deposit')
    expect(validateContractPayload({ ...legacy, discountAmount: 0 }, legacy)).toEqual({})
    expect(validateContractPayload({ ...legacy, discountAmount: 2000 }, legacy)).toEqual({})
    expect(validateContractPayload({ ...legacy, depositType: 'MONTH', deposit: 1.5 }, legacy)).toEqual({})
  })

  it('trims required and optional text before sending', () => {
    const normalized = normalizeContractPayload(basePayload())

    expect(normalized.address).toBe('1234')
    expect(normalized.source).toBe('Facebook')
    expect(normalized.customerSupport).toBeUndefined()
  })
})
