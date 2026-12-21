import type { AuditLog, Contract, ContractOwnerOptionPage, DailyReport, DailyReportCurrent, DailyReportOverview, DailyReportPayload, DailyReportSubmission, DashboardData, NotificationItem, NotificationPreference, Schedule, ScheduleTeamsOverview, ScheduleRegistrationWindow, Shift, Team, User, PayrollCurrentPeriod, PayrollPeriod, PayrollConfiguration, PayrollItem, PayrollRun, PayrollSummary, PayrollSourceStatus, PayrollPolicy } from '@/types'

const disabled = () => Promise.reject(new Error('Mock API is disabled in production build'))

export const getTeamRevenue = (_start: string): Promise<import('@/types').TeamRevenueSummary> => disabled()
export const getTeamRevenueDetails = (_teamId: number, _start: string): Promise<import('@/types').TeamRevenueDetails> => disabled()

export const mockLogin = (_username: string, _password: string): Promise<User> => disabled() as Promise<User>
export const mockLogout = (): Promise<void> => disabled() as Promise<void>
export const mockMe = (): Promise<User | null> => disabled() as Promise<User | null>
export const getDashboard = (_period: 'week' | 'month' = 'week'): Promise<DashboardData> => disabled() as Promise<DashboardData>
export const listContracts = (): Promise<Contract[]> => disabled() as Promise<Contract[]>
export const listTeams = (): Promise<Team[]> => disabled() as Promise<Team[]>
export const listUsers = (): Promise<User[]> => disabled() as Promise<User[]>
export const listContractOwners = (_options?: { keyword?: string; page?: number; size?: number }): Promise<ContractOwnerOptionPage> => disabled() as Promise<ContractOwnerOptionPage>
export const listSchedules = (_weekStart?: string, _teamId?: number): Promise<Schedule[]> => disabled() as Promise<Schedule[]>
export const getMySchedule = (_weekStart: string): Promise<Schedule> => disabled() as Promise<Schedule>
export const getScheduleTeamsOverview = (_weekStart: string): Promise<ScheduleTeamsOverview> => disabled() as Promise<ScheduleTeamsOverview>
export const getScheduleRegistrationWindow = (_weekStart?: string): Promise<ScheduleRegistrationWindow> => disabled() as Promise<ScheduleRegistrationWindow>
export const getManagementSchedules = (_weekStart: string): Promise<Schedule[]> => disabled() as Promise<Schedule[]>
export const exportSchedules = (_weekStart: string, _teamId?: number): Promise<Blob> => disabled() as Promise<Blob>
export const listShifts = (): Promise<Shift[]> => disabled() as Promise<Shift[]>
export const listAuditLogs = (): Promise<AuditLog[]> => disabled() as Promise<AuditLog[]>
export const saveMySchedule = (_weekStart: string, _entries: unknown[]): Promise<Schedule> => disabled() as Promise<Schedule>
export const updateScheduleEntryOff = (_entryId: number, _off: boolean, _expectedVersion: number): Promise<Schedule> => disabled() as Promise<Schedule>
export const createContract = (_payload: unknown): Promise<Contract> => disabled() as Promise<Contract>
export const updateContract = (_id: number, _payload: unknown): Promise<Contract> => disabled() as Promise<Contract>
export const updateContractCommissionCollection = (_id: number, _collected: boolean, _expectedVersion: number): Promise<Contract> => disabled() as Promise<Contract>
export const updateContractNote = (_id: number, _note: string, _expectedVersion: number): Promise<Contract> => disabled() as Promise<Contract>
export const cancelContract = (_id: number): Promise<Contract> => disabled() as Promise<Contract>
export const createTeam = (_payload: unknown): Promise<Team> => disabled() as Promise<Team>
export const updateTeam = (_id: number, _payload: unknown): Promise<Team> => disabled() as Promise<Team>
export const changeTeamStatus = (_id: number, _status: 'ACTIVE' | 'INACTIVE'): Promise<Team> => disabled() as Promise<Team>
export const assignTeamLeader = (_id: number, _userId: number): Promise<unknown> => disabled()
export const createUser = (_payload: unknown): Promise<User> => disabled() as Promise<User>
export const getUser = (_id: number): Promise<User> => disabled() as Promise<User>
export const updateUser = (_id: number, _payload: unknown): Promise<User> => disabled() as Promise<User>
export const manageUser = (_id: number, _payload: unknown): Promise<User> => disabled() as Promise<User>
export const mockUploadMyAvatar = (_file: File, _expectedVersion: number): Promise<User> => disabled() as Promise<User>
export const mockRemoveMyAvatar = (_expectedVersion: number): Promise<User> => disabled() as Promise<User>
export const assignUser = (_id: number, _teamId: number | null, _role: string): Promise<User> => disabled() as Promise<User>
export const changeUserStatus = (_id: number, _status: string): Promise<User> => disabled() as Promise<User>
export const resetUserPassword = (_id: number, _password: string): Promise<void> => disabled() as Promise<void>
export const forceLogoutUser = (_id: number): Promise<void> => disabled() as Promise<void>
export const mockChangeMyPassword = (_currentPassword: string, _newPassword: string): Promise<void> => disabled() as Promise<void>
export const mockShifts: Shift[] = []
type Page<T> = { content: T[]; page: number; size: number; totalElements: number; totalPages: number; first: boolean; last: boolean }
export const getMyDailyReport = (): Promise<DailyReportCurrent> => disabled() as Promise<DailyReportCurrent>
export const saveMyDailyReport = (_payload: DailyReportPayload): Promise<DailyReport> => disabled() as Promise<DailyReport>
export const listDailyReports = (_options?: unknown): Promise<Page<DailyReport>> => disabled() as Promise<Page<DailyReport>>
export const getDailyReportOverview = (_teamId?: number | null): Promise<DailyReportOverview> => disabled() as Promise<DailyReportOverview>
export const listDailyReportSubmissions = (_teamId?: number | null, _page?: number, _size?: number): Promise<Page<DailyReportSubmission>> => disabled() as Promise<Page<DailyReportSubmission>>
export const exportDailyReports = (_options: unknown): Promise<Blob> => disabled() as Promise<Blob>
export const listNotifications = (_page?: number, _size?: number): Promise<Page<NotificationItem>> => disabled() as Promise<Page<NotificationItem>>
export const getNotificationUnreadCount = (): Promise<number> => disabled() as Promise<number>
export const markNotificationRead = (_id: number): Promise<NotificationItem> => disabled() as Promise<NotificationItem>
export const getNotificationPreference = (): Promise<NotificationPreference> => disabled() as Promise<NotificationPreference>
export const setNotificationPreference = (_enabled: boolean): Promise<NotificationPreference> => disabled() as Promise<NotificationPreference>
export const registerNotificationDevice = (_token: string, _deviceLabel?: string): Promise<void> => disabled() as Promise<void>
export const unregisterNotificationDevice = (_token: string): Promise<void> => disabled() as Promise<void>
export const getCurrentPayrollPeriod = (): Promise<PayrollCurrentPeriod> => disabled() as Promise<PayrollCurrentPeriod>
export const mockEnsureCurrentPayrollPeriod = (): Promise<PayrollPeriod> => disabled() as Promise<PayrollPeriod>
export const listPayrollPeriods = (): Promise<PayrollPeriod[]> => disabled() as Promise<PayrollPeriod[]>
export const createPayrollPeriod = (_periodStart: string): Promise<PayrollPeriod> => disabled() as Promise<PayrollPeriod>
export const getPayrollConfiguration = (_periodId: number): Promise<PayrollConfiguration> => disabled() as Promise<PayrollConfiguration>
export const synchronizePayrollMembers = (_periodId: number, _expectedVersion: number): Promise<PayrollConfiguration> => disabled() as Promise<PayrollConfiguration>
export const updatePayrollMember = (_periodId: number, _userId: number, _input: { policy: PayrollPolicy | null; baseSalaryInput: string | null; included: boolean; note?: string | null; expectedVersion: number }): Promise<PayrollConfiguration> => disabled() as Promise<PayrollConfiguration>
export const copyPayrollConfiguration = (_periodId: number, _sourcePeriodId: number, _expectedVersion: number): Promise<PayrollConfiguration> => disabled() as Promise<PayrollConfiguration>
export const calculatePayroll = (_periodId: number, _expectedVersion: number): Promise<PayrollRun> => disabled() as Promise<PayrollRun>
export const getPayrollSummary = (_periodId: number, _runId?: number): Promise<PayrollSummary> => disabled() as Promise<PayrollSummary>
export const listPayrollItems = (_periodId: number, _options?: unknown): Promise<Page<PayrollItem>> => disabled() as Promise<Page<PayrollItem>>
export const listPayrollRuns = (_periodId: number): Promise<PayrollRun[]> => disabled() as Promise<PayrollRun[]>
export const getPayrollSourceStatus = (_periodId: number): Promise<PayrollSourceStatus> => disabled() as Promise<PayrollSourceStatus>
export const exportPayroll = (_periodId: number, _options?: unknown): Promise<Blob> => disabled() as Promise<Blob>
export const listPayrollContracts = (_itemId: number, _page?: number, _size?: number): Promise<Page<never>> => disabled() as Promise<Page<never>>
export const mockGetCurrentPayrollPeriod = getCurrentPayrollPeriod
export const mockListPayrollPeriods = listPayrollPeriods
export const mockCreatePayrollPeriod = createPayrollPeriod
export const mockGetPayrollConfiguration = getPayrollConfiguration
export const mockSynchronizePayrollMembers = synchronizePayrollMembers
export const mockUpdatePayrollMember = updatePayrollMember
export const mockCopyPayrollConfiguration = copyPayrollConfiguration
export const mockCalculatePayroll = calculatePayroll
export const mockGetPayrollSummary = getPayrollSummary
export const mockListPayrollItems = listPayrollItems
export const mockListPayrollRuns = listPayrollRuns
export const mockGetPayrollSourceStatus = getPayrollSourceStatus
export const mockExportPayroll = exportPayroll
export const mockListPayrollContracts = listPayrollContracts
export const mockPreviewPayroll = (_periodId: number, _options?: unknown): Promise<import('@/types').PayrollPreview> => disabled() as Promise<import('@/types').PayrollPreview>
export const mockListLivePayrollContracts = (_periodId: number, _userId: number, _page?: number, _size?: number): Promise<Page<import('@/types').PayrollContractSource>> => disabled() as Promise<Page<import('@/types').PayrollContractSource>>
