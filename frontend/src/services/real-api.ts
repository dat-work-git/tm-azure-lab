import type { AuditLog, Contract, ContractOwnerOptionPage, DashboardData, DailyReport, DailyReportCurrent, DailyReportOverview, DailyReportPayload, DailyReportSubmission, NotificationItem, NotificationPreference, Schedule, ScheduleRegistrationWindow, ScheduleTeamsOverview, Shift, Team, User, UserManagementPayload, UserStatus, UserSummary, PayrollCurrentPeriod, PayrollPeriod, PayrollConfiguration, PayrollItem, PayrollRun, PayrollSummary, PayrollSourceStatus, PayrollPolicy, PayrollContractSource } from '@/types'
import { apiClient, ensureCsrf, request } from '@/core/http/api-client'
import { addDays, formatDateOnly, parseDateOnly, weekRange } from '@/utils/date'
import type { PayrollPreview } from '@/types'
import type { TeamRevenueSummary, TeamRevenueDetails } from '@/types'

type Page<T> = { content: T[]; page: number; size: number; totalElements: number; totalPages: number; first: boolean; last: boolean }
type AuthResponse = { user: User; authenticatedAt: string }
export interface AssistantConversationMessage { role: 'USER' | 'ASSISTANT'; content: string }
export interface AssistantAction { type: 'NONE' | 'SCHEDULE_ADD'; status: 'NOT_APPLIED' | 'APPLIED' | 'NO_CHANGE' | 'CLARIFY' | 'OUT_OF_SCOPE'; weekStart: string | null; addedCount: number; alreadyRegisteredCount: number }
export interface AssistantChatResult { requestId: string; message: string; action: AssistantAction }
type ScheduleSummary = { weekStart: string; teamId: number | null; schedules: Schedule[] }
type DashboardOverviewApi = {
  periodLabel: string
  revenue: number | string
  previousRevenue: number | string
  contractsInPeriod: number
  activeContracts: number
  previousContracts: number
  revenueChange: number | string | null
  contractsChange: number | string | null
  staffScheduled: number
  staffTotal: number
  trend: Array<{ label: string; value: number | string }>
  todayShifts: Array<{ shift: Shift; scheduled: number; total: number; members: UserSummary[] }>
  teamPerformance: Array<{ team: Team; leader: UserSummary | null; revenue: number | string; contracts: number; scheduled: number; total: number }>
}

const numberValue = (value: number | string | null | undefined) => Number(value ?? 0)
const isoDate = formatDateOnly
const mondayOf = (date: Date) => weekRange(date).weekStart

export async function realLogin(username: string, password: string): Promise<User> {
  await ensureCsrf()
  const response = await request<AuthResponse>({ method: 'POST', url: '/auth/login', data: { username, password } })
  // Spring Security's SPA CSRF handler clears the pre-auth token after authentication.
  // PrimeVue forms and every later mutation therefore need a fresh cookie token.
  await ensureCsrf()
  return response.user
}

export async function realLogout(): Promise<void> {
  await request({ method: 'POST', url: '/auth/logout' })
}

export async function realLogoutAll(): Promise<void> {
  await request({ method: 'POST', url: '/auth/logout-all' })
}

export async function realMe(): Promise<User | null> {
  try {
    const response = await request<{ user: User }>({ method: 'GET', url: '/auth/me' })
    return response.user
  } catch (error: any) {
    if (error?.status === 401) return null
    throw error
  }
}

export async function realListContracts(options: { status?: string; page?: number; size?: number; from?: string; to?: string; teamId?: number | null; ownerUserId?: number; keyword?: string } = {}): Promise<Contract[]> {
  const statuses = !options.status || options.status === 'ALL' ? ['ACTIVE', 'CANCELLED'] : [options.status]
  const pages = await Promise.all(statuses.map(async (status) => {
    const size = options.size ?? 100
    const first = await request<Page<Contract>>({
      method: 'GET',
      url: '/contracts',
      params: { status, page: options.page ?? 0, size, from: options.from, to: options.to, teamId: options.teamId ?? undefined, ownerUserId: options.ownerUserId, keyword: options.keyword?.trim() || undefined, sort: 'closedDate,desc' }
    })
    if (first.last || (options.page ?? 0) !== 0) return first.content
    const remaining = await Promise.all(Array.from({ length: Math.max(0, first.totalPages - 1) }, (_, index) => request<Page<Contract>>({
      method: 'GET',
      url: '/contracts',
      params: { status, page: index + 1, size, from: options.from, to: options.to, teamId: options.teamId ?? undefined, ownerUserId: options.ownerUserId, keyword: options.keyword?.trim() || undefined, sort: 'closedDate,desc' }
    })))
    return [first, ...remaining].flatMap((page) => page.content)
  }))
  return pages.flat().sort((left, right) => (right.closedDate ?? '').localeCompare(left.closedDate ?? ''))
}

