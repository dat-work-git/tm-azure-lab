import { formatPayrollMoney } from '@/utils/payroll-format'

export function currentRevenueMonth(now = new Date()): string {
  const parts = new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Ho_Chi_Minh', year: 'numeric', month: '2-digit', day: '2-digit' }).formatToParts(now)
  const value = (type: string) => Number(parts.find((part) => part.type === type)!.value)
  const month = `${value('year')}-${String(value('month')).padStart(2, '0')}`
  return value('day') < 6 ? moveRevenueMonth(month, -1) : month
}

export function revenuePeriod(month: string) {
  if (!/^\d{4}-(0[1-9]|1[0-2])$/.test(month) || Number(month.slice(0, 4)) < 1900 || Number(month.slice(0, 4)) > 9998) {
    throw new Error('Vui lòng chọn tháng hợp lệ.')
  }
  const [year, value] = month.split('-').map(Number)
  const next = new Date(Date.UTC(year, value, 6)).toISOString().slice(0, 10)
  return { from: `${month}-06`, to: `${next.slice(0, 7)}-05`, endExclusive: next }
}

export function moveRevenueMonth(month: string, amount: number): string {
  revenuePeriod(month)
  const [year, value] = month.split('-').map(Number)
  return new Date(Date.UTC(year, value - 1 + amount, 6)).toISOString().slice(0, 7)
}

export function formatTeamRevenueMoney(value: string): string {
  return formatPayrollMoney(value.replace(/\.00$/, ''))
}
