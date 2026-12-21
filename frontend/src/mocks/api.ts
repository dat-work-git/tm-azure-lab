import type { Contract, ContractOwnerOptionPage, DailyReport, DailyReportCurrent, DailyReportOverview, DailyReportPayload, DailyReportSubmission, DashboardData, NotificationItem, NotificationPreference, Schedule, ScheduleRegistrationWindow, ScheduleTeamsOverview, Team, User, UserManagementPayload, PayrollCurrentPeriod, PayrollPeriod, PayrollConfiguration, PayrollItem, PayrollMember, PayrollPolicy, PayrollRun, PayrollSummary, PayrollSourceStatus } from '@/types'
import type { PayrollContractSource } from '@/types'
import type { PayrollPreview } from '@/types'
import { mockContracts, mockPasswords, mockSchedules, mockShifts, mockTeams, mockUsers } from './data'
import type { AuditLog } from '@/types'
import { validateContractPayload } from '@/utils/contract-validation'
import { canOwnContract } from '@/utils/contract-owner-options'
import { revenuePeriod } from '@/utils/revenue-period'
import type { TeamRevenueSummary, TeamRevenueDetails } from '@/types'

let currentUserId: number | null = null
let mockReports: DailyReport[] = createMockDailyReports()
const mockNotifications = new Map<number, NotificationItem[]>()
const mockPushEnabled = new Map<number, boolean>()

const wait = (ms = 180) => new Promise((resolve) => setTimeout(resolve, ms))
function mockVietnamNow() {
  const parts = new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Ho_Chi_Minh', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hourCycle: 'h23' }).formatToParts(new Date())
  const get = (type: string) => parts.find((part) => part.type === type)?.value ?? '00'
  return { date: `${get('year')}-${get('month')}-${get('day')}`, hour: Number(get('hour')), minute: Number(get('minute')) }
}
function mockScheduleWindow(weekStart?: string): ScheduleRegistrationWindow {
  const now = mockVietnamNow()
  const today = new Date(`${now.date}T12:00:00Z`)
  const day = today.getUTCDay()
  const mondayOffset = (day + 6) % 7
  const targetDate = new Date(today)
  if (!weekStart && day === 0) targetDate.setUTCDate(targetDate.getUTCDate() + 1)
  else if (!weekStart) targetDate.setUTCDate(targetDate.getUTCDate() - mondayOffset)
  const target = weekStart ?? targetDate.toISOString().slice(0, 10)
  const start = new Date(`${target}T12:00:00Z`)
  const startDay = start.getUTCDay()
  const validWeek = startDay === 1
  const previous = new Date(start)
  previous.setUTCDate(previous.getUTCDate() - 1)
  const previousIso = previous.toISOString().slice(0, 10)
  const open = validWeek && ((day === 0 && now.date === previousIso)
    || (day === 1 && now.date === target && (now.hour < 12 || now.hour === 12 && now.minute === 0)))
  return { weekStart: target, opensAt: validWeek ? `${previousIso}T00:00:00` : null,
    closesAt: validWeek ? `${target}T12:00:00` : null, open }
}
const hasDepartmentAccess = (role: string | null | undefined) => ['ADMIN', 'DIRECTOR', 'SYSTEM_ADMIN'].includes(role ?? '')
function canManageMockTarget(actor: User, target: User, selfUpdate = false): boolean {
  if (target.role === 'SYSTEM_ADMIN' && actor.role !== 'SYSTEM_ADMIN') return false
  if (target.role === 'DIRECTOR' && actor.role !== 'SYSTEM_ADMIN') return false
  if (target.role === 'ADMIN' && actor.role === 'ADMIN' && !selfUpdate) return false
  return true
}

export async function mockLogin(username: string, password: string): Promise<User> {
  await wait()
  const user = mockUsers.find((item) => item.username === username)
  if (!user || mockPasswords[username] !== password) throw new Error('Tên đăng nhập hoặc mật khẩu không đúng')
  currentUserId = user.id
  if (['LEADER', 'USER'].includes(user.role) && user.teamId != null
    && !mockReports.some((report) => report.userId === user.id && report.reportDate === currentReportDate())
    && !mockNotifications.has(user.id)) {
    mockNotifications.set(user.id, [{ id: 99000 + user.id, type: 'DAILY_REPORT_REMINDER', title: 'Chưa gửi báo cáo ngày',
      body: `Bạn chưa gửi báo cáo ngày ${currentReportDate()}. Hãy hoàn tất trước 06:00.`, targetPath: '/daily-reports',
      referenceDate: currentReportDate(), read: false, resolved: false, createdAt: new Date().toISOString(), readAt: null }])
  }
  return user
}

export async function mockLogout(): Promise<void> {
  await wait(80)
  currentUserId = null
}

export async function mockChangeMyPassword(currentPassword: string, newPassword: string): Promise<void> {
  await wait(100)
  const user = mockUsers.find((item) => item.id === currentUserId)
  if (!user || mockPasswords[user.username] !== currentPassword) throw new Error('Mật khẩu hiện tại không đúng')
  mockPasswords[user.username] = newPassword
}

export async function mockMe(): Promise<User | null> {
  await wait(100)
  return mockUsers.find((item) => item.id === currentUserId) ?? null
}

export async function getDashboard(_period: 'week' | 'month' = 'week'): Promise<DashboardData> {
  await wait()
  const current = mockUsers.find((item) => item.id === currentUserId) ?? mockUsers[1]
  const isScoped = current.role === 'LEADER' || current.role === 'USER'
  const teamId = isScoped ? current.teamId : null
  const visibleContracts = mockContracts.filter((contract) => !teamId || contract.teamId === teamId)
  const visibleUsers = mockUsers.filter((user) => !teamId || user.teamId === teamId)
  const activeContracts = visibleContracts.filter((contract) => contract.status === 'ACTIVE')
  const periodFrom = _period === 'month' ? '2026-09-01' : '2026-09-14'
  const periodTo = _period === 'month' ? '2026-09-30' : '2026-09-20'
  const periodContracts = activeContracts.filter((contract) => Boolean(contract.closedDate && contract.closedDate >= periodFrom && contract.closedDate <= periodTo))
  const periodRevenue = periodContracts.reduce((sum, contract) => sum + contract.revenue, 0)
  const shifts = mockShifts.map((shift) => {
    const scheduledUsers = visibleUsers.filter((user) => mockSchedules.some((schedule) => schedule.userId === user.id && schedule.entries.some((entry) => entry.shiftDefinitionId === shift.id && entry.workDate === '2026-09-17' && !entry.off)))
    return { shift, scheduled: scheduledUsers.length, total: visibleUsers.filter((user) => ['LEADER', 'USER', 'ADMIN'].includes(user.role)).length, members: scheduledUsers }
  })
  const trendValues = [45, 68, 57, 79, 84, 112, 96]
  const trend = _period === 'month'
    ? Array.from({ length: 30 }, (_, index) => ({ label: `${index + 1}/09`, value: teamId ? Math.round(trendValues[index % trendValues.length] * 0.45) : trendValues[index % trendValues.length] }))
    : trendValues.map((value, index) => ({ label: `${14 + index}/09`, value: teamId ? Math.round(value * 0.45) : value }))
  return {
    periodLabel: _period === 'month' ? '01/09 – 30/09/2026' : '14/09 – 20/09/2026',
    revenue: periodRevenue,
    revenueChange: 12,
    contractsInPeriod: periodContracts.length,
    activeContracts: activeContracts.length,
    contractsChange: 28,
    staffScheduled: shifts.reduce((sum, item) => sum + item.scheduled, 0),
    staffTotal: Math.max(visibleUsers.filter((user) => ['LEADER', 'USER', 'ADMIN'].includes(user.role)).length * 2, 1),
    trend: trend.map((item) => ({ ...item, value: item.value * 1_000_000 })),
    todayShifts: shifts,
    teamPerformance: mockTeams.map((team) => {
      const teamContracts = periodContracts.filter((contract) => contract.teamId === team.id)
      const teamUsers = mockUsers.filter((user) => user.teamId === team.id && ['LEADER', 'USER', 'ADMIN'].includes(user.role))
      const leader = teamUsers.find((user) => user.id === team.leaderUserId) ?? null
      const scheduled = teamUsers.filter((user) => mockSchedules.some((schedule) => schedule.userId === user.id && schedule.entries.length > 0)).length
      return { team, leader, revenue: teamContracts.reduce((sum, contract) => sum + contract.revenue, 0), contracts: teamContracts.length, scheduled, total: teamUsers.length }
    }).filter((item) => !teamId || item.team.id === teamId)
  }
}

export async function listContracts(options: { status?: string; teamId?: number | null; ownerUserId?: number; keyword?: string; from?: string; to?: string } = {}): Promise<Contract[]> {
  await wait()
  const current = mockUsers.find((item) => item.id === currentUserId)
  if (!current) return []
  const scoped = current.role === 'USER'
    ? mockContracts.filter((contract) => contract.ownerUserId === current.id)
    : current.role === 'LEADER'
      ? mockContracts.filter((contract) => contract.teamId === current.teamId)
      : [...mockContracts]
  const keyword = options.keyword?.trim().toLowerCase()
  return scoped.filter((contract) => {
    const matchesStatus = !options.status || options.status === 'ALL' || contract.status === options.status
    const matchesTeam = options.teamId == null || contract.teamId === options.teamId
    const matchesOwner = options.ownerUserId == null || contract.ownerUserId === options.ownerUserId
    const haystack = `${contract.address} ${contract.source ?? ''} ${contract.customerSupport ?? ''}`.toLowerCase()
    return matchesStatus && matchesTeam && matchesOwner && (!keyword || haystack.includes(keyword))
      && (!options.from || Boolean(contract.closedDate && contract.closedDate >= options.from))
      && (!options.to || Boolean(contract.closedDate && contract.closedDate <= options.to))
  }).map((contract) => ({ ...contract, commissionCollected: contract.commissionCollected ?? false, note: contract.note ?? null, version: contract.version ?? 0 }))
}

function teamRevenueSource(start: string, teamId?: number) {
  if (!hasDepartmentAccess(currentUser().role)) throw new Error('Không có quyền xem doanh thu toàn phòng')
  if (!start.endsWith('-06')) throw new Error('Kỳ doanh thu phải bắt đầu ngày 6')
  const range = revenuePeriod(start.slice(0, 7))
  return mockContracts.filter(contract => contract.status === 'ACTIVE' && contract.closedDate
    && contract.closedDate >= range.from && contract.closedDate <= range.to && (teamId == null || contract.teamId === teamId))
}

