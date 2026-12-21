export type Role = 'SYSTEM_ADMIN' | 'DIRECTOR' | 'ADMIN' | 'LEADER' | 'USER'
export type UserStatus = 'ACTIVE' | 'INACTIVE' | 'LOCKED'
export type ContractStatus = 'ACTIVE' | 'CANCELLED'
export type PayrollPolicy = 'DEPARTMENT_HEAD' | 'LEADER' | 'PERCENT_60' | 'PERCENT_50' | 'PERCENT_45' | 'BASE_PLUS_30' | 'BASE_PLUS_25'

export interface PayrollPeriod {
  id: number
  periodStart: string
  periodEndExclusive: string
  version: number
  configurationRevision: number
  currentRunId: number | null
  currentRevision: number | null
  calculatedAt: string | null
  needsRecalculation: boolean
  automaticallySavedAt?: string | null
}
export interface PayrollCurrentPeriod { id: number | null; periodStart: string; periodEndExclusive: string }
export interface PayrollMember {
  id: number; userId: number; username: string; fullName: string; teamId: number | null; teamName: string | null
  role: Role; policy: PayrollPolicy | null; baseSalaryInput: string | null; included: boolean; note: string | null
}
export interface PayrollRun {
  id: number; periodId: number; revision: number; configurationRevision: number; ruleSetVersion: string
  departmentRevenue: string | null; departmentDealCount: number | null; sourceFingerprint: string | null; calculatedBy: number | null; calculatedAt: string
}
export interface PayrollItem {
  id: number | null; runId: number | null; revision: number | null; userId: number; username: string; fullName: string
  teamId: number | null; teamName: string | null; role: Role; policy: PayrollPolicy; personalDealCount: number
  personalRevenue: string; teamRevenue: string | null; teamOtherRevenue: string | null; departmentRevenueBasis: string | null
  baseSalaryInput: string | null; baseSalaryApplied: string; baseSalaryReduction: string
  personalCommissionRate: string; personalCommissionAmount: string; teamBonusRate: string; teamBonusAmount: string
  teamBonusEligible: boolean; headTier: string | null; headRevenueBasis: string | null
  headCommissionRate: string; headCommissionAmount: string; totalSalary: string; calculatedAt: string
}
export interface PayrollSummary {
  period: PayrollPeriod; run: PayrollRun | null; revenue: string; dealCount: number; totalSalary: string; items: PayrollItem[]
}
export interface PayrollConfiguration { period: PayrollPeriod; members: PayrollMember[] }
export interface PayrollPreview {
  summary: PayrollSummary
  page: { content: PayrollItem[]; page: number; size: number; totalElements: number; totalPages: number; first: boolean; last: boolean }
  calculatedAt: string
  complete: boolean
}
export interface PayrollSourceStatus { periodId: number; currentRunId: number | null; changed: boolean; currentFingerprint: string }
export interface PayrollContractSource {
  contractId: number; ownerUserId: number; ownerName: string; teamId: number; teamName: string; address: string
  closedDate: string; status: ContractStatus; roomPrice: string; commission: string; discountAmount: string; revenue: string
}

export interface User {
  id: number
  username: string
  fullName: string
  email: string
  phone?: string
  avatarUrl?: string | null
  role: Role
  teamId: number | null
  status: UserStatus
  mustChangePassword?: boolean
  version?: number | null
}

export interface UserManagementPayload {
  fullName: string
  email: string
  phone?: string
  role: Role
  teamId: number | null
  expectedVersion: number
}

export interface UserSummary {
  id: number
  username: string
  fullName: string
  avatarUrl?: string | null
  role: Role
  teamId: number | null
}

export interface Team {
  id: number
  code: string
  name: string
  description: string
  status: 'ACTIVE' | 'INACTIVE'
  version?: number | null
  leaderUserId?: number | null
}

export interface Contract {
  id: number
  ownerUserId: number
  teamId: number
  address: string
  closedDate: string | null
  cleanDate: string | null
  roomPrice: number
  depositType: 'MONTH' | 'MONEY'
  deposit: number
  contractDuration: number
  source: string
  customerSupport: string
  commission: number
  discountAmount: number
  commissionCollected?: boolean
  note?: string | null
  revenue: number
  leaderShare: number | null
  version?: number | null
  ownerRoleAtClose?: Role | null
  roleSnapshotSource?: 'CAPTURED' | 'VERIFIED_LEGACY' | null
  ownerDisplayName?: string | null
  teamName?: string | null
  status: ContractStatus
}

