import { getDashboard as mockDashboard, mockChangeMyPassword, mockLogin, mockLogout, mockMe, listContracts as mockContracts, listSchedules as mockSchedules, listTeams as mockTeams, listUsers as mockUsers, listAuditLogs as mockAuditLogs, mockShifts, saveMySchedule as mockSaveMySchedule, createContract as mockCreateContract, updateContract as mockUpdateContract, updateContractCommissionCollection as mockUpdateContractCommissionCollection, updateContractNote as mockUpdateContractNote, cancelContract as mockCancelContract, createTeam as mockCreateTeam, updateTeam as mockUpdateTeam, changeTeamStatus as mockChangeTeamStatus, assignTeamLeader as mockAssignTeamLeader, createUser as mockCreateUser, getUser as mockGetUser, manageUser as mockManageUser, updateUser as mockUpdateUser, mockUploadMyAvatar, mockRemoveMyAvatar, assignUser as mockAssignUser, changeUserStatus as mockChangeUserStatus, resetUserPassword as mockResetUserPassword, forceLogoutUser as mockForceLogoutUser, getMyDailyReport as mockGetMyDailyReport, saveMyDailyReport as mockSaveMyDailyReport, listDailyReports as mockListDailyReports, getDailyReportOverview as mockGetDailyReportOverview, listDailyReportSubmissions as mockListDailyReportSubmissions, exportDailyReports as mockExportDailyReports, listNotifications as mockListNotifications, getNotificationUnreadCount as mockGetNotificationUnreadCount, markNotificationRead as mockMarkNotificationRead, getNotificationPreference as mockGetNotificationPreference, setNotificationPreference as mockSetNotificationPreference, registerNotificationDevice as mockRegisterNotificationDevice, unregisterNotificationDevice as mockUnregisterNotificationDevice, mockGetCurrentPayrollPeriod, mockListPayrollPeriods, mockCreatePayrollPeriod, mockGetPayrollConfiguration, mockUpdatePayrollMember, mockCopyPayrollConfiguration, mockCalculatePayroll, mockGetPayrollSummary, mockListPayrollItems, mockListPayrollRuns, mockGetPayrollSourceStatus, mockExportPayroll, mockListPayrollContracts } from '@/mocks/api'
import { listContractOwners as mockListContractOwners } from '@/mocks/api'
import { getMySchedule as mockGetMySchedule, getScheduleTeamsOverview as mockGetScheduleTeamsOverview, exportSchedules as mockExportSchedules } from '@/mocks/api'
import { getScheduleRegistrationWindow as mockGetScheduleRegistrationWindow, getManagementSchedules as mockGetManagementSchedules } from '@/mocks/api'
import { updateScheduleEntryOff as mockUpdateScheduleEntryOff } from '@/mocks/api'
import { ensureCsrf, request } from '@/core/http/api-client'
import {
  realAssignTeamLeader,
  realAssignUser,
  realCancelContract,
  realChangeMyPassword,
  realChangeTeamStatus,
  realChangeUserStatus,
  realCreateContract,
  realCreateTeam,
  realCreateUser,
  realGetUser,
  realManageUser,
  realForceLogoutUser,
  realGetDashboard,
  realGetAssistantStatus,
  realGetAssistantConversation,
  realListContracts,
  realListContractOwners,
  realListAuditLogs,
  realListSchedules,
  realGetMySchedule,
  realGetScheduleRegistrationWindow,
  realGetManagementSchedules,
  realGetScheduleTeamsOverview,
  realExportSchedules,
  realListShifts,
  realListTeams,
  realListUsers,
  realLogin,
  realLogout,
  realLogoutAll,
  realMe,
  realResetUserPassword,
  realSaveMySchedule,
  realUpdateScheduleEntryOff,
  realSendAssistantChat,
  realUpdateContract,
  realUpdateContractCommissionCollection,
  realUpdateContractNote,
  realUpdateTeam,
  realUpdateUser,
  realUploadMyAvatar,
  realRemoveMyAvatar,
  realGetMyDailyReport,
  realSaveMyDailyReport,
  realListDailyReports,
  realGetDailyReportOverview,
  realListDailyReportSubmissions,
  realExportDailyReports,
  realListNotifications,
  realGetNotificationUnreadCount,
  realMarkNotificationRead,
  realGetNotificationPreference,
  realSetNotificationPreference,
  realRegisterNotificationDevice,
  realUnregisterNotificationDevice,
  realGetCurrentPayrollPeriod,
  realEnsureCurrentPayrollPeriod,
  realListPayrollPeriods,
  realCreatePayrollPeriod,
  realGetPayrollConfiguration,
  realSynchronizePayrollMembers,
  realUpdatePayrollMember,
  realCopyPayrollConfiguration,
  realCalculatePayroll,
  realGetPayrollSummary,
  realListPayrollItems,
  realListPayrollRuns,
  realGetPayrollSourceStatus,
  realExportPayroll
  ,realListPayrollContracts
} from './real-api'
import { mockEnsureCurrentPayrollPeriod, mockSynchronizePayrollMembers } from '@/mocks/api'
import { mockPreviewPayroll, mockListLivePayrollContracts } from '@/mocks/api'
import { realPreviewPayroll, realListLivePayrollContracts } from './real-api'
import { getTeamRevenue as mockGetTeamRevenue, getTeamRevenueDetails as mockGetTeamRevenueDetails } from '@/mocks/api'
import { realGetTeamRevenue, realGetTeamRevenueDetails } from './real-api'