export async function getTeamRevenue(start: string): Promise<TeamRevenueSummary> {
  await wait(60)
  const source = teamRevenueSource(start)
  const sum = (contracts: Contract[]) => contracts.reduce((amount, contract) => amount + cents(contract.revenue), 0n)
  const teams = mockTeams.map(team => {
    const contracts = source.filter(contract => contract.teamId === team.id)
    const leader = mockUsers.find(user => user.id === team.leaderUserId && user.status === 'ACTIVE') ?? null
    return { teamId: team.id, teamName: team.name, teamStatus: team.status, leader, contractCount: contracts.length, revenue: moneyText(sum(contracts)) }
  }).sort((a, b) => cents(a.revenue) === cents(b.revenue) ? a.teamName.localeCompare(b.teamName) : cents(a.revenue) > cents(b.revenue) ? -1 : 1)
  return { periodStart: start, periodEndExclusive: revenuePeriod(start.slice(0, 7)).endExclusive,
    totalContracts: teams.reduce((count, team) => count + team.contractCount, 0),
    totalRevenue: moneyText(teams.reduce((amount, team) => amount + cents(team.revenue), 0n)), teams }
}

export async function getTeamRevenueDetails(teamId: number, start: string): Promise<TeamRevenueDetails> {
  const summary = await getTeamRevenue(start)
  const team = summary.teams.find(team => team.teamId === teamId)
  if (!team) throw new Error('Team không tồn tại')
  const source = teamRevenueSource(start, teamId)
  const visible = mockUsers.filter(user => user.teamId === teamId && user.status === 'ACTIVE' && ['USER', 'LEADER', 'ADMIN'].includes(user.role)
    || source.some(contract => contract.ownerUserId === user.id))
  return { periodStart: start, periodEndExclusive: summary.periodEndExclusive, team, members: visible.map(user => {
    const contracts = source.filter(contract => contract.ownerUserId === user.id)
    return { userId: user.id, fullName: user.fullName, contractCount: contracts.length,
      revenue: moneyText(contracts.reduce((amount, contract) => amount + cents(contract.revenue), 0n)) }
  }) }
}

type ContractPayload = {
  ownerUserId?: number
  address: string
  closedDate?: string | null
  cleanDate?: string | null
  roomPrice: number
  depositType: 'MONTH' | 'MONEY'
  deposit: number
  contractDuration: number
  source?: string
  customerSupport?: string
  note?: string | null
  commission: number
  discountAmount: number
}

function currentUser() {
  const user = mockUsers.find((item) => item.id === currentUserId)
  if (!user) throw new Error('Chưa đăng nhập')
  return user
}

function businessDate(): string {
  const parts = new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Ho_Chi_Minh', year: 'numeric', month: '2-digit', day: '2-digit' }).formatToParts(new Date())
  const value = Object.fromEntries(parts.map((part) => [part.type, part.value]))
  return `${value.year}-${value.month}-${value.day}`
}

function addCalendarDays(date: string, amount: number): string {
  const shifted = new Date(`${date}T12:00:00Z`)
  shifted.setUTCDate(shifted.getUTCDate() + amount)
  return shifted.toISOString().slice(0, 10)
}

function currentReportDate(): string {
  const parts = new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Ho_Chi_Minh', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', hourCycle: 'h23' }).formatToParts(new Date())
  const value = Object.fromEntries(parts.map((part) => [part.type, part.value]))
  const today = `${value.year}-${value.month}-${value.day}`
  return Number(value.hour) < 6 ? addCalendarDays(today, -1) : today
}

function createMockDailyReports(): DailyReport[] {
  return mockUsers.filter((user) => ['LEADER', 'USER'].includes(user.role) && user.teamId && user.id % 2 === 1)
    .flatMap((user, index) => Array.from({ length: 7 }, (_, dayOffset) => {
      const reportDate = addCalendarDays(currentReportDate(), -dayOffset)
      const submittedAt = new Date(`${reportDate}T20:15:00+07:00`).toISOString()
      return {
        id: 90000 + user.id * 10 + dayOffset,
        userId: user.id,
        userFullName: user.fullName,
        username: user.username,
        teamId: user.teamId as number,
        teamName: mockTeams.find((team) => team.id === user.teamId)?.name ?? 'Team',
        reportDate,
        spamCount: 4 + index + dayOffset % 3,
        spamCommentCount: 2 + (index + dayOffset) % 3,
        postCount: 3 + (index + dayOffset) % 4,
        interactionCount: 18 + index * 2 + dayOffset,
        appointmentCount: 2 + (index + dayOffset) % 2,
        closedCount: (index + dayOffset) % 3,
        version: 0,
        createdAt: submittedAt,
        updatedAt: submittedAt
      }
    }))
}

function isMockReportWindowOpen(date: string): boolean {
  const parts = new Intl.DateTimeFormat('en-GB', { timeZone: 'Asia/Ho_Chi_Minh', hour: '2-digit', minute: '2-digit', hourCycle: 'h23' }).formatToParts(new Date())
  const value = Object.fromEntries(parts.map((part) => [part.type, part.value]))
  const minutes = Number(value.hour) * 60 + Number(value.minute)
  const activeDate = currentReportDate()
  return date === activeDate && (minutes >= 18 * 60 || minutes < 360)
}

export async function getMyDailyReport(): Promise<DailyReportCurrent> {
  await wait(100)
  const actor = currentUser()
  if (!['LEADER', 'USER'].includes(actor.role) || actor.teamId == null) throw new Error('Tài khoản không thuộc diện gửi báo cáo ngày')
  const now = new Date()
  const vn = new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Ho_Chi_Minh', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hourCycle: 'h23' }).formatToParts(now)
  const value = Object.fromEntries(vn.map((part) => [part.type, part.value]))
  const minutes = Number(value.hour) * 60 + Number(value.minute)
  const today = `${value.year}-${value.month}-${value.day}`
  const date = minutes < 360 ? addCalendarDays(today, -1) : today
  const open = new Date(`${date}T18:00:00+07:00`).toISOString()
  const close = new Date(`${addCalendarDays(date, 1)}T06:00:00+07:00`).toISOString()
  return { reportDate: date, serverNow: now.toISOString(), opensAt: open, closesAt: close, canEdit: isMockReportWindowOpen(date), report: mockReports.find((item) => item.userId === actor.id && item.reportDate === date) ?? null }
}

export async function saveMyDailyReport(payload: DailyReportPayload): Promise<DailyReport> {
  await wait(120)
  const actor = currentUser()
  const current = await getMyDailyReport()
  if (!current.canEdit) throw new Error('Đã hết thời gian gửi hoặc chỉnh sửa báo cáo ngày')
  if (Object.values(payload).some((value) => value != null && (!Number.isInteger(value) || value < 0))) throw new Error('Mỗi chỉ số phải là số nguyên không âm')
  const existing = current.report
  if (existing && existing.version !== payload.expectedVersion) throw new Error('Dữ liệu đã thay đổi. Vui lòng tải lại trước khi lưu')
  if (!existing && payload.expectedVersion != null) throw new Error('Dữ liệu đã thay đổi. Vui lòng tải lại trước khi lưu')
  const timestamp = new Date().toISOString()
  const report: DailyReport = {
    id: existing?.id ?? Math.max(0, ...mockReports.map((item) => item.id)) + 1,
    userId: actor.id,
    userFullName: actor.fullName,
    username: actor.username,
    teamId: actor.teamId as number,
    teamName: mockTeams.find((team) => team.id === actor.teamId)?.name ?? '',
    reportDate: current.reportDate,
    spamCount: payload.spamCount,
    spamCommentCount: payload.spamCommentCount,
    postCount: payload.postCount,
    interactionCount: payload.interactionCount,
    appointmentCount: payload.appointmentCount,
    closedCount: payload.closedCount,
    version: (existing?.version ?? -1) + 1,
    createdAt: existing?.createdAt ?? timestamp,
    updatedAt: timestamp
  }
  if (existing) mockReports.splice(mockReports.indexOf(existing), 1, report)
  else mockReports.push(report)
  for (const notification of mockNotifications.get(actor.id) ?? []) {
    if (notification.type === 'DAILY_REPORT_REMINDER' && notification.referenceDate === report.reportDate) {
      notification.resolved = true
      notification.read = true
      notification.readAt = timestamp
    }
  }
  return report
}

export async function listDailyReports(options: { from?: string; to?: string; teamId?: number | null; userId?: number; page?: number; size?: number } = {}) {
  await wait(100)
  const actor = currentUser()
  if (actor.role === 'USER' && ((options.teamId != null && options.teamId !== actor.teamId) || (options.userId != null && options.userId !== actor.id))) throw new Error('Truy cập bị từ chối')
  if (actor.role === 'LEADER' && options.teamId != null && options.teamId !== actor.teamId) throw new Error('Truy cập bị từ chối')
  const visible = actor.role === 'USER' ? mockReports.filter((item) => item.userId === actor.id)
    : actor.role === 'LEADER' ? mockReports.filter((item) => item.teamId === actor.teamId) : [...mockReports]
  const filtered = visible.filter((item) => (!options.from || item.reportDate >= options.from)
    && (!options.to || item.reportDate <= options.to)
    && (options.teamId == null || item.teamId === options.teamId)
    && (options.userId == null || item.userId === options.userId))
    .sort((a, b) => b.reportDate.localeCompare(a.reportDate) || b.id - a.id)
  const page = Math.max(options.page ?? 0, 0)
  const size = Math.min(Math.max(options.size ?? 20, 1), 100)
  return { content: filtered.slice(page * size, (page + 1) * size), page, size, totalElements: filtered.length, totalPages: Math.ceil(filtered.length / size), first: page === 0, last: (page + 1) * size >= filtered.length }
}

export async function getDailyReportOverview(teamId?: number | null): Promise<DailyReportOverview> {
  await wait(100)
  const actor = currentUser()
  if (actor.role === 'USER') throw new Error('Truy cập bị từ chối')
  const scopedTeamId = actor.role === 'LEADER' ? actor.teamId : teamId ?? null
  const eligible = mockUsers.filter((user) => ['LEADER', 'USER'].includes(user.role) && user.status === 'ACTIVE' && (scopedTeamId == null || user.teamId === scopedTeamId))
  const date = currentReportDate()
  const reports = mockReports.filter((report) => report.reportDate === date && eligible.some((user) => user.id === report.userId))
  return { reportDate: date, teamId: scopedTeamId, eligibleCount: eligible.length, submittedCount: reports.length, missingCount: eligible.length - reports.length,
    spamCount: reports.reduce((sum, report) => sum + report.spamCount, 0), spamCommentCount: reports.reduce((sum, report) => sum + report.spamCommentCount, 0),
    postCount: reports.reduce((sum, report) => sum + report.postCount, 0), interactionCount: reports.reduce((sum, report) => sum + report.interactionCount, 0),
    appointmentCount: reports.reduce((sum, report) => sum + report.appointmentCount, 0), closedCount: reports.reduce((sum, report) => sum + report.closedCount, 0) }
}

