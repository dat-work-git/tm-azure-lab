export function formatPayrollMoney(value: string | null | undefined): string {
  if (value == null || value.trim() === '') return '—'
  const normalized = value.trim()
  const negative = normalized.startsWith('-')
  const unsigned = negative ? normalized.slice(1) : normalized
  const [whole = '0', fraction] = unsigned.split('.')
  const grouped = whole.replace(/\B(?=(\d{3})+(?!\d))/g, '.')
  return `${negative ? '-' : ''}${grouped}${fraction == null ? '' : `,${fraction}`} ₫`
}

export function formatPayrollPercent(value: string | null | undefined): string {
  if (value == null) return '—'
  const rate = Number(value)
  return Number.isFinite(rate) ? `${new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 3 }).format(rate * 100)}%` : '—'
}

// Contract commission is already a percentage (10), unlike salary rates (0.55).
export function formatContractCommission(value: string | null | undefined): string {
  if (value == null || !Number.isFinite(Number(value))) return '—'
  return `${new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 2 }).format(Number(value))}%`
}