// Development remains convenient with fixture data; production defaults to the real static-hosted API.
// Opt into mocks explicitly with VITE_USE_MOCKS=true for a deliberate review build.
const configuredMocks = import.meta.env.VITE_USE_MOCKS === 'true'
if (import.meta.env.PROD && configuredMocks) {
  throw new Error('VITE_USE_MOCKS=true is not allowed in a production build. Set VITE_USE_MOCKS=false.')
}
const useMocks = configuredMocks

export const apiMode = useMocks ? 'mock' : 'backend'
export const ensureAppCsrf = useMocks ? async () => undefined : ensureCsrf
export const login = useMocks ? mockLogin : realLogin
export const logout = useMocks ? mockLogout : realLogout
export const logoutAll = useMocks ? mockLogout : realLogoutAll
export const me = useMocks ? mockMe : realMe
export const getDashboard = useMocks ? mockDashboard : realGetDashboard
export const getTeamRevenue = useMocks ? mockGetTeamRevenue : realGetTeamRevenue
export const getTeamRevenueDetails = useMocks ? mockGetTeamRevenueDetails : realGetTeamRevenueDetails
export const listContracts = useMocks ? mockContracts : realListContracts
export const listTeams = useMocks ? mockTeams : realListTeams
export const listUsers = useMocks ? mockUsers : realListUsers
export const listContractOwners = useMocks ? mockListContractOwners : realListContractOwners
export const listAuditLogs = useMocks ? mockAuditLogs : realListAuditLogs
export const listSchedules = useMocks ? mockSchedules : realListSchedules
export const getMySchedule = useMocks ? mockGetMySchedule : realGetMySchedule
export const getScheduleRegistrationWindow = useMocks ? mockGetScheduleRegistrationWindow : realGetScheduleRegistrationWindow
export const getManagementSchedules = useMocks ? mockGetManagementSchedules : realGetManagementSchedules
export const getScheduleTeamsOverview = useMocks ? mockGetScheduleTeamsOverview : realGetScheduleTeamsOverview
export const exportSchedules = useMocks ? mockExportSchedules : realExportSchedules
export const listShifts = useMocks ? async () => mockShifts : realListShifts
export const createContract = useMocks ? mockCreateContract : realCreateContract
export const updateContract = useMocks ? mockUpdateContract : realUpdateContract
export const updateContractCommissionCollection = useMocks ? mockUpdateContractCommissionCollection : realUpdateContractCommissionCollection
export const updateContractNote = useMocks ? mockUpdateContractNote : realUpdateContractNote
export const cancelContract = useMocks ? mockCancelContract : realCancelContract
export const saveMySchedule = useMocks ? mockSaveMySchedule : realSaveMySchedule
export const updateScheduleEntryOff = useMocks ? mockUpdateScheduleEntryOff : realUpdateScheduleEntryOff
export const getAssistantStatus = useMocks ? async () => ({ enabled: false }) : realGetAssistantStatus
export const getAssistantConversation = useMocks ? async () => [] : realGetAssistantConversation
export const sendAssistantChat = useMocks
  ? async (_message: string, _requestId: string) => { throw new Error('Trợ lý lịch làm cần kết nối backend thật.') }
  : realSendAssistantChat