export async function listDailyReportSubmissions(teamId?: number | null, page = 0, size = 100) {
  await wait(80)
  const actor = currentUser()
  if (actor.role === 'USER') throw new Error('Truy cập bị từ chối')
  const scopedTeamId = actor.role === 'LEADER' ? actor.teamId : teamId ?? null
  const date = currentReportDate()
  const users = mockUsers.filter((user) => ['LEADER', 'USER'].includes(user.role) && user.status === 'ACTIVE' && (scopedTeamId == null || user.teamId === scopedTeamId))
  const from = Math.max(page, 0) * size
  const content: DailyReportSubmission[] = users.slice(from, from + size).map((user) => {
    const report = mockReports.find((item) => item.userId === user.id && item.reportDate === date)
    return { userId: user.id, fullName: user.fullName, username: user.username, teamId: user.teamId as number, teamName: mockTeams.find((team) => team.id === user.teamId)?.name ?? '', submitted: Boolean(report), submittedAt: report?.createdAt ?? null, reportId: report?.id ?? null }
  })
  return { content, page: Math.max(page, 0), size, totalElements: users.length, totalPages: Math.ceil(users.length / size), first: page === 0, last: (page + 1) * size >= users.length }
}

export async function exportDailyReports(options: { from: string; to: string; teamId?: number | null; userId?: number }): Promise<Blob> {
  const response = await listDailyReports({ ...options, page: 0, size: 100 })
  const lines = ['Ngày,Nhân viên,Team,Spam,Spam comment,Bài đăng,Tương tác,Lịch hẹn,Chốt', ...response.content.map((item) => [item.reportDate, item.userFullName, item.teamName, item.spamCount, item.spamCommentCount, item.postCount, item.interactionCount, item.appointmentCount, item.closedCount].join(','))]
  return new Blob([lines.join('\n')], { type: 'text/csv;charset=utf-8' })
}

export async function listNotifications(page = 0, size = 20) {
  await wait(60)
  const notifications = mockNotifications.get(currentUser().id) ?? []
  return { content: notifications.slice(page * size, (page + 1) * size), page, size, totalElements: notifications.length, totalPages: Math.ceil(notifications.length / size), first: page === 0, last: (page + 1) * size >= notifications.length }
}
export async function getNotificationUnreadCount(): Promise<number> { return (mockNotifications.get(currentUser().id) ?? []).filter((item) => !item.read && !item.resolved).length }
export async function markNotificationRead(id: number): Promise<NotificationItem> {
  const item = (mockNotifications.get(currentUser().id) ?? []).find((notification) => notification.id === id)
  if (!item) throw new Error('Thông báo không tồn tại')
  item.read = true; item.readAt = new Date().toISOString(); return item
}
export async function getNotificationPreference(): Promise<NotificationPreference> { const user = currentUser(); const userEnabled = mockPushEnabled.get(user.id) ?? true; return { globalEnabled: true, userEnabled, effectiveEnabled: userEnabled } }
export async function setNotificationPreference(enabled: boolean): Promise<NotificationPreference> { mockPushEnabled.set(currentUser().id, enabled); return getNotificationPreference() }
export async function registerNotificationDevice(_token: string, _deviceLabel?: string): Promise<void> { await wait(50) }
export async function unregisterNotificationDevice(_token: string): Promise<void> { await wait(50) }

export async function createContract(payload: ContractPayload): Promise<Contract> {
  await wait(100)
  const actor = currentUser()
  const ownerUserId = actor.role === 'USER' ? actor.id : payload.ownerUserId ?? actor.id
  const owner = mockUsers.find((item) => item.id === ownerUserId)
  const ownerTeam = owner?.teamId == null ? null : mockTeams.find((item) => item.id === owner.teamId)
  if (!owner || !canOwnContract(owner, mockTeams) || !ownerTeam || ownerTeam.status !== 'ACTIVE'
    || (actor.role === 'LEADER' && owner.teamId !== actor.teamId)
    || (!hasDepartmentAccess(actor.role) && actor.role !== 'LEADER' && owner.id !== actor.id)) throw new Error('Người sở hữu hợp đồng không hợp lệ hoặc bạn không có quyền tạo hợp đồng')
  const validation = validateContractPayload(payload)
  if (Object.keys(validation).length) throw new Error(Object.values(validation)[0])
  const next: Contract = {
    id: Math.max(0, ...mockContracts.map((item) => item.id)) + 1,
    ownerUserId,
    teamId: owner.teamId ?? 0,
    address: payload.address.trim(),
    closedDate: payload.closedDate ?? '',
    cleanDate: payload.cleanDate ?? null,
    roomPrice: payload.roomPrice,
    depositType: payload.depositType,
    deposit: payload.deposit,
    contractDuration: payload.contractDuration,
    source: payload.source ?? '',
    customerSupport: payload.customerSupport ?? '',
    commission: payload.commission,
    discountAmount: payload.discountAmount,
    commissionCollected: false,
    note: payload.note?.trim() || null,
    revenue: Math.max(Math.round((payload.roomPrice * payload.commission / 100 - payload.discountAmount) * 100) / 100, 0),
    leaderShare: owner.role === 'LEADER' ? 0 : Math.max(Math.round((payload.roomPrice * payload.commission / 100 - payload.discountAmount) * 5) / 100, 0),
    status: 'ACTIVE',
    version: 0
  }
  mockContracts.unshift(next)
  return next
}

export async function updateContract(id: number, payload: ContractPayload): Promise<Contract> {
  await wait(100)
  const actor = currentUser()
  const contract = mockContracts.find((item) => item.id === id)
  if (!contract || (actor.role === 'USER' && contract.ownerUserId !== actor.id) || (actor.role === 'LEADER' && contract.teamId !== actor.teamId)) throw new Error('Không có quyền sửa hợp đồng')
  const ownerUserId = actor.role === 'USER' ? contract.ownerUserId : payload.ownerUserId ?? contract.ownerUserId
  const owner = mockUsers.find((item) => item.id === ownerUserId)
  const ownerChanged = ownerUserId !== contract.ownerUserId
  if (!owner || (ownerChanged && (!canOwnContract(owner, mockTeams)
    || !owner.teamId || mockTeams.find((team) => team.id === owner.teamId)?.status !== 'ACTIVE'
    || (actor.role === 'LEADER' && owner.teamId !== actor.teamId)
    || !hasDepartmentAccess(actor.role) && actor.role !== 'LEADER'))) throw new Error('Người sở hữu hợp đồng không hợp lệ hoặc bạn không có quyền sửa')
  const validation = validateContractPayload(payload, contract)
  if (Object.keys(validation).length) throw new Error(Object.values(validation)[0])
  Object.assign(contract, payload, { ownerUserId, teamId: owner.teamId ?? contract.teamId, closedDate: payload.closedDate ?? '', cleanDate: payload.cleanDate ?? null })
  contract.revenue = Math.max(Math.round((contract.roomPrice * contract.commission / 100 - contract.discountAmount) * 100) / 100, 0)
  contract.version = (contract.version ?? 0) + 1
  return contract
}

export async function updateContractCommissionCollection(id: number, collected: boolean, expectedVersion: number): Promise<Contract> {
  await wait(80)
  const actor = currentUser()
  const contract = mockContracts.find((item) => item.id === id)
  if (!contract || !hasDepartmentAccess(actor.role)) throw new Error('Không có quyền cập nhật trạng thái thu hoa hồng')
  if (contract.status !== 'ACTIVE') throw new Error('Hợp đồng đã hủy')
  if ((contract.version ?? 0) !== expectedVersion) throw Object.assign(new Error('Hợp đồng đã thay đổi. Vui lòng tải lại.'), { response: { status: 409 } })
  contract.commissionCollected = collected
  contract.version = (contract.version ?? 0) + 1
  return contract
}

export async function updateContractNote(id: number, note: string, expectedVersion: number): Promise<Contract> {
  await wait(80)
  const actor = currentUser()
  const contract = mockContracts.find((item) => item.id === id)
  if (!contract || (actor.role === 'USER' && contract.ownerUserId !== actor.id)
    || (actor.role === 'LEADER' && contract.teamId !== actor.teamId)) throw new Error('Không có quyền sửa ghi chú hợp đồng')
  if (note.length > 500) throw new Error('Ghi chú tối đa 500 ký tự')
  if ((contract.version ?? 0) !== expectedVersion) throw Object.assign(new Error('Hợp đồng đã thay đổi. Vui lòng tải lại.'), { response: { status: 409 } })
  contract.note = note.trim() || null
  contract.version = (contract.version ?? 0) + 1
  return contract
}

export async function cancelContract(id: number, _expectedVersion?: number | null): Promise<Contract> {
  await wait(100)
  const actor = currentUser()
  const contract = mockContracts.find((item) => item.id === id)
  if (!contract || (actor.role === 'USER' && contract.ownerUserId !== actor.id) || (actor.role === 'LEADER' && contract.teamId !== actor.teamId)) throw new Error('Không có quyền hủy hợp đồng')
  contract.status = 'CANCELLED'
  contract.version = (contract.version ?? 0) + 1
  return contract
}