export interface ContractOwnerOption {
  id: number
  username: string
  fullName: string
  email: string | null
  avatarUrl: string | null
  role: Role
  teamId: number
}

export interface ContractOwnerOptionPage {
  content: ContractOwnerOption[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  first: boolean
  last: boolean
}

export interface Shift {
  id: number
  code: string
  name: string
  startTime: string
  endTime: string
}

export interface ScheduleEntry {
  id: number
  shiftDefinitionId: number
  workDate: string
  note: string | null
  off?: boolean
  offChangedByUserId?: number | null
  offChangedAt?: string | null
}

export interface Schedule {
  id: number | null
  userId: number
  userFullName?: string | null
  userAvatarUrl?: string | null
  teamId: number | null
  weekStart: string
  entries: ScheduleEntry[]
  version?: number | null
}

export interface ScheduleTeamsOverview {
  weekStart: string
  teams: Array<{
    teamId: number | null
    teamName: string
    registeredMembers: number
    totalShifts: number
    days: Array<{ workDate: string; shiftDefinitionId: number; count: number }>
  }>
}

export interface ScheduleRegistrationWindow {
  weekStart: string
  opensAt: string | null
  closesAt: string | null
  open: boolean
}

export interface DashboardData {
  periodLabel: string
  revenue: number
  revenueChange: number | null
  contractsInPeriod: number
  activeContracts: number
  contractsChange: number | null
  staffScheduled: number
  staffTotal: number
  trend: Array<{ label: string; value: number }>
  todayShifts: Array<{
    shift: Shift
    scheduled: number
    total: number
    members: UserSummary[]
  }>
  teamPerformance: Array<{
    team: Team
    leader: UserSummary | null
    revenue: number
    contracts: number
    scheduled: number
    total: number
  }>
}

export interface TeamRevenueRow {
  teamId: number
  teamName: string
  teamStatus: 'ACTIVE' | 'INACTIVE'
  leader: UserSummary | null
  contractCount: number
  revenue: string
}

export interface TeamRevenueSummary {
  periodStart: string
  periodEndExclusive: string
  totalContracts: number
  totalRevenue: string
  teams: TeamRevenueRow[]
}

export interface TeamRevenueDetails {
  periodStart: string
  periodEndExclusive: string
  team: TeamRevenueRow
  members: Array<{ userId: number; fullName: string; contractCount: number; revenue: string }>
}

export interface DataResponse<T> {
  status: 'SUCCESS' | 'ERROR'
  code: string
  message: string
  path: string
  timestamp: string
  data: T | null
}

export interface AuditLog {
  id: number
  actorUserId: number | null
  action: string
  entityType: string
  entityId: number | null
  oldData: unknown
  newData: unknown
  requestId: string | null
  ipAddress: string | null
  userAgent: string | null
  createdAt: string
}

export interface DailyReport {
  id: number
  userId: number
  userFullName: string
  userAvatarUrl?: string | null
  username: string
  teamId: number
  teamName: string
  reportDate: string
  spamCount: number
  spamCommentCount: number
  postCount: number
  interactionCount: number
  appointmentCount: number
  closedCount: number
  version: number | null
  createdAt: string
  updatedAt: string
}

export interface DailyReportCurrent {
  reportDate: string
  serverNow: string
  opensAt: string
  closesAt: string
  canEdit: boolean
  report: DailyReport | null
}

export interface DailyReportOverview {
  reportDate: string
  teamId: number | null
  eligibleCount: number
  submittedCount: number
  missingCount: number
  spamCount: number
  spamCommentCount: number
  postCount: number
  interactionCount: number
  appointmentCount: number
  closedCount: number
}

export interface DailyReportSubmission {
  userId: number
  fullName: string
  avatarUrl?: string | null
  username: string
  teamId: number
  teamName: string
  submitted: boolean
  submittedAt: string | null
  reportId: number | null
}

export interface DailyReportPayload {
  spamCount: number
  spamCommentCount: number
  postCount: number
  interactionCount: number
  appointmentCount: number
  closedCount: number
  expectedVersion?: number | null
}

export interface NotificationItem {
  id: number
  type: string
  title: string
  body: string
  targetPath: string
  referenceDate: string | null
  read: boolean
  resolved: boolean
  createdAt: string
  readAt: string | null
}

export interface NotificationPreference {
  globalEnabled: boolean
  userEnabled: boolean
  effectiveEnabled: boolean
}
