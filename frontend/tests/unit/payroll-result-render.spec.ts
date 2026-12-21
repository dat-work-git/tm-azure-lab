import { describe, expect, it } from 'vitest'
import { readFileSync } from 'node:fs'
import { createSSRApp } from 'vue'
import { renderToString } from 'vue/server-renderer'
import { formatPayrollMoney, formatPayrollPercent } from '@/utils/payroll-format'

const lines = readFileSync(new URL('../../src/pages/PayrollPage.vue', import.meta.url), 'utf8').split('\n')
const first = lines.findIndex(line => line.includes('<div v-if="visibleItems.length"'))
const last = lines.findIndex((line, index) => index > first && line.includes('Không có phiếu lương trong phạm vi tài khoản.'))
const template = '<section>' + lines.slice(first, last + 1).join('\n') + '</section>'

async function renderResult(hasItem: boolean) {
  const item = { id: null, userId: 3, fullName: 'Live salary fixture', teamName: 'Team 1', policy: 'PERCENT_50',
    personalDealCount: 1, personalRevenue: '1000000.00', personalCommissionRate: '0.50',
    personalCommissionAmount: '500000.00', totalSalary: '500000.00', baseSalaryReduction: '0.00' }
  return renderToString(createSSRApp({ template,
    data: () => ({ visibleItems: hasItem ? [item] : [], itemPage: { page: 0, totalPages: 1, totalElements: hasItem ? 1 : 0 }, busy: false }),
    methods: { formatPayrollMoney, formatPayrollPercent, policyName: (value: string) => value, inspectItem() {}, loadItemPage() {} }
  }))
}

describe('payroll result rendering', () => {
  it('a single page with payslips does not show an empty message', async () => {
    const html = await renderResult(true)
    expect(html).toContain('Live salary fixture')
    expect(html).toContain('50%')
    expect(html).not.toContain('Không có phiếu lương trong phạm vi tài khoản.')
  })
  it('an empty result still shows its empty message', async () => {
    expect(await renderResult(false)).toContain('Không có phiếu lương trong phạm vi tài khoản.')
  })
})