export async function listTeams(): Promise<Team[]> {
  await wait(100)
  const actor = currentUser()
  return mockTeams.filter((team) => hasDepartmentAccess(actor.role) || actor.teamId === team.id).map((team) => ({ ...team }))
}
export async function listUsers(): Promise<User[]> {
  await wait(100)
  const actor = currentUser()
  const users = hasDepartmentAccess(actor.role) ? mockUsers : actor.role === 'LEADER'
    ? mockUsers.filter((user) => user.teamId === actor.teamId) : mockUsers.filter((user) => user.id === actor.id)
  return [...users]
}
export async function listContractOwners(options: { keyword?: string; page?: number; size?: number } = {}): Promise<ContractOwnerOptionPage> {
  await wait(100)
  const actor = currentUser()
  let scopedUsers: User[]
  if (hasDepartmentAccess(actor.role)) scopedUsers = mockUsers
  else if (actor.role === 'LEADER') scopedUsers = mockUsers.filter((user) => user.teamId === actor.teamId)
  else if (actor.role === 'USER') scopedUsers = mockUsers.filter((user) => user.id === actor.id)
  else throw new Error('Truy cập bị từ chối')

  const keyword = options.keyword?.trim().toLocaleLowerCase() ?? ''
  const eligible = scopedUsers.filter((user) => user.teamId != null
    && mockTeams.some((team) => team.id === user.teamId && team.status === 'ACTIVE')
    && canOwnContract(user, mockTeams)
    && (!keyword || `${user.fullName} ${user.username} ${user.email}`.toLocaleLowerCase().includes(keyword)))
    .sort((left, right) => left.fullName.localeCompare(right.fullName))
  const page = Math.max(0, options.page ?? 0)
  const size = Math.min(50, Math.max(1, options.size ?? 20))
  const totalPages = Math.ceil(eligible.length / size)
  return {
    content: eligible.slice(page * size, (page + 1) * size).map((user) => ({
      id: user.id, username: user.username, fullName: user.fullName, email: user.email,
      avatarUrl: user.avatarUrl ?? null, role: user.role, teamId: user.teamId!
    })),
    page, size, totalElements: eligible.length, totalPages, first: page === 0, last: page + 1 >= totalPages
  }
}

export async function createTeam(payload: { code: string; name: string; description?: string }): Promise<Team> {
  await wait(100)
  if (!hasDepartmentAccess(currentUser().role)) throw new Error('Truy cập bị từ chối')
  if (mockTeams.some((team) => team.code.toLowerCase() === payload.code.trim().toLowerCase())) throw new Error('Mã team đã tồn tại')
  const team = { id: Math.max(0, ...mockTeams.map((item) => item.id)) + 1, code: payload.code.trim(), name: payload.name.trim(), description: payload.description?.trim() ?? '', status: 'ACTIVE' as const, version: 0 }
  mockTeams.push(team)
  return team
}
export async function updateTeam(id: number, payload: { code: string; name: string; description?: string }): Promise<Team> {
  await wait(100)
  if (!hasDepartmentAccess(currentUser().role)) throw new Error('Truy cập bị từ chối')
  const team = mockTeams.find((item) => item.id === id)
  if (!team) throw new Error('Team không tồn tại')
  Object.assign(team, { code: payload.code.trim(), name: payload.name.trim(), description: payload.description?.trim() ?? '' })
  team.version = (team.version ?? 0) + 1
  return team
}
export async function changeTeamStatus(id: number, status: 'ACTIVE' | 'INACTIVE', _expectedVersion?: number | null): Promise<Team> {
  await wait(100)
  if (!hasDepartmentAccess(currentUser().role)) throw new Error('Truy cập bị từ chối')
  const team = mockTeams.find((item) => item.id === id)
  if (!team) throw new Error('Team không tồn tại')
  team.status = status
  team.version = (team.version ?? 0) + 1
  return team
}
export async function assignTeamLeader(id: number, userId: number, _expectedVersion?: number | null): Promise<unknown> {
  await wait(100)
  if (!hasDepartmentAccess(currentUser().role)) throw new Error('Truy cập bị từ chối')
  const team = mockTeams.find((item) => item.id === id)
  const user = mockUsers.find((item) => item.id === userId)
  if (!team || !user || user.status !== 'ACTIVE' || !['USER', 'LEADER', 'ADMIN'].includes(user.role)
    || (user.teamId != null && user.teamId !== id) || (user.teamId == null && user.role !== 'ADMIN')) throw new Error('Leader không hợp lệ')
  const previousLeaderId = team.leaderUserId ?? mockUsers.find((item) => item.teamId === id && item.role === 'LEADER')?.id
  const previousLeader = mockUsers.find((item) => item.id === previousLeaderId)
  if (previousLeader && previousLeader.id !== user.id && previousLeader.role === 'LEADER') {
    previousLeader.role = 'USER'
    previousLeader.version = (previousLeader.version ?? 0) + 1
  }
  if (user.teamId == null) user.teamId = id
  if (user.role === 'USER') user.role = 'LEADER'
  user.version = (user.version ?? 0) + 1
  team.leaderUserId = user.id
  team.version = (team.version ?? 0) + 1
  return team
}