export async function realListTeams(): Promise<Team[]> { return request({ method: 'GET', url: '/teams' }) }
export async function realListUsers(options: { teamId?: number; role?: string; status?: string; keyword?: string } = {}): Promise<User[]> {
  return request({ method: 'GET', url: '/users', params: options })
}
export async function realListContractOwners(options: { keyword?: string; page?: number; size?: number } = {}): Promise<ContractOwnerOptionPage> {
  return request({
    method: 'GET',
    url: '/contracts/owners',
    params: { keyword: options.keyword?.trim() || undefined, page: options.page ?? 0, size: options.size ?? 20 }
  })
}
export async function realListShifts(): Promise<Shift[]> { return request({ method: 'GET', url: '/shifts' }) }
export async function realListAuditLogs(options: { entityType?: string; entityId?: number; size?: number } = {}): Promise<AuditLog[]> {
  return request({ method: 'GET', url: '/audit-logs', params: { ...options, entityType: options.entityType?.trim() || undefined } })
}

export interface ContractPayload {
  expectedVersion?: number | null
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

export async function realCreateContract(payload: ContractPayload): Promise<Contract> {
  return request({ method: 'POST', url: '/contracts', data: payload })
}
export async function realUpdateContract(id: number, payload: ContractPayload): Promise<Contract> {
  return request({ method: 'PUT', url: `/contracts/${id}`, data: payload })
}
export async function realUpdateContractCommissionCollection(id: number, collected: boolean, expectedVersion: number): Promise<Contract> {
  return request({ method: 'PATCH', url: `/contracts/${id}/commission-collection`, data: { collected, expectedVersion } })
}
export async function realUpdateContractNote(id: number, note: string, expectedVersion: number): Promise<Contract> {
  return request({ method: 'PATCH', url: `/contracts/${id}/note`, data: { note, expectedVersion } })
}
export async function realCancelContract(id: number, expectedVersion?: number | null): Promise<Contract> {
  return request({ method: 'POST', url: `/contracts/${id}/cancel`, params: expectedVersion == null ? undefined : { expectedVersion } })
}

export interface ScheduleEntryPayload { shiftDefinitionId: number; workDate: string; note?: string | null }
export async function realSaveMySchedule(weekStart: string, entries: ScheduleEntryPayload[], expectedVersion?: number | null): Promise<Schedule> {
  return request({ method: 'PUT', url: `/schedules/me/${weekStart}`, data: { expectedVersion, entries } })
}
export async function realUpdateScheduleEntryOff(entryId: number, off: boolean, expectedVersion: number): Promise<Schedule> {
  return request({ method: 'PATCH', url: `/schedules/entries/${entryId}/off`, data: { off, expectedVersion } })
}
export async function realExportSchedules(weekStart: string, teamId?: number | null): Promise<Blob> {
  const response = await apiClient.get('/schedules/export', { params: { weekStart, teamId }, responseType: 'blob' })
  return response.data as Blob
}

export async function realGetAssistantStatus(): Promise<{ enabled: boolean }> {
  return request({ method: 'GET', url: '/assistant/status' })
}
export async function realGetAssistantConversation(): Promise<AssistantConversationMessage[]> {
  return request({ method: 'GET', url: '/assistant/conversation' })
}
export async function realSendAssistantChat(message: string, requestId: string): Promise<AssistantChatResult> {
  return request({ method: 'POST', url: '/assistant/chat', data: { requestId, message }, timeout: 65_000 })
}

export interface TeamPayload { code: string; name: string; description?: string; expectedVersion?: number | null }
export async function realCreateTeam(payload: TeamPayload): Promise<Team> { return request({ method: 'POST', url: '/teams', data: payload }) }
export async function realUpdateTeam(id: number, payload: TeamPayload): Promise<Team> { return request({ method: 'PUT', url: `/teams/${id}`, data: payload }) }
export async function realChangeTeamStatus(id: number, status: 'ACTIVE' | 'INACTIVE', expectedVersion?: number | null): Promise<Team> { return request({ method: 'PATCH', url: `/teams/${id}/status`, data: { status, expectedVersion } }) }
export async function realAssignTeamLeader(id: number, userId: number, expectedVersion?: number | null): Promise<unknown> { return request({ method: 'PUT', url: `/teams/${id}/leader`, data: { userId, expectedVersion } }) }

export interface UserCreatePayload { username: string; password: string; fullName: string; email: string; phone?: string; role: string; teamId?: number | null }
export interface UserUpdatePayload { fullName: string; email: string; phone?: string; expectedVersion?: number | null }
export async function realCreateUser(payload: UserCreatePayload): Promise<User> { return request({ method: 'POST', url: '/users', data: payload }) }
export async function realGetUser(id: number): Promise<User> { return request({ method: 'GET', url: `/users/${id}` }) }
export async function realUpdateUser(id: number, payload: UserUpdatePayload): Promise<User> { return request({ method: 'PUT', url: `/users/${id}`, data: payload }) }
export async function realManageUser(id: number, payload: UserManagementPayload): Promise<User> { return request({ method: 'PUT', url: `/users/${id}/management`, data: payload }) }
export async function realUploadMyAvatar(file: File, expectedVersion: number): Promise<User> {
  const data = new FormData()
  data.append('avatar', file)
  data.append('expectedVersion', String(expectedVersion))
  return request({ method: 'POST', url: '/users/me/avatar', data })
}
export async function realRemoveMyAvatar(expectedVersion: number): Promise<User> {
  return request({ method: 'DELETE', url: '/users/me/avatar', params: { expectedVersion } })
}
export async function realAssignUser(id: number, teamId: number | null, role: string, expectedVersion?: number | null): Promise<User> { return request({ method: 'PUT', url: `/users/${id}/assignment`, data: { teamId, role, expectedVersion } }) }
export async function realChangeUserStatus(id: number, status: UserStatus, expectedVersion?: number | null): Promise<User> { return request({ method: 'PATCH', url: `/users/${id}/status`, data: { status, expectedVersion } }) }
export async function realResetUserPassword(id: number, password: string, expectedVersion?: number | null): Promise<void> { await request({ method: 'PUT', url: `/users/${id}/password`, data: { password, expectedVersion } }) }
export async function realForceLogoutUser(id: number, expectedVersion?: number | null): Promise<void> { await request({ method: 'DELETE', url: `/users/${id}/sessions`, params: expectedVersion == null ? undefined : { expectedVersion } }) }
export async function realChangeMyPassword(currentPassword: string, newPassword: string): Promise<void> { await request({ method: 'PUT', url: '/users/me/password', data: { currentPassword, newPassword } }) }

export async function realListSchedules(weekStart = mondayOf(new Date()), teamId?: number): Promise<Schedule[]> {
  const summary = await request<ScheduleSummary>({ method: 'GET', url: '/schedules/summary', params: { weekStart, teamId } })
  return summary.schedules
}
export async function realGetMySchedule(weekStart: string): Promise<Schedule> {
  return request({ method: 'GET', url: '/schedules/me', params: { weekStart } })
}
export async function realGetScheduleRegistrationWindow(weekStart?: string): Promise<ScheduleRegistrationWindow> {
  return request({ method: 'GET', url: '/schedules/registration-window', params: weekStart ? { weekStart } : undefined })
}
export async function realGetManagementSchedules(weekStart: string): Promise<Schedule[]> {
  return request({ method: 'GET', url: '/schedules/management', params: { weekStart } })
}
export async function realGetScheduleTeamsOverview(weekStart: string): Promise<ScheduleTeamsOverview> {
  return request({ method: 'GET', url: '/schedules/teams-overview', params: { weekStart } })
}
export async function realGetDashboard(period: 'week' | 'month' = 'week'): Promise<DashboardData> {
  const today = new Date()
  const currentStart = period === 'month'
    ? new Date(today.getFullYear(), today.getMonth(), 1)
    : parseDateOnly(mondayOf(today))
  const currentEnd = period === 'month'
    ? new Date(today.getFullYear(), today.getMonth() + 1, 0)
    : addDays(currentStart, 6)
  const from = formatDateOnly(currentStart)
  const to = formatDateOnly(currentEnd)
  const overview = await request<DashboardOverviewApi>({ method: 'GET', url: '/dashboard/overview', params: { from, to } })
  return {
    periodLabel: overview.periodLabel,
    revenue: numberValue(overview.revenue),
    revenueChange: overview.revenueChange == null ? null : numberValue(overview.revenueChange),
    contractsInPeriod: overview.contractsInPeriod,
    activeContracts: overview.activeContracts,
    contractsChange: overview.contractsChange == null ? null : numberValue(overview.contractsChange),
    staffScheduled: overview.staffScheduled,
    staffTotal: overview.staffTotal,
    trend: overview.trend.map((item) => ({ label: item.label, value: numberValue(item.value) })),
    todayShifts: overview.todayShifts,
    teamPerformance: overview.teamPerformance.map((item) => ({ ...item, revenue: numberValue(item.revenue) }))
  }
}

export async function realGetTeamRevenue(periodStart: string): Promise<TeamRevenueSummary> {
  return request({ method: 'GET', url: '/dashboard/team-revenue', params: { periodStart } })
}

export async function realGetTeamRevenueDetails(teamId: number, periodStart: string): Promise<TeamRevenueDetails> {
  return request({ method: 'GET', url: `/dashboard/team-revenue/${teamId}`, params: { periodStart } })
}

export async function realGetMyDailyReport(): Promise<DailyReportCurrent> {
  return request({ method: 'GET', url: '/daily-reports/me/current' })
}
export async function realSaveMyDailyReport(payload: DailyReportPayload): Promise<DailyReport> {
  return request({ method: 'PUT', url: '/daily-reports/me/current', data: payload })
}
export async function realListDailyReports(options: { from?: string; to?: string; teamId?: number | null; userId?: number; page?: number; size?: number } = {}): Promise<Page<DailyReport>> {
  return request({ method: 'GET', url: '/daily-reports', params: { ...options, teamId: options.teamId ?? undefined } })
}
export async function realGetDailyReportOverview(teamId?: number | null): Promise<DailyReportOverview> {
  return request({ method: 'GET', url: '/daily-reports/overview/today', params: { teamId: teamId ?? undefined } })
}
export async function realListDailyReportSubmissions(teamId?: number | null, page = 0, size = 100): Promise<Page<DailyReportSubmission>> {
  return request({ method: 'GET', url: '/daily-reports/submissions/today', params: { teamId: teamId ?? undefined, page, size } })
}
export async function realExportDailyReports(options: { from: string; to: string; teamId?: number | null; userId?: number }): Promise<Blob> {
  const response = await apiClient.get('/daily-reports/export', { params: { ...options, teamId: options.teamId ?? undefined }, responseType: 'blob' })
  return response.data as Blob
}
export async function realListNotifications(page = 0, size = 20): Promise<Page<NotificationItem>> {
  return request({ method: 'GET', url: '/notifications/me', params: { page, size } })
}
export async function realGetNotificationUnreadCount(): Promise<number> {
  const response = await request<{ count: number }>({ method: 'GET', url: '/notifications/me/unread-count' })
  return response.count
}
export async function realMarkNotificationRead(id: number): Promise<NotificationItem> {
  return request({ method: 'PATCH', url: `/notifications/me/${id}/read` })
}
export async function realGetNotificationPreference(): Promise<NotificationPreference> {
  return request({ method: 'GET', url: '/notifications/preferences/me' })
}
export async function realSetNotificationPreference(enabled: boolean): Promise<NotificationPreference> {
  return request({ method: 'PATCH', url: '/notifications/preferences/me', data: { enabled } })
}
export async function realRegisterNotificationDevice(token: string, deviceLabel?: string): Promise<void> {
  await request({ method: 'POST', url: '/notifications/devices', data: { token, deviceLabel } })
}
export async function realUnregisterNotificationDevice(token: string): Promise<void> {
  await request({ method: 'POST', url: '/notifications/devices/unregister', data: { token } })
}

export async function realGetCurrentPayrollPeriod(): Promise<PayrollCurrentPeriod> { return request({ method: 'GET', url: '/payroll/periods/current' }) }
export async function realEnsureCurrentPayrollPeriod(): Promise<PayrollPeriod> { return request({ method: 'POST', url: '/payroll/periods/current' }) }
export async function realListPayrollPeriods(): Promise<PayrollPeriod[]> { return request({ method: 'GET', url: '/payroll/periods' }) }
export async function realCreatePayrollPeriod(periodStart: string): Promise<PayrollPeriod> { return request({ method: 'POST', url: '/payroll/periods', data: { periodStart } }) }
export async function realGetPayrollConfiguration(periodId: number): Promise<PayrollConfiguration> { return request({ method: 'GET', url: `/payroll/periods/${periodId}/configuration` }) }
export async function realSynchronizePayrollMembers(periodId: number, expectedVersion: number): Promise<PayrollConfiguration> {
  return request({ method: 'POST', url: '/payroll/periods/' + periodId + '/synchronize-members', data: { expectedVersion } })
}
export async function realUpdatePayrollMember(periodId: number, userId: number, input: {
  policy: PayrollPolicy | null; baseSalaryInput: string | null; included: boolean; note?: string | null; expectedVersion: number
}): Promise<PayrollConfiguration> {
  return request({ method: 'PUT', url: `/payroll/periods/${periodId}/members/${userId}`, data: input })
}
export async function realCopyPayrollConfiguration(periodId: number, sourcePeriodId: number, expectedVersion: number): Promise<PayrollConfiguration> {
  return request({ method: 'POST', url: `/payroll/periods/${periodId}/copy-configuration`, data: { sourcePeriodId, expectedVersion, confirmed: true } })
}
export async function realCalculatePayroll(periodId: number, expectedVersion: number): Promise<PayrollRun> {
  return request({ method: 'POST', url: `/payroll/periods/${periodId}/save`, data: { expectedVersion } })
}
export async function realPreviewPayroll(periodId: number, options: { page?: number; size?: number } = {}): Promise<PayrollPreview> {
  return request({ method: 'GET', url: `/payroll/periods/${periodId}/preview`, params: options })
}
export async function realListLivePayrollContracts(periodId: number, userId: number, page = 0, size = 20): Promise<Page<PayrollContractSource>> {
  return request({ method: 'GET', url: `/payroll/periods/${periodId}/members/${userId}/contracts`, params: { page, size } })
}
export async function realGetPayrollSummary(periodId: number, runId?: number): Promise<PayrollSummary> {
  return request({ method: 'GET', url: `/payroll/periods/${periodId}/summary`, params: { runId } })
}
export async function realListPayrollItems(periodId: number, options: { runId?: number; page?: number; size?: number; teamId?: number; userId?: number } = {}): Promise<Page<PayrollItem>> {
  return request({ method: 'GET', url: `/payroll/periods/${periodId}/items`, params: options })
}
export async function realListPayrollRuns(periodId: number): Promise<PayrollRun[]> { return request({ method: 'GET', url: `/payroll/periods/${periodId}/runs` }) }
export async function realGetPayrollSourceStatus(periodId: number): Promise<PayrollSourceStatus> { return request({ method: 'GET', url: `/payroll/periods/${periodId}/source-status` }) }
export async function realExportPayroll(periodId: number, options: { runId?: number; teamId?: number; userId?: number; live?: boolean } = {}): Promise<Blob> {
  const response = await apiClient.get(`/payroll/periods/${periodId}/export`, { params: options, responseType: 'blob' })
  return response.data as Blob
}
export async function realListPayrollContracts(itemId: number, page = 0, size = 20): Promise<Page<PayrollContractSource>> {
  return request({ method: 'GET', url: `/payroll/items/${itemId}/contracts`, params: { page, size } })
}
