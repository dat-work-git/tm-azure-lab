<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import UserAvatar from '@/components/UserAvatar.vue'
import Button from 'primevue/button'
import Select from 'primevue/select'
import { exportSchedules, getManagementSchedules, getMySchedule, getScheduleRegistrationWindow, getScheduleTeamsOverview, listSchedules, listShifts, listTeams, saveMySchedule, updateScheduleEntryOff } from '@/services/app-api'
import type { Schedule, ScheduleEntry, ScheduleRegistrationWindow, ScheduleTeamsOverview, Team, User } from '@/types'
import { apiMode } from '@/services/app-api'
import { addDays, formatDateOnly, parseDateOnly, startOfWeekMonday } from '@/utils/date'
import { hasScheduleEntry, toggleScheduleDay, toggleScheduleWeek } from '@/utils/schedule-draft'
import { buildRegisteredScheduleRows } from '@/utils/schedule-summary'
import { useAuthStore } from '@/stores/auth'
import { useToast } from 'primevue/usetoast'

const schedules = ref<Schedule[]>([])
const loading = ref(true)
const error = ref<string | null>(null)
const shifts = ref<import('@/types').Shift[]>([])
const teams = ref<Team[]>([])
const ALL_TEAMS = 'all'
const selectedTeamId = ref<number | typeof ALL_TEAMS | null>(null)
const teamOptions = computed(() => [{ id: ALL_TEAMS, name: 'Tất cả team' }, ...teams.value])
const overview = ref<ScheduleTeamsOverview | null>(null)
const teamDetails = ref<Record<string, Schedule[]>>({})
const expandedTeamIds = ref<Array<number | null>>([])
const detailLoading = ref<Record<string, boolean>>({})
const detailErrors = ref<Record<string, string>>({})
const ownSchedule = ref<Schedule | null>(null)
const draftEntries = ref<ScheduleEntry[]>([])
const dirty = ref(false)
const saving = ref(false)
const exporting = ref(false)
const updatingOff = ref(new Set<number>())
let loadSequence = 0
let viewSequence = 0
const auth = useAuthStore()
const toast = useToast()
const weekStart = ref(apiMode === 'mock' ? '2026-09-14' : formatDateOnly(startOfWeekMonday(new Date())))
const registrationWindow = ref<ScheduleRegistrationWindow>({ weekStart: weekStart.value, opensAt: null, closesAt: null, open: false })
const days = computed(() => Array.from({ length: 7 }, (_, index) => { const date = addDays(parseDateOnly(weekStart.value), index); return { iso: formatDateOnly(date), label: ['T2', 'T3', 'T4', 'T5', 'T6', 'T7', 'CN'][index], day: date.getDate() } }))
const canEdit = computed(() => ['USER', 'LEADER', 'ADMIN'].includes(auth.user?.role ?? ''))
const canSeeTeamColumn = computed(() => ['SYSTEM_ADMIN', 'DIRECTOR', 'ADMIN'].includes(auth.user?.role ?? ''))
const canExport = computed(() => canSeeTeamColumn.value || auth.user?.role === 'LEADER')
const canMarkOff = computed(() => ['ADMIN', 'SYSTEM_ADMIN'].includes(auth.user?.role ?? ''))
const isAllTeams = computed(() => canSeeTeamColumn.value && selectedTeamId.value === ALL_TEAMS)
const showSeparateEditor = computed(() => canEdit.value && canSeeTeamColumn.value &&
  (isAllTeams.value || selectedTeamId.value !== auth.user?.teamId))
const scheduleGroups = computed(() => {
  if (isAllTeams.value) return []
  const id = canSeeTeamColumn.value ? selectedTeamId.value as number | null : null
  if (canSeeTeamColumn.value && id == null) return []
  const group = { id, name: teams.value.find((team) => team.id === id)?.name ?? '', schedules: schedules.value }
  return [{ ...group, rows: buildRegisteredScheduleRows(group.schedules, [], shifts.value, days.value, teams.value) }]
})