export async function createUser(payload: { username: string; password: string; fullName: string; email: string; phone?: string; role: string; teamId?: number | null }): Promise<User> {
  await wait(100)
  const actor = currentUser()
  if (!hasDepartmentAccess(actor.role)
    || actor.role === 'ADMIN' && !['USER', 'LEADER'].includes(payload.role)
    || actor.role === 'DIRECTOR' && ['DIRECTOR', 'SYSTEM_ADMIN'].includes(payload.role)) throw new Error('Truy cập bị từ chối')
  if (mockUsers.some((item) => item.username.toLowerCase() === payload.username.trim().toLowerCase())) throw new Error('Tên đăng nhập đã tồn tại')
  const role = payload.role as User['role']
  if ((role === 'USER' || role === 'LEADER') && !payload.teamId) throw new Error('Vai trò này cần team')
  if (role === 'LEADER' && (mockUsers.some((user) => user.teamId === payload.teamId && user.role === 'LEADER' && user.status === 'ACTIVE')
    || mockTeams.some((team) => team.id === payload.teamId && team.leaderUserId != null))) throw new Error('Team đã có leader')
  const user: User = { id: Math.max(0, ...mockUsers.map((item) => item.id)) + 1, username: payload.username.trim(), fullName: payload.fullName.trim(), email: payload.email.trim(), phone: payload.phone?.trim(), role, teamId: payload.teamId ?? null, status: 'ACTIVE', version: 0 }
  mockUsers.push(user)
  if (role === 'LEADER') mockTeams.find((team) => team.id === payload.teamId)!.leaderUserId = user.id
  mockPasswords[user.username] = payload.password
  return user
}
export async function updateUser(id: number, payload: { fullName: string; email: string; phone?: string }): Promise<User> {
  await wait(100)
  const actor = currentUser()
  const user = mockUsers.find((item) => item.id === id)
  if (!user) throw new Error('Người dùng không tồn tại')
  if ((!hasDepartmentAccess(actor.role) && actor.id !== user.id)
    || hasDepartmentAccess(actor.role) && !canManageMockTarget(actor, user, actor.id === user.id)) throw new Error('Truy cập bị từ chối')
  Object.assign(user, { fullName: payload.fullName.trim(), email: payload.email.trim(), phone: payload.phone?.trim() })
  user.version = (user.version ?? 0) + 1
  return user
}
export async function getUser(id: number): Promise<User> {
  await wait(60)
  const actor = currentUser()
  if (actor.role !== 'SYSTEM_ADMIN') throw new Error('Truy cập bị từ chối')
  const user = mockUsers.find((item) => item.id === id)
  if (!user) throw new Error('Người dùng không tồn tại')
  return { ...user }
}
export async function manageUser(id: number, payload: UserManagementPayload): Promise<User> {
  await wait(100)
  const actor = currentUser()
  if (actor.role !== 'SYSTEM_ADMIN') throw new Error('Truy cập bị từ chối')
  const user = mockUsers.find((item) => item.id === id)
  if (!user) throw new Error('Người dùng không tồn tại')
  if (user.version != null && user.version !== payload.expectedVersion) {
    throw new Error('Thông tin user đã thay đổi. Hãy tải lại dữ liệu.')
  }
  const email = payload.email.trim()
  if (email && mockUsers.some((item) => item.id !== id && item.email.toLowerCase() === email.toLowerCase())) {
    throw new Error('Email đã được sử dụng')
  }
  const role = payload.role
  const teamId = payload.teamId
  if ((role === 'USER' || role === 'LEADER') && teamId == null
    || (role === 'DIRECTOR' || role === 'SYSTEM_ADMIN') && teamId != null
    || teamId != null && !mockTeams.some((team) => team.id === teamId && team.status === 'ACTIVE')) {
    throw new Error('Phân công không hợp lệ')
  }
  if (user.role === 'SYSTEM_ADMIN' && role !== 'SYSTEM_ADMIN'
    && mockUsers.filter((item) => item.role === 'SYSTEM_ADMIN' && item.status === 'ACTIVE').length <= 1) {
    throw new Error('Không thể hạ quyền System Admin cuối cùng')
  }
  const nextTeam = teamId == null ? null : mockTeams.find((team) => team.id === teamId) ?? null
  if (role === 'LEADER' && (mockUsers.some((item) => item.id !== id && item.teamId === teamId && item.role === 'LEADER' && item.status === 'ACTIVE')
    || nextTeam?.leaderUserId != null && nextTeam.leaderUserId !== id)) {
    throw new Error('Team đã có leader')
  }
  const previousLeaderTeam = mockTeams.find((team) => team.leaderUserId === id)
  if (previousLeaderTeam && (previousLeaderTeam.id !== teamId || role === 'USER'
    || role !== 'LEADER' && role !== 'ADMIN')) previousLeaderTeam.leaderUserId = null
  Object.assign(user, {
    fullName: payload.fullName.trim(),
    email,
    phone: payload.phone?.trim() ?? '',
    role,
    teamId,
    version: (user.version ?? 0) + 1,
  })
  if (role === 'LEADER' && nextTeam) nextTeam.leaderUserId = id
  return { ...user }
}
function readMockAvatar(file: File): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => typeof reader.result === 'string' ? resolve(reader.result) : reject(new Error('Không đọc được ảnh.'))
    reader.onerror = () => reject(new Error('Không đọc được ảnh.'))
    reader.readAsDataURL(file)
  })
}
export async function mockUploadMyAvatar(file: File, expectedVersion: number): Promise<User> {
  await wait(120)
  const user = currentUser()
  if (user.version != null && user.version !== expectedVersion) throw new Error('Dữ liệu đã thay đổi. Hãy tải lại hồ sơ rồi thử lại.')
  if (!['image/jpeg', 'image/png'].includes(file.type) || file.size === 0) throw new Error('Chọn ảnh JPEG hoặc PNG hợp lệ.')
  if (file.size > 5 * 1024 * 1024) throw new Error('Ảnh đại diện tối đa 5 MB.')
  user.avatarUrl = await readMockAvatar(file)
  user.version = (user.version ?? 0) + 1
  return { ...user }
}
export async function mockRemoveMyAvatar(expectedVersion: number): Promise<User> {
  await wait(80)
  const user = currentUser()
  if (user.version != null && user.version !== expectedVersion) throw new Error('Dữ liệu đã thay đổi. Hãy tải lại hồ sơ rồi thử lại.')
  user.avatarUrl = null
  user.version = (user.version ?? 0) + 1
  return { ...user }
}
export async function assignUser(id: number, teamId: number | null, role: string, _expectedVersion?: number | null): Promise<User> {
  await wait(100)
  const actor = currentUser()
  if (!hasDepartmentAccess(actor.role)) throw new Error('Truy cập bị từ chối')
  const user = mockUsers.find((item) => item.id === id)
  if (!user) throw new Error('Người dùng không tồn tại')
  if (!canManageMockTarget(actor, user)) throw new Error('Truy cập bị từ chối')
  if (actor.role === 'ADMIN' && !['USER', 'LEADER'].includes(role)
    || actor.role === 'DIRECTOR' && ['DIRECTOR', 'SYSTEM_ADMIN'].includes(role)) throw new Error('Truy cập bị từ chối')
  if (!['USER', 'LEADER', 'ADMIN', 'DIRECTOR', 'SYSTEM_ADMIN'].includes(role)
    || (role === 'USER' || role === 'LEADER') && teamId == null
    || role !== 'USER' && role !== 'LEADER' && role !== 'ADMIN' && teamId != null
    || role === 'ADMIN' && teamId != null && !mockTeams.some((team) => team.id === teamId)) throw new Error('Phân công không hợp lệ')
  const nextTeam = mockTeams.find((team) => team.id === teamId)
  if (role === 'LEADER' && (mockUsers.some((item) => item.id !== user.id && item.teamId === teamId && item.role === 'LEADER' && item.status === 'ACTIVE')
    || nextTeam?.leaderUserId != null && nextTeam.leaderUserId !== user.id)) throw new Error('Team đã có leader')
  const previousTeam = mockTeams.find((team) => team.leaderUserId === user.id)
  if (previousTeam && (previousTeam.id !== teamId || role !== 'LEADER' && role !== 'ADMIN')) previousTeam.leaderUserId = null
  user.teamId = teamId; user.role = role as User['role']; user.version = (user.version ?? 0) + 1
  if (role === 'LEADER' && nextTeam) nextTeam.leaderUserId = user.id
  return user
}
export async function changeUserStatus(id: number, status: User['status'], _expectedVersion?: number | null): Promise<User> {
  await wait(100)
  const actor = currentUser()
  if (!hasDepartmentAccess(actor.role)) throw new Error('Truy cập bị từ chối')
  const user = mockUsers.find((item) => item.id === id)
  if (!user) throw new Error('Người dùng không tồn tại')
  if (!canManageMockTarget(actor, user)) throw new Error('Truy cập bị từ chối')
  if (status !== 'ACTIVE') mockTeams.forEach((team) => { if (team.leaderUserId === user.id) team.leaderUserId = null })
  if (status === 'ACTIVE' && user.role === 'LEADER' && mockUsers.some((item) => item.id !== user.id && item.teamId === user.teamId && item.role === 'LEADER' && item.status === 'ACTIVE')) throw new Error('Team đã có leader')
  user.status = status; user.version = (user.version ?? 0) + 1; return user
}
export async function resetUserPassword(id: number, password: string, _expectedVersion?: number | null): Promise<void> {
  await wait(100)
  const actor = currentUser()
  if (!hasDepartmentAccess(actor.role)) throw new Error('Truy cập bị từ chối')
  const user = mockUsers.find((item) => item.id === id)
  if (!user) throw new Error('Người dùng không tồn tại')
  if (!canManageMockTarget(actor, user)) throw new Error('Truy cập bị từ chối')
  mockPasswords[user.username] = password
  user.version = (user.version ?? 0) + 1
}
export async function forceLogoutUser(id: number, _expectedVersion?: number | null): Promise<void> {
  await wait(80)
  const actor = currentUser()
  const target = mockUsers.find((user) => user.id === id)
  if (!target || !hasDepartmentAccess(actor.role) || !canManageMockTarget(actor, target)) throw new Error('Truy cập bị từ chối')
}
export async function listSchedules(weekStart?: string, teamId?: number): Promise<Schedule[]> {
  await wait(100)
  const actor = currentUser()
  if (teamId != null && !hasDepartmentAccess(actor.role) && teamId !== actor.teamId) throw new Error('Truy cập bị từ chối')
  return mockSchedules.filter((schedule) => (!weekStart || schedule.weekStart === weekStart)
    && (hasDepartmentAccess(actor.role) ? teamId == null || schedule.teamId === teamId : schedule.teamId === actor.teamId)).map((schedule) => ({
      ...schedule, userFullName: mockUsers.find((user) => user.id === schedule.userId)?.fullName ?? null
    }))
}
export async function getMySchedule(weekStart: string): Promise<Schedule> {
  await wait(80)
  const actor = currentUser()
  if (actor.teamId == null && actor.role !== 'ADMIN') throw new Error('Tài khoản chưa có team')
  const existing = mockSchedules.find((schedule) => schedule.userId === actor.id && schedule.weekStart === weekStart)
  return existing ? { ...existing, entries: [...existing.entries] }
    : { id: null, userId: actor.id, userFullName: actor.fullName, teamId: actor.teamId, weekStart, entries: [], version: null }
}
export async function getScheduleRegistrationWindow(weekStart?: string): Promise<ScheduleRegistrationWindow> {
  await wait(30)
  return mockScheduleWindow(weekStart)
}
export async function getManagementSchedules(weekStart: string): Promise<Schedule[]> {
  await wait(60)
  if (!hasDepartmentAccess(currentUser().role)) throw new Error('Truy cập bị từ chối')
  return mockSchedules.filter((schedule) => schedule.weekStart === weekStart && schedule.teamId == null)
    .map((schedule) => ({ ...schedule, userFullName: mockUsers.find((user) => user.id === schedule.userId)?.fullName ?? null }))
}
export async function getScheduleTeamsOverview(weekStart: string): Promise<ScheduleTeamsOverview> {
  await wait(80)
  if (!hasDepartmentAccess(currentUser().role)) throw new Error('Truy cập bị từ chối')
  const schedules = mockSchedules.filter((schedule) => schedule.weekStart === weekStart && schedule.entries.length)
  const teams = mockTeams.filter((team) => team.status === 'ACTIVE' || schedules.some((schedule) => schedule.teamId === team.id))
  const teamRows: ScheduleTeamsOverview['teams'] = teams.map((team) => {
    const members = schedules.filter((schedule) => schedule.teamId === team.id)
    const counts = new Map<string, number>()
    members.flatMap((schedule) => schedule.entries).filter((entry) => !entry.off).forEach((entry) => {
      const key = `${entry.workDate}:${entry.shiftDefinitionId}`
      counts.set(key, (counts.get(key) ?? 0) + 1)
    })
    return { teamId: team.id, teamName: team.name, registeredMembers: members.length,
      totalShifts: members.reduce((count, member) => count + member.entries.filter((entry) => !entry.off).length, 0),
      days: [...counts].map(([key, count]) => { const [workDate, shiftId] = key.split(':'); return { workDate, shiftDefinitionId: Number(shiftId), count } }) }
  })
  const management = schedules.filter((schedule) => schedule.teamId == null)
  if (management.length) {
    const counts = new Map<string, number>()
    management.flatMap((schedule) => schedule.entries).filter((entry) => !entry.off).forEach((entry) => {
      const key = `${entry.workDate}:${entry.shiftDefinitionId}`
      counts.set(key, (counts.get(key) ?? 0) + 1)
    })
    teamRows.push({ teamId: null, teamName: 'Ban quản lý', registeredMembers: management.length,
      totalShifts: management.reduce((count, member) => count + member.entries.filter((entry) => !entry.off).length, 0),
      days: [...counts].map(([key, count]) => { const [workDate, shiftId] = key.split(':'); return { workDate, shiftDefinitionId: Number(shiftId), count } }) })
  }
  return { weekStart, teams: teamRows }
}
export async function listAuditLogs(): Promise<AuditLog[]> { await wait(100); return [] }
export async function saveMySchedule(weekStart: string, entries: Array<{ shiftDefinitionId: number; workDate: string; note?: string | null }>): Promise<Schedule> {
  await wait(100)
  const user = mockUsers.find((item) => item.id === currentUserId)
  if (!user || !['USER', 'LEADER', 'ADMIN'].includes(user.role) || user.teamId == null && user.role !== 'ADMIN') throw new Error('Không có quyền đăng ký lịch làm')
  if (!mockScheduleWindow(weekStart).open) throw new Error('Đã hết thời gian đăng ký lịch làm cho tuần này')
  const existing = mockSchedules.find((schedule) => schedule.userId === user.id && schedule.weekStart === weekStart)
  const next: Schedule = existing ?? { id: Date.now(), userId: user.id, teamId: user.teamId, weekStart, entries: [] }
  next.entries = entries.map((entry, index) => ({ id: index + 1, shiftDefinitionId: entry.shiftDefinitionId, workDate: entry.workDate, note: entry.note ?? null }))
  next.version = (next.version ?? 0) + 1
  if (!existing) mockSchedules.push(next)
  return next
}

export async function updateScheduleEntryOff(entryId: number, off: boolean, expectedVersion: number): Promise<Schedule> {
  await wait(80)
  const actor = currentUser()
  if (actor.role !== 'ADMIN') throw new Error('Chỉ Admin được đánh dấu ca OFF')
  const schedule = mockSchedules.find((item) => item.entries.some((entry) => entry.id === entryId))
  if (!schedule) throw new Error('Ca làm không tồn tại')
  if ((schedule.version ?? 0) !== expectedVersion) throw new Error('Dữ liệu đã thay đổi. Vui lòng tải lại trước khi lưu')
  const entry = schedule.entries.find((item) => item.id === entryId)
  if (!entry) throw new Error('Ca làm không tồn tại')
  if ((entry.off ?? false) !== off) {
    entry.off = off
    entry.offChangedByUserId = actor.id
    entry.offChangedAt = new Date().toISOString()
    schedule.version = (schedule.version ?? 0) + 1
  }
  return { ...schedule, entries: schedule.entries.map((item) => ({ ...item })) }
}

