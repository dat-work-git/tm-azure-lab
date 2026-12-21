import { describe, expect, it } from 'vitest'
import { formatPayrollMoney, formatPayrollPercent, formatContractCommission } from '@/utils/payroll-format'

describe('payroll formatting', () => {
  it('formats decimal strings without numeric conversion', () => {
    expect(formatPayrollMoney('1234567.50')).toBe('1.234.567,50 ₫')
    expect(formatPayrollMoney('0.00')).toBe('0,00 ₫')
    expect(formatPayrollMoney(null)).toBe('—')
  })

  it('uses the confirmed payroll percentage labels', () => {
    expect(formatPayrollPercent('0.09600')).toBe('9,6%')
    expect(formatPayrollPercent('0.12000')).toBe('12%')
    expect(formatPayrollPercent('0.55000')).toBe('55%')
    expect(formatPayrollPercent('0.55')).toBe('55%')
    expect(formatPayrollPercent('0.50')).toBe('50%')
    expect(formatPayrollPercent('0')).toBe('0%')
    expect(formatPayrollPercent('no-rate')).toBe('—')
    expect(formatContractCommission('10.00')).toBe('10%')
    expect(formatContractCommission('9.6')).toBe('9,6%')
  })
})
