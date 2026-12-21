export function formatDateOnly(date: Date): string {
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

export function parseDateOnly(value: string): Date {
  const [year, month, day] = value.split('-').map(Number)
  return new Date(year, month - 1, day)
}

export function addDays(date: Date, amount: number): Date {
  const result = new Date(date)
  result.setDate(result.getDate() + amount)
  return result
}

export function startOfWeekMonday(date: Date): Date {
  const result = new Date(date)
  const day = result.getDay() || 7
  result.setDate(result.getDate() - day + 1)
  result.setHours(0, 0, 0, 0)
  return result
}

export function weekRange(date: Date): { from: string; to: string; weekStart: string } {
  const start = startOfWeekMonday(date)
  return {
    weekStart: formatDateOnly(start),
    from: formatDateOnly(start),
    to: formatDateOnly(addDays(start, 6))
  }
}

export function formatDateLabel(value: string): string {
  return new Intl.DateTimeFormat('vi-VN', { weekday: 'long', day: '2-digit', month: '2-digit', year: 'numeric' }).format(parseDateOnly(value))
}