export const createTeam = useMocks ? mockCreateTeam : realCreateTeam
export const updateTeam = useMocks ? mockUpdateTeam : realUpdateTeam
export const changeTeamStatus = useMocks ? mockChangeTeamStatus : realChangeTeamStatus
export const assignTeamLeader = useMocks ? mockAssignTeamLeader : realAssignTeamLeader
export const createUser = useMocks ? mockCreateUser : realCreateUser
export const getUser = useMocks ? mockGetUser : realGetUser
export const manageUser = useMocks ? mockManageUser : realManageUser
export const updateUser = useMocks ? mockUpdateUser : realUpdateUser
export const uploadMyAvatar = useMocks ? mockUploadMyAvatar : realUploadMyAvatar
export const removeMyAvatar = useMocks ? mockRemoveMyAvatar : realRemoveMyAvatar
export const assignUser = useMocks ? mockAssignUser : realAssignUser
export const changeUserStatus = useMocks ? mockChangeUserStatus : realChangeUserStatus
export const resetUserPassword = useMocks ? mockResetUserPassword : realResetUserPassword
export const forceLogoutUser = useMocks ? mockForceLogoutUser : realForceLogoutUser
export const changeMyPassword = useMocks ? mockChangeMyPassword : realChangeMyPassword
export const getMyDailyReport = useMocks ? mockGetMyDailyReport : realGetMyDailyReport
export const saveMyDailyReport = useMocks ? mockSaveMyDailyReport : realSaveMyDailyReport
export const listDailyReports = useMocks ? mockListDailyReports : realListDailyReports
export const getDailyReportOverview = useMocks ? mockGetDailyReportOverview : realGetDailyReportOverview
export const listDailyReportSubmissions = useMocks ? mockListDailyReportSubmissions : realListDailyReportSubmissions
export const exportDailyReports = useMocks ? mockExportDailyReports : realExportDailyReports
export const listNotifications = useMocks ? mockListNotifications : realListNotifications
export const getNotificationUnreadCount = useMocks ? mockGetNotificationUnreadCount : realGetNotificationUnreadCount
export const markNotificationRead = useMocks ? mockMarkNotificationRead : realMarkNotificationRead
export const getNotificationPreference = useMocks ? mockGetNotificationPreference : realGetNotificationPreference
export const setNotificationPreference = useMocks ? mockSetNotificationPreference : realSetNotificationPreference
export const registerNotificationDevice = useMocks ? mockRegisterNotificationDevice : realRegisterNotificationDevice
export const unregisterNotificationDevice = useMocks ? mockUnregisterNotificationDevice : realUnregisterNotificationDevice
export const getCurrentPayrollPeriod = useMocks ? mockGetCurrentPayrollPeriod : realGetCurrentPayrollPeriod
export const ensureCurrentPayrollPeriod = useMocks ? mockEnsureCurrentPayrollPeriod : realEnsureCurrentPayrollPeriod
export const listPayrollPeriods = useMocks ? mockListPayrollPeriods : realListPayrollPeriods
export const createPayrollPeriod = useMocks ? mockCreatePayrollPeriod : realCreatePayrollPeriod
export const getPayrollConfiguration = useMocks ? mockGetPayrollConfiguration : realGetPayrollConfiguration
export const synchronizePayrollMembers = useMocks ? mockSynchronizePayrollMembers : realSynchronizePayrollMembers
export const updatePayrollMember = useMocks ? mockUpdatePayrollMember : realUpdatePayrollMember
export const copyPayrollConfiguration = useMocks ? mockCopyPayrollConfiguration : realCopyPayrollConfiguration
export const calculatePayroll = useMocks ? mockCalculatePayroll : realCalculatePayroll
export const savePayroll = calculatePayroll
export const previewPayroll = useMocks ? mockPreviewPayroll : realPreviewPayroll
export const listLivePayrollContracts = useMocks ? mockListLivePayrollContracts : realListLivePayrollContracts
export const getPayrollSummary = useMocks ? mockGetPayrollSummary : realGetPayrollSummary
export const listPayrollItems = useMocks ? mockListPayrollItems : realListPayrollItems
export const listPayrollRuns = useMocks ? mockListPayrollRuns : realListPayrollRuns
export const getPayrollSourceStatus = useMocks ? mockGetPayrollSourceStatus : realGetPayrollSourceStatus
export const exportPayroll = useMocks ? mockExportPayroll : realExportPayroll
export const listPayrollContracts = useMocks ? mockListPayrollContracts : realListPayrollContracts
export { request }