function memberForSchedule(schedule: Schedule): Pick<User, 'id' | 'fullName' | 'teamId' | 'avatarUrl'> | null {
  return schedule.userFullName
    ? { id: schedule.userId, fullName: schedule.userFullName, teamId: schedule.teamId, avatarUrl: schedule.userAvatarUrl }
    : schedule.userId === auth.user?.id && auth.user
      ? { id: auth.user.id, fullName: auth.user.fullName, teamId: auth.user.teamId, avatarUrl: auth.user.avatarUrl }
      : null
}
function membersFor(groupSchedules: Schedule[], shiftId: number, date: string) {
  return groupSchedules.map((schedule) => ({ schedule, user: memberForSchedule(schedule) })).filter((item) => item.user && item.schedule.entries.some((entry) => entry.shiftDefinitionId === shiftId && entry.workDate === date && !entry.off)).map((item) => item.user as Pick<User, 'id' | 'fullName' | 'teamId' | 'avatarUrl'>)
}
function shiftLabel(shiftsForDay: string[]) { return shiftsForDay.map((shiftName) => shiftName.replace('Buổi ', '')).join(', ') }
function registeredDayLabel(day: { entries: Array<{ name: string; off: boolean }> }) {
  return day.entries.length ? day.entries.map((entry) => `${entry.name.replace('Buổi ', '')}${entry.off ? ' (OFF)' : ''}`).join(', ') : 'OFF'
}
function canEditGroup(groupId: number | null) {
  return canEdit.value && (!canSeeTeamColumn.value || groupId === auth.user?.teamId)
}
function shiftTotal(row: ScheduleTeamsOverview['teams'][number], code: string) {
  const shiftId = shifts.value.find((shift) => shift.code === code)?.id
  return row.days.filter((day) => day.shiftDefinitionId === shiftId).reduce((sum, day) => sum + day.count, 0)
}
function dayTotal(row: ScheduleTeamsOverview['teams'][number], date: string) {
  return row.days.filter((day) => day.workDate === date).reduce((sum, day) => sum + day.count, 0)
}
function teamKey(teamId: number | null) { return teamId == null ? 'management' : String(teamId) }
function detailRows(teamId: number | null) {
  return buildRegisteredScheduleRows(teamDetails.value[teamKey(teamId)] ?? [], [], shifts.value, days.value, teams.value)
}
async function loadTeamDetail(teamId: number | null, sequence = viewSequence) {
  const key = teamKey(teamId)
  if (teamDetails.value[key] || detailLoading.value[key]) return
  detailLoading.value[key] = true
  delete detailErrors.value[key]
  try {
    const result = teamId == null
      ? await getManagementSchedules(weekStart.value)
      : await listSchedules(weekStart.value, teamId)
    if (sequence === viewSequence) teamDetails.value[key] = result
  } catch (cause: any) {
    if (sequence === viewSequence) detailErrors.value[key] = cause?.message ?? 'Không thể tải lịch team'
  } finally {
    if (sequence === viewSequence) detailLoading.value[key] = false
  }
}
function toggleTeamDetail(teamId: number | null) {
  if (expandedTeamIds.value.includes(teamId)) {
    expandedTeamIds.value = expandedTeamIds.value.filter((id) => id !== teamId)
  } else {
    expandedTeamIds.value = [...expandedTeamIds.value, teamId]
    void loadTeamDetail(teamId)
  }
}
function toggleAllDetails() {
  const ids = overview.value?.teams.map((team) => team.teamId) ?? []
  if (expandedTeamIds.value.length === ids.length) expandedTeamIds.value = []
  else {
    expandedTeamIds.value = ids
    ids.forEach((id) => void loadTeamDetail(id))
  }
}
async function refreshScheduleView() {
  const expanded = [...expandedTeamIds.value]
  await loadView()
  if (isAllTeams.value && expanded.length) {
    expandedTeamIds.value = expanded
    await Promise.all(expanded.map((teamId) => loadTeamDetail(teamId)))
  }
}
async function markEntryOff(row: { scheduleId: number; version: number | null }, entryId: number, off: boolean) {
  if (!canMarkOff.value || row.version == null || updatingOff.value.has(entryId)) return
  updatingOff.value = new Set(updatingOff.value).add(entryId)
  try {
    await updateScheduleEntryOff(entryId, off, row.version)
    await refreshScheduleView()
    toast.add({ severity: 'success', summary: off ? 'Đã đánh dấu OFF' : 'Đã bỏ trạng thái OFF', detail: 'Lịch đã được cập nhật.', life: 2500 })
  } catch (cause: any) {
    toast.add({ severity: 'error', summary: 'Không thể cập nhật ca', detail: cause?.message ?? 'Vui lòng tải lại lịch.', life: 3500 })
    if (cause?.response?.status === 409) await refreshScheduleView()
  } finally {
    const next = new Set(updatingOff.value)
    next.delete(entryId)
    updatingOff.value = next
  }
}
async function loadView() {
  const sequence = ++viewSequence
  error.value = null
  loading.value = true
  teamDetails.value = {}
  expandedTeamIds.value = []
  detailLoading.value = {}
  detailErrors.value = {}
  try {
    if (isAllTeams.value) {
      const nextOverview = await getScheduleTeamsOverview(weekStart.value)
      if (sequence !== viewSequence) return
      overview.value = nextOverview
      schedules.value = []
    } else {
      const nextSchedules = await listSchedules(weekStart.value,
        canSeeTeamColumn.value && typeof selectedTeamId.value === 'number' ? selectedTeamId.value : undefined)
      if (sequence !== viewSequence) return
      schedules.value = nextSchedules
      overview.value = null
    }
  } catch (cause: any) {
    if (sequence !== viewSequence) return
    error.value = cause?.message ?? 'Không thể tải lịch làm'
    schedules.value = []
    overview.value = null
  } finally {
    if (sequence === viewSequence) loading.value = false
  }
}
async function load(selectRegistrationWeek = false) {
  const sequence = ++loadSequence
  ++viewSequence
  loading.value = true
  error.value = null
  try {
    const nextWindow = selectRegistrationWeek
      ? await getScheduleRegistrationWindow()
      : await getScheduleRegistrationWindow(weekStart.value)
    if (sequence !== loadSequence) return
    if (selectRegistrationWeek && nextWindow.open) weekStart.value = nextWindow.weekStart
    registrationWindow.value = selectRegistrationWeek && nextWindow.weekStart !== weekStart.value
      ? await getScheduleRegistrationWindow(weekStart.value) : nextWindow
    const teamsPromise = canSeeTeamColumn.value ? listTeams() : Promise.resolve([] as Team[])
    const ownPromise = canEdit.value ? getMySchedule(weekStart.value) : Promise.resolve(null)
    const [nextOwnSchedule, nextShifts, nextTeams] = await Promise.all([ownPromise, listShifts(), teamsPromise])
    if (sequence !== loadSequence) return
    ownSchedule.value = nextOwnSchedule
    shifts.value = nextShifts
    teams.value = nextTeams
    if (canSeeTeamColumn.value && selectedTeamId.value !== ALL_TEAMS &&
      !teams.value.some((team) => team.id === selectedTeamId.value)) selectedTeamId.value = teams.value[0]?.id ?? ALL_TEAMS
    draftEntries.value = [...(nextOwnSchedule?.entries ?? [])]
    dirty.value = false
    await loadView()
  } catch (cause: any) {
    if (sequence !== loadSequence) return
    schedules.value = []
    error.value = cause?.message ?? 'Không thể tải lịch làm'
  } finally { if (sequence === loadSequence) loading.value = false }
}
function selectTeam() { void loadView() }
function moveWeek(amount: number) {
  if (dirty.value && !window.confirm('Bạn có thay đổi lịch chưa lưu. Bỏ các thay đổi này?')) return
  weekStart.value = formatDateOnly(addDays(parseDateOnly(weekStart.value), amount * 7))
  void load()
}
function resetWeek() {
  if (dirty.value && !window.confirm('Bạn có thay đổi lịch chưa lưu. Bỏ các thay đổi này?')) return
  void load(true)
}
function reportedForWeek(shiftId: number) {
  return days.value.every((day) => hasScheduleEntry(draftEntries.value, shiftId, day.iso))
}
function reportedForDay(shiftId: number, date: string) {
  return hasScheduleEntry(draftEntries.value, shiftId, date)
}
function toggleDay(shiftId: number, date: string) {
  if (!canEdit.value || !registrationWindow.value.open || saving.value) return
  draftEntries.value = toggleScheduleDay(draftEntries.value, shiftId, date)
  dirty.value = true
}
function reportShift(shiftId: number) {
  if (!canEdit.value || !registrationWindow.value.open || saving.value) return
  draftEntries.value = toggleScheduleWeek(draftEntries.value, shiftId, days.value.map((day) => day.iso))
  dirty.value = true
}
async function saveSchedule() {
  if (!canEdit.value || !registrationWindow.value.open || !dirty.value || saving.value) return
  saving.value = true
  try {
    const saved = await saveMySchedule(
      weekStart.value,
      draftEntries.value.map(({ shiftDefinitionId, workDate, note }) => ({ shiftDefinitionId, workDate, note })),
      ownSchedule.value?.version
    )
    ownSchedule.value = saved
    draftEntries.value = [...saved.entries]
    dirty.value = false
    await loadView()
    toast.add({ severity: 'success', summary: 'Đã lưu lịch', detail: 'Lịch làm việc của bạn đã được cập nhật.', life: 2500 })
  } catch (cause: any) {
    toast.add({ severity: 'error', summary: 'Không thể lưu lịch', detail: cause?.message ?? 'Vui lòng thử lại.', life: 3500 })
  } finally {
    saving.value = false
  }
}
async function exportWeek() {
  if (!canExport.value || exporting.value) return
  exporting.value = true
  try {
    const teamId = canSeeTeamColumn.value
      ? typeof selectedTeamId.value === 'number' ? selectedTeamId.value : undefined
      : auth.user?.teamId ?? undefined
    const file = await exportSchedules(weekStart.value, teamId)
    const url = URL.createObjectURL(file)
    const link = document.createElement('a')
    link.href = url
    link.download = `lich-lam_${weekStart.value}_${days.value[6].iso}_${teamId == null ? 'tat-ca-team' : `team-${teamId}`}.${apiMode === 'mock' ? 'csv' : 'xlsx'}`
    link.click()
    setTimeout(() => URL.revokeObjectURL(url), 1000)
  } catch (cause: any) {
    toast.add({ severity: 'error', summary: 'Không thể xuất lịch', detail: cause?.message ?? 'Vui lòng thử lại.', life: 3500 })
  } finally { exporting.value = false }
}
const today = computed(() => apiMode === 'mock' ? '2026-09-17' : formatDateOnly(new Date()))
function handleAssistantScheduleUpdate(event: Event) {
  const detail = (event as CustomEvent<{ weekStart?: string }>).detail
  if (detail?.weekStart === weekStart.value) void load()
}
function vietnamDate(datetime: string | null) {
  if (!datetime) return ''
  const [year, month, day] = datetime.slice(0, 10).split('-')
  return `${day}/${month}/${year}`
}
onMounted(() => {
  void load(true)
  window.addEventListener('tm:schedule-updated', handleAssistantScheduleUpdate)
})
onUnmounted(() => window.removeEventListener('tm:schedule-updated', handleAssistantScheduleUpdate))
</script>