export async function exportSchedules(weekStart: string, requestedTeamId?: number | null): Promise<Blob> {
  await wait(100)
  const actor = currentUser()
  if (!['SYSTEM_ADMIN', 'DIRECTOR', 'ADMIN', 'LEADER'].includes(actor.role)) throw new Error('Truy cập bị từ chối')
  if (!hasDepartmentAccess(actor.role) && requestedTeamId != null && requestedTeamId !== actor.teamId) throw new Error('Truy cập bị từ chối')
  const teamId = hasDepartmentAccess(actor.role) ? requestedTeamId : actor.teamId
  const activeTeams = mockTeams.filter((team) => team.status === 'ACTIVE' && (teamId == null || team.id === teamId))
  const quote = (value: unknown) => `"${String(value ?? '').replaceAll('"', '""')}"`
  const lines: unknown[][] = [['Team', 'Vai trò', 'Thành viên', ...Array.from({ length: 7 }, (_, index) => `Ngày ${index + 1}`), 'Ca đăng ký', 'Ca OFF', 'Ca dự kiến làm']]
  for (const team of activeTeams) {
    const members = mockUsers.filter((user) => user.teamId === team.id && user.status === 'ACTIVE')
      .sort((left, right) => Number(right.role === 'LEADER') - Number(left.role === 'LEADER') || left.fullName.localeCompare(right.fullName, 'vi'))
    for (const member of members) {
      const schedule = mockSchedules.find((item) => item.userId === member.id && item.weekStart === weekStart)
      const daily = Array.from({ length: 7 }, (_, index) => {
        const date = new Date(`${weekStart}T00:00:00`)
        date.setDate(date.getDate() + index)
        const iso = `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
        const entries = (schedule?.entries ?? []).filter((entry) => entry.workDate === iso)
        if (!schedule) return 'Chưa đăng ký'
        if (!entries.length) return 'OFF'
        return entries.map((entry) => `${mockShifts.find((shift) => shift.id === entry.shiftDefinitionId)?.name ?? 'Ca'}${entry.off ? ' (OFF)' : ''}`).join(', ')
      })
      const entries = schedule?.entries ?? []
      const off = entries.filter((entry) => entry.off).length
      lines.push([team.name, member.role, member.fullName, ...daily, entries.length, off, entries.length - off])
    }
    if (team !== activeTeams.at(-1)) lines.push([])
  }
  return new Blob(['\ufeff', lines.map((line) => line.map(quote).join(',')).join('\r\n')], { type: 'text/csv;charset=utf-8' })
}

type MockPayrollPage<T> = { content: T[]; page: number; size: number; totalElements: number; totalPages: number; first: boolean; last: boolean }
const payrollPeriods: PayrollPeriod[] = []
const payrollMembers = new Map<number, PayrollMember[]>()
const payrollItems = new Map<number, PayrollItem[]>()
const payrollItemsByRun = new Map<number, PayrollItem[]>()
const payrollContractsByRun = new Map<number, PayrollContractSource[]>()
const payrollRuns = new Map<number, PayrollRun[]>()
function payrollCurrentDates(): PayrollCurrentPeriod {
  const today = new Date(new Date().toLocaleString('en-US', { timeZone: 'Asia/Ho_Chi_Minh' }))
  const start = new Date(today.getFullYear(), today.getMonth(), 6)
  if (today.getDate() < 6) start.setMonth(start.getMonth() - 1)
  const end = new Date(start.getFullYear(), start.getMonth() + 1, 6)
  const iso = (date: Date) => `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
  return { id: payrollPeriods.find((period) => period.periodStart === iso(start))?.id ?? null, periodStart: iso(start), periodEndExclusive: iso(end) }
}
function mockPayrollMember(member: PayrollMember): PayrollMember { return { ...member } }
function visiblePayrollItems(items: PayrollItem[]): PayrollItem[] {
  const actor = mockUsers.find((user) => user.id === currentUserId)
  if (!actor) return []
  if (hasDepartmentAccess(actor.role)) return items
  return items.filter((item) => actor.role === 'LEADER'
    ? item.teamId === actor.teamId || item.userId === actor.id
    : item.userId === actor.id)
}
function sanitizeMockPayrollItem(item: PayrollItem): PayrollItem {
  const actor = mockUsers.find((user) => user.id === currentUserId)
  if (!actor || hasDepartmentAccess(actor.role)) return item
  return { ...item,
    teamRevenue: actor.role === 'LEADER' ? item.teamRevenue : null,
    teamOtherRevenue: actor.role === 'LEADER' ? item.teamOtherRevenue : null,
    departmentRevenueBasis: null }
}
function cents(value: number | string | null | undefined): bigint {
  const match = String(value ?? '0').trim().match(/^(-?)(\d+)(?:\.(\d+))?$/)
  if (!match) throw new Error('Số tiền mock không hợp lệ')
  const sign = match[1] === '-' ? -1n : 1n
  const fraction = (match[3] ?? '').padEnd(3, '0')
  const amount = BigInt(match[2]) * 100n + BigInt(fraction.slice(0, 2)) + (fraction[2] >= '5' ? 1n : 0n)
  return sign * amount
}
function percentBasis(value: number | string): bigint {
  const match = String(value).trim().match(/^(\d+)(?:\.(\d{1,2}))?$/)
  if (!match) throw new Error('Tỷ lệ mock không hợp lệ')
  return BigInt(match[1]) * 100n + BigInt((match[2] ?? '').padEnd(2, '0'))
}
function applyPercent(amount: bigint, percentage: number | string): bigint {
  const numerator = amount * percentBasis(percentage)
  return (numerator + 5000n) / 10000n
}
function moneyText(value: bigint): string {
  const sign = value < 0n ? '-' : ''
  const positive = value < 0n ? -value : value
  return sign + (positive / 100n).toString() + '.' + (positive % 100n).toString().padStart(2, '0')
}
function periodContracts(period: PayrollPeriod): PayrollContractSource[] {
  return mockContracts.filter((contract): contract is typeof contract & { closedDate: string } => {
    const closedDate = contract.closedDate
    return contract.status === 'ACTIVE' && closedDate !== null
      && closedDate >= period.periodStart && closedDate < period.periodEndExclusive
  })
    .sort((a, b) => a.id - b.id)
    .map((contract) => {
      const room = cents(contract.roomPrice)
      const commission = applyPercent(room, contract.commission)
      const revenue = commission > cents(contract.discountAmount) ? commission - cents(contract.discountAmount) : 0n
      return {
        contractId: contract.id, ownerUserId: contract.ownerUserId,
        ownerName: contract.ownerDisplayName ?? mockUsers.find((user) => user.id === contract.ownerUserId)?.fullName ?? 'Không rõ',
        teamId: contract.teamId, teamName: contract.teamName ?? mockTeams.find((team) => team.id === contract.teamId)?.name ?? '',
        address: contract.address, closedDate: contract.closedDate, status: contract.status,
        roomPrice: moneyText(room), commission: String(contract.commission), discountAmount: moneyText(cents(contract.discountAmount)),
        revenue: moneyText(revenue)
      }
    })
}
function payrollFingerprint(periodId: number, contracts: PayrollContractSource[]): string {
  const period = payrollPeriods.find((item) => item.id === periodId)
  const members = (payrollMembers.get(periodId) ?? []).filter((member) => member.role !== 'DIRECTOR' && member.included)
    .slice().sort((a, b) => a.userId - b.userId)
    .map((member) => [member.userId, member.policy, member.baseSalaryInput, member.teamId])
  return JSON.stringify([period?.periodStart, period?.configurationRevision, contracts, members])
}
function compatibleMockPolicy(_role: string, _policy: PayrollPolicy): boolean {
  return true
}
export async function mockGetCurrentPayrollPeriod(): Promise<PayrollCurrentPeriod> { await wait(40); return payrollCurrentDates() }
export async function mockEnsureCurrentPayrollPeriod(): Promise<PayrollPeriod> {
  if (!hasDepartmentAccess(mockUsers.find((user) => user.id === currentUserId)?.role)) throw new Error('Truy cập bị từ chối')
  const dates = payrollCurrentDates()
  const existing = payrollPeriods.find((period) => period.periodStart === dates.periodStart)
  return existing ? { ...existing } : mockCreatePayrollPeriod(dates.periodStart)
}
export async function mockListPayrollPeriods(): Promise<PayrollPeriod[]> {
  await wait(60)
  const actor = mockUsers.find((user) => user.id === currentUserId)
  if (!actor) return []
  return payrollPeriods.filter((period) => hasDepartmentAccess(actor.role)
    || visiblePayrollItems(payrollItems.get(period.id) ?? []).length > 0
    || (payrollMembers.get(period.id) ?? []).some((member) => member.userId === actor.id || actor.role === 'LEADER' && actor.teamId != null && member.teamId === actor.teamId))
}
export async function mockCreatePayrollPeriod(periodStart: string): Promise<PayrollPeriod> {
  await wait(80)
  if (!hasDepartmentAccess(mockUsers.find((user) => user.id === currentUserId)?.role)) throw new Error('Truy cập bị từ chối')
  if (!/^\d{4}-\d{2}-06$/.test(periodStart)) throw new Error('Kỳ lương phải bắt đầu vào ngày 6')
  if (payrollPeriods.some((period) => period.periodStart === periodStart)) throw new Error('Kỳ lương đã tồn tại')
  const previousPeriods = payrollPeriods.filter((period) => period.periodStart < periodStart)
    .slice().sort((a, b) => b.periodStart.localeCompare(a.periodStart))
  const id = Math.max(Date.now(), ...payrollPeriods.map((period) => period.id + 1))
  const start = new Date(`${periodStart}T00:00:00`); const end = new Date(start.getFullYear(), start.getMonth() + 1, 6)
  const endDate = `${end.getFullYear()}-${String(end.getMonth() + 1).padStart(2, '0')}-${String(end.getDate()).padStart(2, '0')}`
  const period: PayrollPeriod = { id, periodStart, periodEndExclusive: endDate, version: 0, configurationRevision: 0, currentRunId: null, currentRevision: null, calculatedAt: null, needsRecalculation: false }
  payrollPeriods.unshift(period)
  payrollPeriods.sort((a, b) => b.periodStart.localeCompare(a.periodStart))
  payrollMembers.set(id, mockUsers.filter((user) => user.role !== 'DIRECTOR').map((user, index) => {
    const previous = previousPeriods.map((period) => payrollMembers.get(period.id)?.find((member) => member.userId === user.id)).find(Boolean)
    const compatible = previous?.policy != null && compatibleMockPolicy(user.role, previous.policy)
    return { id: id + index, userId: user.id, username: user.username, fullName: user.fullName,
      teamId: user.teamId, teamName: mockTeams.find((team) => team.id === user.teamId)?.name ?? null, role: user.role,
      policy: compatible ? previous!.policy : null,
      baseSalaryInput: compatible && (['BASE_PLUS_30', 'BASE_PLUS_25'] as string[]).includes(previous!.policy ?? '') ? previous!.baseSalaryInput : null,
      included: compatible && previous!.included, note: previous?.note ?? null }
  }))
  return { ...period }
}
export async function mockGetPayrollConfiguration(periodId: number): Promise<PayrollConfiguration> {
  await wait(50)
  if (!hasDepartmentAccess(mockUsers.find((user) => user.id === currentUserId)?.role)) throw new Error('Truy cập bị từ chối')
  const period = payrollPeriods.find((item) => item.id === periodId)
  if (!period) throw new Error('Kỳ lương không tồn tại')
  return { period: { ...period }, members: (payrollMembers.get(periodId) ?? []).filter((member) => member.role !== 'DIRECTOR').map(mockPayrollMember) }
}
export async function mockSynchronizePayrollMembers(periodId: number, expectedVersion: number): Promise<PayrollConfiguration> {
  const actor = mockUsers.find((user) => user.id === currentUserId)
  const period = payrollPeriods.find((item) => item.id === periodId)
  if (!actor || !hasDepartmentAccess(actor.role) || !period || period.version !== expectedVersion) {
    throw new Error('Không thể đồng bộ danh sách nhân sự kỳ lương')
  }
  return mockGetPayrollConfiguration(periodId)
}
export async function mockUpdatePayrollMember(periodId: number, userId: number, input: { policy: PayrollPolicy | null; baseSalaryInput: string | null; included: boolean; note?: string | null; expectedVersion: number }): Promise<PayrollConfiguration> {
  await wait(60)
  const actor = mockUsers.find((user) => user.id === currentUserId)
  const period = payrollPeriods.find((item) => item.id === periodId)
  if (!actor || !hasDepartmentAccess(actor.role) || !period || period.version !== input.expectedVersion) throw new Error('Dữ liệu đã thay đổi hoặc bạn không có quyền lưu')
  const member = (payrollMembers.get(periodId) ?? []).find((item) => item.userId === userId)
  if (!member) throw new Error('Người dùng không tồn tại')
  if (member.role === 'DIRECTOR') throw new Error('Giám đốc không thuộc danh sách tính lương')
  if (input.policy && !compatibleMockPolicy(member.role, input.policy)) throw new Error('Chính sách không phù hợp vai trò')
  if (input.included && !input.policy) throw new Error('Chọn chính sách trước khi đưa nhân sự vào kỳ')
  if (['BASE_PLUS_30', 'BASE_PLUS_25'].includes(input.policy ?? '') && input.included && input.baseSalaryInput == null) throw new Error('Nhập lương cứng cho kỳ này')
  if (!['BASE_PLUS_30', 'BASE_PLUS_25'].includes(input.policy ?? '') && input.baseSalaryInput != null) throw new Error('Chỉ chính sách lương cứng mới nhận đầu vào này')
  if (input.baseSalaryInput != null && cents(input.baseSalaryInput) < 0n) throw new Error('Lương cứng không được âm')
  Object.assign(member, { policy: input.policy, baseSalaryInput: input.baseSalaryInput, included: input.included, note: input.note ?? null })
  period.version += 1; period.configurationRevision += 1
  return mockGetPayrollConfiguration(periodId)
}
export async function mockCopyPayrollConfiguration(periodId: number, sourcePeriodId: number, expectedVersion: number): Promise<PayrollConfiguration> {
  const actor = mockUsers.find((user) => user.id === currentUserId)
  const target = payrollPeriods.find((item) => item.id === periodId); const source = payrollMembers.get(sourcePeriodId)
  if (!actor || !hasDepartmentAccess(actor.role) || !target || target.version !== expectedVersion || !source) throw new Error('Không thể sao chép cấu hình kỳ lương')
  payrollMembers.set(periodId, (payrollMembers.get(periodId) ?? []).filter((member) => member.role !== 'DIRECTOR').map((member) => {
    const previous = source.find((item) => item.userId === member.userId)
    if (!previous) return member
    const compatible = previous.policy != null && compatibleMockPolicy(member.role, previous.policy)
    return { ...member, policy: compatible ? previous.policy : null,
      baseSalaryInput: compatible && ['BASE_PLUS_30', 'BASE_PLUS_25'].includes(previous.policy ?? '') ? previous.baseSalaryInput : null,
      included: compatible && previous.included, note: previous.note }
  }))
  target.version += 1; target.configurationRevision += 1
  return mockGetPayrollConfiguration(periodId)
}
function buildMockPayroll(periodId: number, actor: User, strict: boolean) {
  const period = payrollPeriods.find((item) => item.id === periodId)
  if (!period) throw new Error('Kỳ lương không tồn tại')
  const members = (payrollMembers.get(periodId) ?? []).filter((member) => member.role !== 'DIRECTOR' && member.included)
  let complete = members.length > 0 && !members.some((member) => !member.policy || !compatibleMockPolicy(member.role, member.policy)
      || ['BASE_PLUS_30', 'BASE_PLUS_25'].includes(member.policy ?? '') && member.baseSalaryInput == null)
    && members.filter((member) => member.policy === 'DEPARTMENT_HEAD').length <= 1
  const contracts = periodContracts(period)
  const memberById = new Map(members.map((member) => [member.userId, member]))
  const personalRevenue = new Map<number, bigint>()
  const dealCounts = new Map<number, number>()
  const teamRevenue = new Map<number, bigint>()
  const teamOwnerRevenue = new Map<string, bigint>()
  let departmentRevenue = 0n
  for (const source of contracts) {
    const contract = mockContracts.find((item) => item.id === source.contractId)
    const member = memberById.get(source.ownerUserId)
    if (!member?.policy) {
      if (mockUsers.find((user) => user.id === source.ownerUserId)?.role !== 'DIRECTOR') complete = false
    } else if (member.teamId != null && member.teamId !== source.teamId) complete = false
    const amount = cents(source.revenue)
    personalRevenue.set(source.ownerUserId, (personalRevenue.get(source.ownerUserId) ?? 0n) + amount)
    dealCounts.set(source.ownerUserId, (dealCounts.get(source.ownerUserId) ?? 0) + 1)
    teamRevenue.set(source.teamId, (teamRevenue.get(source.teamId) ?? 0n) + amount)
    const key = source.teamId + ':' + source.ownerUserId
    teamOwnerRevenue.set(key, (teamOwnerRevenue.get(key) ?? 0n) + amount)
    departmentRevenue += amount
  }
  if (strict && !complete) throw new Error('Cấu hình nhân sự kỳ lương chưa đầy đủ hoặc hợp đồng không khớp vai trò/team')
  const now = new Date().toISOString()
  const runId = Math.max(Date.now(), ...[...payrollRuns.values()].flat().map((run) => run.id + 1))
  const run: PayrollRun = { id: runId, periodId, revision: (period.currentRevision ?? 0) + 1, configurationRevision: period.configurationRevision,
    ruleSetVersion: 'IFD_PAYROLL_V1', departmentRevenue: moneyText(departmentRevenue), departmentDealCount: contracts.length,
    sourceFingerprint: payrollFingerprint(periodId, contracts), calculatedBy: actor.id, calculatedAt: now }
  const items = members.filter((member) => member.policy && compatibleMockPolicy(member.role, member.policy)
    && (!['BASE_PLUS_30', 'BASE_PLUS_25'].includes(member.policy) || member.baseSalaryInput != null)).map((member, index): PayrollItem => {
    const personal = personalRevenue.get(member.userId) ?? 0n
    const deals = dealCounts.get(member.userId) ?? 0
    const team = member.teamId == null ? 0n : teamRevenue.get(member.teamId) ?? 0n
    const ownTeam = member.teamId == null ? 0n : teamOwnerRevenue.get(member.teamId + ':' + member.userId) ?? 0n
    const otherTeam = team > ownTeam ? team - ownTeam : 0n
    let baseApplied = 0n; let baseReduction = 0n; let ownRate = '0.00000'; let ownCommission = 0n
    let teamRate = '0.00000'; let teamBonus = 0n; let teamEligible = false
    let headTier: string | null = null; let headBasis: string | null = null
    let headRate = '0.00000'; let headCommission = 0n
    if (member.policy === 'DEPARTMENT_HEAD') {
      headBasis = moneyText(departmentRevenue)
      if (departmentRevenue < 5000000000n) { headTier = 'UNDER_50M'; baseApplied = 240000000n }
      else if (departmentRevenue < 10000000000n) {
        headTier = 'FROM_50M_TO_UNDER_100M'; baseApplied = 480000000n
        headRate = '0.09600'; headCommission = applyPercent(departmentRevenue - 5000000000n, '9.6')
      } else {
        headTier = 'FROM_100M'; baseApplied = 1200000000n
        headRate = '0.12000'; headCommission = applyPercent(departmentRevenue - 10000000000n, '12')
      }
    } else if (member.policy === 'LEADER') {
      ownRate = '0.55000'; ownCommission = applyPercent(personal, '55')
      teamEligible = team >= 3000000000n
      if (teamEligible) { teamRate = '0.02000'; teamBonus = applyPercent(otherTeam, '2') }
    } else if (member.policy === 'PERCENT_60' || member.policy === 'PERCENT_50' || member.policy === 'PERCENT_45') {
      ownRate = member.policy === 'PERCENT_60' ? '0.60000' : member.policy === 'PERCENT_50' ? '0.50000' : '0.45000'
      ownCommission = applyPercent(personal, member.policy === 'PERCENT_60' ? '60' : member.policy === 'PERCENT_50' ? '50' : '45')
    } else if (member.policy === 'BASE_PLUS_30' || member.policy === 'BASE_PLUS_25') {
      const base = cents(member.baseSalaryInput)
      baseApplied = deals >= 2 ? base : (base + 1n) / 2n
      baseReduction = base - baseApplied
      const rate = member.policy === 'BASE_PLUS_30' ? '30' : '25'
      ownRate = member.policy === 'BASE_PLUS_30' ? '0.30000' : '0.25000'
      ownCommission = applyPercent(personal, rate)
    }
    const total = baseApplied + ownCommission + teamBonus + headCommission
    return {
      id: runId + index, runId, revision: run.revision, userId: member.userId, username: member.username, fullName: member.fullName,
      teamId: member.teamId, teamName: member.teamName, role: member.role, policy: member.policy!,
      personalDealCount: deals, personalRevenue: moneyText(personal), teamRevenue: moneyText(team),
      teamOtherRevenue: moneyText(otherTeam), departmentRevenueBasis: member.policy === 'DEPARTMENT_HEAD' ? moneyText(departmentRevenue) : null,
      baseSalaryInput: member.baseSalaryInput, baseSalaryApplied: moneyText(baseApplied), baseSalaryReduction: moneyText(baseReduction),
      personalCommissionRate: ownRate, personalCommissionAmount: moneyText(ownCommission), teamBonusRate: teamRate,
      teamBonusAmount: moneyText(teamBonus), teamBonusEligible: teamEligible, headTier, headRevenueBasis: headBasis,
      headCommissionRate: headRate, headCommissionAmount: moneyText(headCommission), totalSalary: moneyText(total), calculatedAt: now
    }
  })
  return { period, run, items, contracts, complete }
}

export async function mockCalculatePayroll(periodId: number, expectedVersion: number): Promise<PayrollRun> {
  await wait(120)
  const actor = mockUsers.find((user) => user.id === currentUserId)
  const current = payrollPeriods.find((item) => item.id === periodId)
  if (!actor || !hasDepartmentAccess(actor.role) || !current || current.version !== expectedVersion) throw new Error('Không thể lưu kỳ lương')
  const { period, run, items, contracts } = buildMockPayroll(periodId, actor, true)
  payrollItemsByRun.set(run.id, items)
  payrollItems.set(periodId, items)
  payrollContractsByRun.set(run.id, contracts.map((item) => ({ ...item })))
  payrollRuns.set(periodId, [run, ...(payrollRuns.get(periodId) ?? [])])
  period.currentRunId = run.id; period.currentRevision = run.revision; period.calculatedAt = run.calculatedAt; period.version += 1
  return run
}

export async function mockPreviewPayroll(periodId: number, options: { page?: number; size?: number } = {}): Promise<PayrollPreview> {
  const actor = mockUsers.find((user) => user.id === currentUserId)
  if (!actor) throw new Error('Chưa đăng nhập')
  const roster = payrollMembers.get(periodId) ?? []
  if (!hasDepartmentAccess(actor.role) && !roster.some((member) => member.userId === actor.id
      || actor.role === 'LEADER' && actor.teamId != null && actor.teamId === member.teamId)) throw new Error('Kỳ lương không tồn tại')
  const { period, run, items, contracts, complete } = buildMockPayroll(periodId, actor, false)
  const visible = visiblePayrollItems(items).map(sanitizeMockPayrollItem).map((item) => ({ ...item, id: null, runId: null, revision: null }))
  const sources = contracts.filter((source) => hasDepartmentAccess(actor.role)
    || source.ownerUserId === actor.id || actor.role === 'LEADER' && actor.teamId != null && source.teamId === actor.teamId)
  const page = Math.max(options.page ?? 0, 0), size = Math.min(Math.max(options.size ?? 20, 1), 100)
  const content = visible.slice(page * size, (page + 1) * size), totalPages = Math.ceil(visible.length / size)
  return { calculatedAt: run.calculatedAt, complete,
    summary: { period: { ...period }, run: null, revenue: moneyText(sources.reduce((sum, source) => sum + cents(source.revenue), 0n)),
      dealCount: sources.length, totalSalary: moneyText(visible.reduce((sum, item) => sum + cents(item.totalSalary), 0n)), items: content },
    page: { content, page, size, totalElements: visible.length, totalPages, first: page === 0, last: page + 1 >= totalPages } }
}

export async function mockListLivePayrollContracts(periodId: number, userId: number, page = 0, size = 20): Promise<MockPayrollPage<PayrollContractSource>> {
  const actor = mockUsers.find((user) => user.id === currentUserId)
  const member = (payrollMembers.get(periodId) ?? []).find((entry) => entry.userId === userId)
  const period = payrollPeriods.find((entry) => entry.id === periodId)
  if (!actor || !period || !member || !hasDepartmentAccess(actor.role) && member.userId !== actor.id
      && !(actor.role === 'LEADER' && actor.teamId != null && member.teamId === actor.teamId)) throw new Error('Phiếu lương không tồn tại')
  const sources = periodContracts(period).filter((source) => source.ownerUserId === userId
    && (actor.role !== 'LEADER' || source.teamId === actor.teamId || source.ownerUserId === actor.id))
  const safePage = Math.max(page, 0), safeSize = Math.min(Math.max(size, 1), 100), totalPages = Math.ceil(sources.length / safeSize)
  return { content: sources.slice(safePage * safeSize, (safePage + 1) * safeSize), page: safePage, size: safeSize,
    totalElements: sources.length, totalPages, first: safePage === 0, last: safePage + 1 >= totalPages }
}
export async function mockGetPayrollSummary(periodId: number, runId?: number): Promise<PayrollSummary> {
  const period = payrollPeriods.find((item) => item.id === periodId); if (!period) throw new Error('Kỳ lương không tồn tại')
  const run = runId == null ? payrollRuns.get(periodId)?.[0] ?? null
    : (payrollRuns.get(periodId) ?? []).find((item) => item.id === runId) ?? null
  if (runId != null && !run) throw new Error('Lần tính không tồn tại')
  const allItems = run ? payrollItemsByRun.get(run.id) ?? [] : []
  const actor = mockUsers.find((user) => user.id === currentUserId)
  if (!actor) throw new Error('Chưa đăng nhập')
  if (!run && !hasDepartmentAccess(actor.role)) throw new Error('Không tìm thấy kỳ lương trong phạm vi của bạn')
  const visible = visiblePayrollItems(allItems).map(sanitizeMockPayrollItem)
  if (run && visible.length === 0 && !hasDepartmentAccess(actor.role)) throw new Error('Không tìm thấy kỳ lương trong phạm vi của bạn')
  const sources = run ? payrollContractsByRun.get(run.id) ?? [] : []
  const scopedSources = actor && hasDepartmentAccess(actor.role) ? sources
    : actor?.role === 'LEADER' ? sources.filter((source) => source.teamId === actor.teamId || source.ownerUserId === actor.id)
      : sources.filter((source) => source.ownerUserId === actor?.id)
  const revenue = scopedSources.reduce((sum, source) => sum + cents(source.revenue), 0n)
  const totalSalary = visible.reduce((sum, item) => sum + cents(item.totalSalary), 0n)
  const scopedRun = run && (!actor || !hasDepartmentAccess(actor.role))
    ? { ...run, departmentRevenue: null, departmentDealCount: null, sourceFingerprint: null, calculatedBy: null } : run
  return { period: { ...period }, run: scopedRun, revenue: moneyText(revenue), dealCount: scopedSources.length,
    totalSalary: moneyText(totalSalary), items: visible.slice(0, 100) }
}
export async function mockListPayrollItems(periodId: number, options: { runId?: number; page?: number; size?: number; teamId?: number; userId?: number } = {}): Promise<MockPayrollPage<PayrollItem>> {
  const period = payrollPeriods.find((item) => item.id === periodId)
  if (!period) throw new Error('Kỳ lương không tồn tại')
  const runId = options.runId ?? period.currentRunId ?? undefined
  const run = runId == null ? null : (payrollRuns.get(periodId) ?? []).find((item) => item.id === runId) ?? null
  if (runId != null && !run) throw new Error('Lần tính không thuộc kỳ lương này')
  const source = runId == null ? [] : payrollItemsByRun.get(runId) ?? []
  const actor = mockUsers.find((user) => user.id === currentUserId)
  if (!actor) throw new Error('Chưa đăng nhập')
  const scoped = visiblePayrollItems(source)
  if (runId != null && scoped.length === 0 && !hasDepartmentAccess(actor.role)) throw new Error('Không tìm thấy kỳ lương trong phạm vi của bạn')
  const visible = scoped.filter((item) => (options.teamId == null || item.teamId === options.teamId) && (options.userId == null || item.userId === options.userId)).map(sanitizeMockPayrollItem)
  const size = Math.min(Math.max(options.size ?? 20, 1), 100); const page = Math.max(options.page ?? 0, 0)
  const pages = Math.ceil(visible.length / size)
  return { content: visible.slice(page * size, (page + 1) * size), page, size, totalElements: visible.length, totalPages: pages, first: page === 0, last: page + 1 >= pages }
}
export async function mockListPayrollRuns(periodId: number): Promise<PayrollRun[]> {
  const actor = mockUsers.find((user) => user.id === currentUserId)
  if (!actor) return []
  return (payrollRuns.get(periodId) ?? []).filter((run) => visiblePayrollItems(payrollItemsByRun.get(run.id) ?? []).length > 0)
    .map((run) => hasDepartmentAccess(actor.role) ? run
      : { ...run, departmentRevenue: null, departmentDealCount: null, sourceFingerprint: null, calculatedBy: null })
}
export async function mockGetPayrollSourceStatus(periodId: number): Promise<PayrollSourceStatus> {
  if (!hasDepartmentAccess(mockUsers.find((user) => user.id === currentUserId)?.role)) throw new Error('Truy cập bị từ chối')
  const period = payrollPeriods.find((item) => item.id === periodId)
  if (!period) throw new Error('Kỳ lương không tồn tại')
  const run = (payrollRuns.get(periodId) ?? []).find((item) => item.id === period.currentRunId)
  const currentFingerprint = payrollFingerprint(periodId, periodContracts(period))
  return { periodId, currentRunId: period.currentRunId, changed: run != null && (run.configurationRevision !== period.configurationRevision || run.sourceFingerprint !== currentFingerprint), currentFingerprint }
}
export async function mockExportPayroll(): Promise<Blob> {
  throw new Error('Xuất Excel bảng lương cần backend thật; chế độ mock không tạo tệp giả.')
}
export async function mockListPayrollContracts(itemId: number, page = 0, size = 20): Promise<MockPayrollPage<PayrollContractSource>> {
  const actor = mockUsers.find((user) => user.id === currentUserId)
  const item = [...payrollItemsByRun.values()].flat().find((candidate) => candidate.id === itemId)
  if (!actor || !item || visiblePayrollItems([item]).length === 0) throw new Error('Phiếu lương không tồn tại')
  const all = item.runId == null ? [] : payrollContractsByRun.get(item.runId) ?? []
  const scope = hasDepartmentAccess(actor.role) ? all
    : actor.role === 'LEADER' ? all.filter((source) => source.teamId === actor.teamId || source.ownerUserId === actor.id)
      : all.filter((source) => source.ownerUserId === actor.id)
  const selectedEmployeeContracts = scope.filter((source) => source.ownerUserId === item.userId)
  const safeSize = Math.min(Math.max(size, 1), 100); const safePage = Math.max(page, 0)
  const totalPages = Math.ceil(selectedEmployeeContracts.length / safeSize)
  return { content: selectedEmployeeContracts.slice(safePage * safeSize, (safePage + 1) * safeSize), page: safePage, size: safeSize,
    totalElements: selectedEmployeeContracts.length, totalPages, first: safePage === 0, last: safePage + 1 >= totalPages }
}
export { mockShifts }