<template>
  <section>
    <div class="page-heading"><div><h1>Lịch làm</h1><p>Chọn các ngày và ca cần làm, sau đó lưu lịch một lần.</p></div><div class="page-heading-actions"><Button label="Tuần trước" icon="pi pi-chevron-left" outlined severity="secondary" :disabled="saving" @click="moveWeek(-1)" /><Button label="Tuần này" outlined :disabled="saving" @click="resetWeek" /><Button label="Tuần sau" icon="pi pi-chevron-right" icon-pos="right" outlined severity="secondary" :disabled="saving" @click="moveWeek(1)" /><Button v-if="canExport" :label="apiMode === 'mock' ? 'Xuất CSV' : 'Xuất Excel'" icon="pi pi-download" outlined severity="secondary" :loading="exporting" :disabled="loading" @click="exportWeek" /><Button v-if="canEdit" label="Lưu lịch" icon="pi pi-save" :disabled="!dirty || !registrationWindow.open" :loading="saving" @click="saveSchedule" /></div></div>
    <div v-if="loading" class="surface-card empty-page"><div><i class="pi pi-spin pi-spinner" /><h2>Đang tải lịch</h2></div></div>
    <div v-else-if="error" class="surface-card empty-page"><div><i class="pi pi-exclamation-triangle" /><h2>Không thể tải lịch</h2><p>{{ error }}</p><Button label="Thử lại" @click="load()" /></div></div>
    <template v-else>
      <div v-if="canEdit" class="schedule-registration-window" :class="{ open: registrationWindow.open }">
        <i :class="registrationWindow.open ? 'pi pi-clock' : 'pi pi-lock'" />
        <span v-if="registrationWindow.open">Đang mở đăng ký lịch tuần này, đến 12:00 thứ Hai {{ vietnamDate(registrationWindow.closesAt) }} (giờ Việt Nam).</span>
        <span v-else>Đăng ký lịch mở từ 00:00 Chủ nhật đến 12:00 thứ Hai {{ vietnamDate(registrationWindow.closesAt) }} (giờ Việt Nam).</span>
      </div>
      <div v-if="canSeeTeamColumn" class="surface-card schedule-team-toolbar">
        <label for="schedule-team-select">Team</label>
        <Select v-model="selectedTeamId" input-id="schedule-team-select" :options="teamOptions" option-label="name" option-value="id" placeholder="Chọn team" aria-label="Chọn team xem lịch" class="schedule-team-select" @update:model-value="selectTeam" />
      </div>
      <div class="week-strip surface-card"><div v-for="day in days" :key="day.iso" class="week-day" :class="{ today: day.iso === today }"><span>{{ day.label }}</span><strong>{{ day.day }}</strong></div></div>
      <section v-if="showSeparateEditor" class="schedule-team-section">
        <div class="team-section-heading"><h2>Lịch của tôi</h2></div>
        <div class="schedule-grid">
          <article v-for="shift in shifts" :key="shift.id" class="surface-card schedule-card">
            <div class="schedule-card-head"><div class="shift-icon" :class="{ night: shift.code === 'AFTERNOON' }"><i :class="shift.code === 'MORNING' ? 'pi pi-sun' : 'pi pi-moon'" /></div><div><h2>{{ shift.name }}</h2><p>{{ shift.startTime.slice(0, 5) }} – {{ shift.endTime.slice(0, 5) }}</p></div><Button :label="reportedForWeek(shift.id) ? 'Bỏ cả ca' : 'Chọn cả ca'" size="small" outlined :disabled="!registrationWindow.open || saving" @click="reportShift(shift.id)" /></div>
            <div class="schedule-days"><button v-for="day in days" :key="day.iso" type="button" class="schedule-day" :class="{ selected: reportedForDay(shift.id, day.iso) }" :disabled="!registrationWindow.open || saving" @click="toggleDay(shift.id, day.iso)"><span>{{ day.label }} {{ day.day }}</span><em>{{ reportedForDay(shift.id, day.iso) ? 'Đã chọn' : 'Chưa chọn' }}</em></button></div>
          </article>
        </div>
      </section>
      <section v-if="isAllTeams" class="schedule-team-section">
        <div class="team-section-heading"><h2>Lịch tất cả team</h2><Button :label="expandedTeamIds.length === (overview?.teams.length ?? 0) ? 'Thu gọn tất cả' : 'Mở tất cả'" text size="small" :disabled="!overview?.teams.length" @click="toggleAllDetails" /></div>
        <div v-if="overview?.teams.length" class="surface-card schedule-overview-card table-scroll desktop-team-overview">
          <table class="schedule-overview-table"><thead><tr><th>Team</th><th>Người đăng ký</th><th>Ca sáng</th><th>Ca chiều</th><th v-for="day in days" :key="day.iso">{{ day.label }} {{ day.day }}</th><th>Tổng ca</th></tr></thead>
            <tbody v-for="team in overview.teams" :key="teamKey(team.teamId)">
              <tr><td><button type="button" class="schedule-team-expand" :aria-expanded="expandedTeamIds.includes(team.teamId)" @click="toggleTeamDetail(team.teamId)"><i :class="expandedTeamIds.includes(team.teamId) ? 'pi pi-chevron-down' : 'pi pi-chevron-right'" /> {{ team.teamName }}</button></td><td>{{ team.registeredMembers }}</td><td>{{ shiftTotal(team, 'MORNING') }}</td><td>{{ shiftTotal(team, 'AFTERNOON') }}</td><td v-for="day in days" :key="day.iso">{{ dayTotal(team, day.iso) }}</td><td><strong>{{ team.totalShifts }}</strong></td></tr>
              <tr v-if="expandedTeamIds.includes(team.teamId)"><td :colspan="12" class="schedule-overview-detail">
                <div v-if="detailLoading[teamKey(team.teamId)]">Đang tải lịch team...</div>
                <div v-else-if="detailErrors[teamKey(team.teamId)]">{{ detailErrors[teamKey(team.teamId)] }} <Button label="Thử lại" text size="small" @click="loadTeamDetail(team.teamId)" /></div>
                <div v-else-if="!detailRows(team.teamId).length">Chưa có lịch nào được đăng ký trong tuần này.</div>
                <table v-else class="schedule-detail-table"><thead><tr><th>Thành viên</th><th v-for="day in days" :key="day.iso">{{ day.label }} {{ day.day }}</th><th>Ca đăng ký</th><th>OFF</th></tr></thead><tbody><tr v-for="row in detailRows(team.teamId)" :key="row.user.id"><td>{{ row.user.fullName }}</td><td v-for="day in row.days" :key="day.iso"><div v-if="day.entries.length" class="shift-chips"><span v-for="entry in day.entries" :key="entry.id" class="shift-chip" :class="{ off: entry.off }">{{ entry.name.replace('Buổi ', '') }}<b v-if="entry.off">OFF</b><button v-if="canMarkOff" type="button" class="off-toggle" :disabled="updatingOff.has(entry.id)" @click="markEntryOff(row, entry.id, !entry.off)">{{ entry.off ? 'Bỏ OFF' : 'OFF' }}</button></span></div><span v-else class="off-text">OFF</span></td><td>{{ row.total }}</td><td>{{ row.offTotal }}</td></tr></tbody></table>
              </td></tr>
            </tbody>
          </table>
        </div>
        <div v-if="overview?.teams.length" class="schedule-overview-mobile">
          <article v-for="team in overview.teams" :key="teamKey(team.teamId)" class="surface-card schedule-mobile-team-card">
            <button type="button" class="schedule-team-expand" :aria-expanded="expandedTeamIds.includes(team.teamId)" @click="toggleTeamDetail(team.teamId)"><i :class="expandedTeamIds.includes(team.teamId) ? 'pi pi-chevron-down' : 'pi pi-chevron-right'" /> {{ team.teamName }}</button>
            <div class="schedule-mobile-metrics"><span>{{ team.registeredMembers }} người đăng ký</span><span>{{ shiftTotal(team, 'MORNING') }} ca sáng</span><span>{{ shiftTotal(team, 'AFTERNOON') }} ca chiều</span><strong>{{ team.totalShifts }} ca</strong></div>
            <div class="schedule-mobile-days"><span v-for="day in days" :key="day.iso">{{ day.label }} {{ day.day }}<strong>{{ dayTotal(team, day.iso) }}</strong></span></div>
            <div v-if="expandedTeamIds.includes(team.teamId)" class="schedule-mobile-details">
              <div v-if="detailLoading[teamKey(team.teamId)]">Đang tải lịch team...</div>
              <div v-else-if="detailErrors[teamKey(team.teamId)]">{{ detailErrors[teamKey(team.teamId)] }} <Button label="Thử lại" text size="small" @click="loadTeamDetail(team.teamId)" /></div>
              <div v-else-if="!detailRows(team.teamId).length">Chưa có lịch nào được đăng ký trong tuần này.</div>
              <div v-for="row in detailRows(team.teamId)" v-else :key="row.user.id" class="schedule-mobile-member"><strong>{{ row.user.fullName }} · {{ row.total - row.offTotal }} ca · {{ row.offTotal }} OFF</strong><div v-for="day in row.days" :key="day.iso" class="mobile-off-day"><span>{{ day.label }}: {{ registeredDayLabel(day) }}</span><template v-if="canMarkOff"><button v-for="entry in day.entries" :key="entry.id" type="button" :disabled="updatingOff.has(entry.id)" @click="markEntryOff(row, entry.id, !entry.off)">{{ entry.off ? 'Bỏ OFF' : `OFF ${entry.name.replace('Buổi ', '')}` }}</button></template></div></div>
            </div>
          </article>
        </div>
        <div v-else class="surface-card chart-empty"><i class="pi pi-sitemap" /><span>Chưa có team trong hệ thống.</span></div>
      </section>
      <section v-for="group in scheduleGroups" :key="group.id ?? 'scope'" class="schedule-team-section" :data-team-id="group.id">
      <div v-if="canSeeTeamColumn" class="team-section-heading"><h2><i class="pi pi-sitemap" /> {{ group.name }}</h2><span>{{ group.rows.length }} người đã đăng ký</span></div>
      <div class="schedule-grid">
        <article v-for="shift in shifts" :key="shift.id" class="surface-card schedule-card"><div class="schedule-card-head"><div class="shift-icon" :class="{ night: shift.code === 'AFTERNOON' }"><i :class="shift.code === 'MORNING' ? 'pi pi-sun' : 'pi pi-moon'" /></div><div><h2>{{ shift.name }}</h2><p>{{ shift.startTime.slice(0, 5) }} – {{ shift.endTime.slice(0, 5) }}</p></div><Button v-if="canEditGroup(group.id)" :label="reportedForWeek(shift.id) ? 'Bỏ cả ca' : 'Chọn cả ca'" size="small" outlined :disabled="!registrationWindow.open || saving" @click="reportShift(shift.id)" /></div><div class="schedule-days"><button v-for="day in days" :key="day.iso" type="button" class="schedule-day" :class="{ selected: canEditGroup(group.id) && reportedForDay(shift.id, day.iso) }" :disabled="!canEditGroup(group.id) || !registrationWindow.open || saving" @click="toggleDay(shift.id, day.iso)"><span>{{ day.label }} {{ day.day }}</span><div v-if="membersFor(group.schedules, shift.id, day.iso).length" class="avatar-stack"><UserAvatar v-for="member in membersFor(group.schedules, shift.id, day.iso).slice(0, 4)" :key="member.id" :name="member.fullName" :avatar-url="member.avatarUrl" class="member-avatar" /><span v-if="membersFor(group.schedules, shift.id, day.iso).length > 4" class="avatar-more">+{{ membersFor(group.schedules, shift.id, day.iso).length - 4 }}</span></div><em v-else>Chưa có</em></button></div></article>
      </div>
      <article class="surface-card registered-schedule-card">
        <div class="card-heading"><div><h2 class="section-title">Lịch đã đăng ký<span v-if="canSeeTeamColumn"> · {{ group.name }}</span></h2><p>Danh sách thành viên đã đăng ký lịch trong tuần này.</p></div><span class="registered-count">{{ group.rows.length }} thành viên</span></div>
        <div v-if="group.rows.length" class="table-scroll registered-schedule-table desktop-registered-list">
          <table>
            <thead><tr><th>Thành viên</th><th v-if="canSeeTeamColumn">Team</th><th v-for="day in days" :key="day.iso">{{ day.label }}</th><th>Ca đăng ký</th><th>Ca OFF</th></tr></thead>
            <tbody><tr v-for="row in group.rows" :key="row.user.id"><td><div class="member-inline"><UserAvatar :name="row.user.fullName" :avatar-url="row.user.avatarUrl" class="member-avatar" /><strong>{{ row.user.fullName }}</strong></div></td><td v-if="canSeeTeamColumn">{{ row.teamName }}</td><td v-for="day in row.days" :key="day.iso"><div v-if="day.entries.length" class="shift-chips"><span v-for="entry in day.entries" :key="entry.id" class="shift-chip" :class="{ off: entry.off }">{{ entry.name.replace('Buổi ', '') }}<b v-if="entry.off">OFF</b><button v-if="canMarkOff" type="button" class="off-toggle" :disabled="updatingOff.has(entry.id)" :aria-label="entry.off ? 'Bỏ đánh dấu OFF' : 'Đánh dấu OFF'" @click="markEntryOff(row, entry.id, !entry.off)">{{ entry.off ? 'Bỏ OFF' : 'OFF' }}</button></span></div><span v-else class="off-text">OFF</span></td><td><strong>{{ row.total }}</strong></td><td><strong>{{ row.offTotal }}</strong></td></tr></tbody>
          </table>
        </div>
        <div v-if="group.rows.length" class="registered-mobile-list">
          <article v-for="row in group.rows" :key="row.user.id" class="registered-member-card"><div class="member-inline"><UserAvatar :name="row.user.fullName" :avatar-url="row.user.avatarUrl" class="member-avatar" /><div><strong>{{ row.user.fullName }}</strong><small v-if="canSeeTeamColumn">{{ row.teamName }}</small></div><b>{{ row.total - row.offTotal }} ca · {{ row.offTotal }} OFF</b></div><div class="registered-member-days"><div v-for="day in row.days" :key="day.iso"><span>{{ day.label }}</span><strong :class="{ 'off-text': day.entries.length === 0 || day.entries.some((entry) => entry.off) }">{{ registeredDayLabel(day) }}</strong><div v-if="canMarkOff && day.entries.length" class="mobile-off-actions"><button v-for="entry in day.entries" :key="entry.id" type="button" :disabled="updatingOff.has(entry.id)" @click="markEntryOff(row, entry.id, !entry.off)">{{ entry.off ? 'Bỏ OFF' : `OFF ${entry.name.replace('Buổi ', '')}` }}</button></div></div></div></article>
        </div>
        <div v-else class="chart-empty"><i class="pi pi-calendar" /><span>Chưa có lịch nào được đăng ký trong tuần này.</span></div>
      </article>
      </section>
      <div v-if="canSeeTeamColumn && !isAllTeams && !scheduleGroups.length" class="surface-card chart-empty"><i class="pi pi-sitemap" /><span>Chưa có team trong hệ thống.</span></div>
    </template>
  </section>
</template>

<style scoped>
.schedule-team-section { min-width: 0; margin-top: 24px; }
.team-section-heading { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 14px; }
.team-section-heading h2 { display: flex; align-items: center; gap: 10px; margin: 0; color: var(--tm-text); font-size: 18px; font-weight: 700; letter-spacing: -0.02em; }
.team-section-heading i { color: var(--tm-primary); font-size: 16px; }
.team-section-heading > span { color: var(--tm-muted); font-size: 12.5px; font-weight: 600; text-align: right; }
.schedule-team-toolbar { display: flex; align-items: center; gap: 14px; padding: 16px 20px; margin-bottom: 18px; }
.schedule-registration-window {
  display: flex;
  align-items: center;
  gap: 11px;
  padding: 13px 16px;
  margin-bottom: 18px;
  border: 1px solid #fde68a;
  border-left: 4px solid #f59e0b;
  border-radius: 13px;
  color: #92400e;
  background: linear-gradient(90deg, #fffbeb 0%, #ffffff 100%);
  font-size: 13px;
  font-weight: 500;
  box-shadow: var(--tm-shadow-xs);
}
.schedule-registration-window.open {
  border-color: #a7f3d0;
  border-left-color: var(--tm-success);
  color: var(--tm-success-dark);
  background: linear-gradient(90deg, #ecfdf5 0%, #ffffff 100%);
}
.schedule-registration-window i { flex: 0 0 auto; font-size: 16px; }
.schedule-team-toolbar > label { font-size: 13px; font-weight: 600; color: var(--tm-text); }
.schedule-team-select { width: 240px; max-width: 100%; }
.schedule-team-toolbar > small { color: var(--tm-muted); font-size: 12.5px; }
.schedule-overview-card { padding: 0; overflow: hidden; }
.schedule-overview-table, .schedule-detail-table { width: 100%; border-collapse: collapse; }
.schedule-overview-table th, .schedule-overview-table td, .schedule-detail-table th, .schedule-detail-table td {
  padding: 14px 13px;
  border-bottom: 1px solid var(--tm-border-soft);
  text-align: left;
  white-space: nowrap;
  font-size: 13px;
  font-variant-numeric: tabular-nums;
}
.schedule-overview-table th, .schedule-detail-table th {
  background: linear-gradient(180deg, #f8fafc 0%, #f1f5f9 100%);
  color: var(--tm-muted);
  font-size: 11.5px;
  font-weight: 700;
  text-transform: uppercase;
  letter-spacing: 0.04em;
  border-bottom: 1px solid var(--tm-border);
}
.schedule-team-expand { display: inline-flex; align-items: center; gap: 10px; padding: 4px 8px; border: 0; border-radius: 8px; background: transparent; color: var(--tm-text); font-weight: 700; cursor: pointer; transition: background 0.15s, color 0.15s; }
.schedule-team-expand:hover { background: var(--tm-primary-soft); color: var(--tm-primary-dark); }
.schedule-team-expand i { color: var(--tm-primary); font-size: 12px; }
.schedule-overview-detail { background: #f8faff; border-left: 3px solid var(--tm-primary); white-space: normal !important; }
.schedule-detail-table { background: #fff; border-radius: 12px; overflow: hidden; border: 1px solid var(--tm-border); }
.shift-chip.off { color: #be123c; background: var(--tm-danger-soft); border: 1px solid #fecdd3; }
.shift-chip b { margin-left: 5px; color: #be123c; font-size: 10px; }
.off-toggle, .mobile-off-actions button, .mobile-off-day button {
  margin-left: 6px;
  padding: 3px 8px;
  border: 1px solid #fecdd3;
  border-radius: 7px;
  color: #be123c;
  background: #fff;
  font-size: 11px;
  font-weight: 600;
  cursor: pointer;
  transition: background 0.15s, color 0.15s;
}
.off-toggle:hover:not(:disabled), .mobile-off-actions button:hover:not(:disabled), .mobile-off-day button:hover:not(:disabled) {
  background: var(--tm-danger);
  border-color: var(--tm-danger);
  color: #fff;
}
.off-toggle:disabled, .mobile-off-actions button:disabled, .mobile-off-day button:disabled { opacity: 0.55; cursor: wait; }
.off-text { color: #be123c; font-weight: 600; }
.mobile-off-actions, .mobile-off-day { display: flex; flex-wrap: wrap; align-items: center; gap: 4px; }
.mobile-off-actions button, .mobile-off-day button { margin-left: 0; }
.schedule-overview-mobile { display: none; }
@media (max-width: 900px) {
  .desktop-team-overview { display: none; }
  .schedule-overview-mobile { display: grid; gap: 12px; }
  .schedule-mobile-team-card { padding: 16px; }
  .schedule-mobile-metrics { display: flex; flex-wrap: wrap; gap: 8px 16px; margin-top: 12px; color: var(--tm-muted); font-size: 12px; }
  .schedule-mobile-metrics strong { color: var(--tm-text); }
  .schedule-mobile-days { display: grid; grid-template-columns: repeat(7, minmax(36px, 1fr)); gap: 4px; margin-top: 12px; }
  .schedule-mobile-days span { display: grid; gap: 4px; padding: 8px 2px; border-radius: 9px; background: var(--tm-surface); text-align: center; font-size: 11px; }
  .schedule-mobile-details { display: grid; gap: 8px; margin-top: 14px; border-top: 1px solid var(--tm-border-soft); padding-top: 12px; }
  .schedule-mobile-member { display: grid; gap: 4px; padding: 10px; border-radius: 10px; background: #f5f7ff; font-size: 12px; }
}
@media (max-width: 640px) {
  .schedule-registration-window { align-items: flex-start; }
  .schedule-team-toolbar { align-items: stretch; flex-direction: column; gap: 8px; padding: 16px; }
  .schedule-team-select { width: 100%; }
}
</style>
