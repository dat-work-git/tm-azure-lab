<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import UserAvatar from '@/components/UserAvatar.vue'
import Button from 'primevue/button'
import DatePicker from 'primevue/datepicker'
import FloatLabel from 'primevue/floatlabel'
import InputNumber from 'primevue/inputnumber'
import Message from 'primevue/message'
import Select from 'primevue/select'
import Tag from 'primevue/tag'
import { useToast } from 'primevue/usetoast'
import { apiMode, exportDailyReports, getDailyReportOverview, getMyDailyReport, listDailyReportSubmissions, listDailyReports, listTeams, saveMyDailyReport } from '@/services/app-api'
import { useAuthStore } from '@/stores/auth'
import type { DailyReport, DailyReportCurrent, DailyReportOverview, DailyReportSubmission, Team } from '@/types'
import { addDays, formatDateOnly, parseDateOnly } from '@/utils/date'
import TeamDailyReports from '@/components/TeamDailyReports.vue'
import { onlySelectedTeam, resolveSelectedTeam } from '@/utils/team-selection'

const auth = useAuthStore()
const toast = useToast()
const loading = ref(true)
const saving = ref(false)
const exporting = ref(false)
const error = ref<string | null>(null)
const current = ref<DailyReportCurrent | null>(null)
const overview = ref<DailyReportOverview | null>(null)
const submissions = ref<DailyReportSubmission[]>([])
const reports = ref<DailyReport[]>([])
const historyPage = ref(0)
const historyTotalPages = ref(0)
const teams = ref<Team[]>([])
const selectedTeamId = ref<number | null>(null)
const filterFrom = ref('')
const filterTo = ref('')
const filterError = ref<string | null>(null)
const appliedRange = ref({ from: '', to: '' })
let loadSequence = 0
const fields = [
  { key: 'spamCount', label: 'Spam', icon: 'pi pi-ban', tone: 'red' },
  { key: 'spamCommentCount', label: 'Spam comment', icon: 'pi pi-comments', tone: 'orange' },
  { key: 'postCount', label: 'Bài đăng', icon: 'pi pi-file-edit', tone: 'blue' },
  { key: 'interactionCount', label: 'Tương tác', icon: 'pi pi-chart-line', tone: 'purple' },
  { key: 'appointmentCount', label: 'Lịch hẹn', icon: 'pi pi-calendar', tone: 'green' },
  { key: 'closedCount', label: 'Chốt', icon: 'pi pi-check-circle', tone: 'teal' }
] as const
const form = reactive({ spamCount: 0, spamCommentCount: 0, postCount: 0, interactionCount: 0, appointmentCount: 0, closedCount: 0 })
const canManage = computed(() => ['SYSTEM_ADMIN', 'DIRECTOR', 'ADMIN', 'LEADER'].includes(auth.user?.role ?? ''))
const isAdmin = computed(() => ['SYSTEM_ADMIN', 'DIRECTOR', 'ADMIN'].includes(auth.user?.role ?? ''))
const canSubmit = computed(() => ['LEADER', 'USER'].includes(auth.user?.role ?? ''))
const teamOptions = computed(() => teams.value.map((team) => ({ label: team.name, value: team.id })))
const visibleTeams = computed(() => onlySelectedTeam(teams.value, selectedTeamId.value))
const filterFromDate = computed<Date | null>({
  get: () => filterFrom.value ? parseDateOnly(filterFrom.value) : null,
  set: (value) => { filterFrom.value = value ? formatDateOnly(value) : '' }
})
const filterToDate = computed<Date | null>({
  get: () => filterTo.value ? parseDateOnly(filterTo.value) : null,
  set: (value) => { filterTo.value = value ? formatDateOnly(value) : '' }
})
const submittedPercent = computed(() => overview.value?.eligibleCount ? Math.round((overview.value.submittedCount / overview.value.eligibleCount) * 100) : 0)
const reportWindowText = computed(() => {
  if (!current.value) return ''
  const open = new Intl.DateTimeFormat('vi-VN', { timeZone: 'Asia/Ho_Chi_Minh', hour: '2-digit', minute: '2-digit' }).format(new Date(current.value.opensAt))
  const close = new Intl.DateTimeFormat('vi-VN', { timeZone: 'Asia/Ho_Chi_Minh', hour: '2-digit', minute: '2-digit' }).format(new Date(current.value.closesAt))
  return `${open} – ${close} (giờ Việt Nam)`
})
const dateLabel = (date: string | null | undefined) => date ? new Intl.DateTimeFormat('vi-VN', { timeZone: 'Asia/Ho_Chi_Minh', dateStyle: 'short' }).format(new Date(`${date}T12:00:00+07:00`)) : '—'
const timeLabel = (date: string | null | undefined) => date ? new Intl.DateTimeFormat('vi-VN', { timeZone: 'Asia/Ho_Chi_Minh', hour: '2-digit', minute: '2-digit' }).format(new Date(date)) : ''

async function load() {
  const sequence = ++loadSequence
  loading.value = true
  error.value = null
  try {
    const tasks: Promise<unknown>[] = []
    if (canSubmit.value) tasks.push(getMyDailyReport().then((value) => { current.value = value; Object.assign(form, value.report ? { spamCount: value.report.spamCount, spamCommentCount: value.report.spamCommentCount, postCount: value.report.postCount, interactionCount: value.report.interactionCount, appointmentCount: value.report.appointmentCount, closedCount: value.report.closedCount } : { spamCount: 0, spamCommentCount: 0, postCount: 0, interactionCount: 0, appointmentCount: 0, closedCount: 0 }) }))
    if (isAdmin.value) {
      tasks.push(listTeams().then(async (value) => {
        if (sequence !== loadSequence) return
        teams.value = value
        selectedTeamId.value = resolveSelectedTeam(value, selectedTeamId.value)
        if (selectedTeamId.value != null) {
          const totals = await getDailyReportOverview(selectedTeamId.value)
          if (sequence === loadSequence) overview.value = totals
        } else overview.value = null
      }))
    } else if (canManage.value) {
      tasks.push(getDailyReportOverview(selectedTeamId.value).then((value) => { overview.value = value }))
      tasks.push(listDailyReportSubmissions(selectedTeamId.value, 0, 100).then((value) => { submissions.value = value.content }))
      tasks.push(listTeams().then((value) => { if (isAdmin.value) teams.value = value }))
    }
    await Promise.all(tasks)
    if (sequence !== loadSequence) return
    const today = current.value?.reportDate ?? overview.value?.reportDate ?? formatDateOnly(new Date())
    if (!filterFrom.value) filterFrom.value = formatDateOnly(addDays(parseDateOnly(today), -6))
    if (!filterTo.value) filterTo.value = today
    appliedRange.value = { from: filterFrom.value, to: filterTo.value }
    if (isAdmin.value) return
    const page = await listDailyReports({ from: filterFrom.value, to: filterTo.value, teamId: isAdmin.value ? selectedTeamId.value : undefined, page: historyPage.value, size: 50 })
    reports.value = page.content
    historyTotalPages.value = page.totalPages
  } catch (cause: any) {
    if (sequence === loadSequence) error.value = cause?.message ?? 'Không thể tải báo cáo ngày.'
  } finally {
    if (sequence === loadSequence) loading.value = false
  }
}

async function reloadHistory() {
  if (isAdmin.value) { appliedRange.value = { from: filterFrom.value, to: filterTo.value }; return }
  try {
    historyPage.value = 0
    const page = await listDailyReports({ from: filterFrom.value || undefined, to: filterTo.value || undefined,
      teamId: isAdmin.value ? selectedTeamId.value : undefined, page: historyPage.value, size: 50 })
    reports.value = page.content
    historyTotalPages.value = page.totalPages
  } catch (cause: any) { error.value = cause?.message ?? 'Không thể tải lịch sử báo cáo.' }
}

async function changeHistoryPage(page: number) {
  if (page < 0 || page >= historyTotalPages.value) return
  historyPage.value = page
  try {
    const result = await listDailyReports({ from: filterFrom.value || undefined, to: filterTo.value || undefined,
      teamId: isAdmin.value ? selectedTeamId.value : undefined, page, size: 50 })
    reports.value = result.content
  } catch (cause: any) { error.value = cause?.message ?? 'Không thể tải lịch sử báo cáo.' }
}


async function save() {
  if (!current.value?.canEdit || saving.value) return
  saving.value = true
  try {
    await saveMyDailyReport({ ...form, expectedVersion: current.value.report?.version ?? null })
    toast.add({ severity: 'success', summary: 'Đã lưu báo cáo', detail: 'Báo cáo ngày của bạn đã được cập nhật.', life: 2600 })
    await load()
  } catch (cause: any) {
    toast.add({ severity: 'error', summary: 'Không thể lưu báo cáo', detail: cause?.message ?? 'Vui lòng tải lại rồi thử lại.', life: 4000 })
    if (cause?.status === 409) await load()
  } finally { saving.value = false }
}

function validateDateFilter() {
  filterError.value = filterFrom.value && filterTo.value && filterFrom.value > filterTo.value
    ? 'Ngày bắt đầu không được sau ngày kết thúc.'
    : null
  return !filterError.value
}

async function applyDateFilter() {
  if (!validateDateFilter()) return
  await reloadHistory()
}

async function exportHistory() {
  if (isAdmin.value && selectedTeamId.value == null) return
  if (!filterFrom.value || !filterTo.value || !validateDateFilter()) return
  exporting.value = true
  try {
    const file = await exportDailyReports({ from: filterFrom.value, to: filterTo.value, teamId: isAdmin.value ? selectedTeamId.value : undefined })
    const link = document.createElement('a')
    const url = URL.createObjectURL(file)
    link.href = url
    link.download = apiMode === 'mock' ? `bao-cao-ngay-${filterFrom.value}-${filterTo.value}.csv` : `daily-reports-${filterFrom.value}-to-${filterTo.value}.xlsx`
    link.click()
    URL.revokeObjectURL(url)
  } catch (cause: any) { toast.add({ severity: 'error', summary: 'Không thể xuất báo cáo', detail: cause?.message ?? 'Vui lòng thử lại.', life: 3500 }) }
  finally { exporting.value = false }
}

function reportValue(report: DailyReport, key: typeof fields[number]['key']) { return report[key] }

onMounted(load)
</script>

<template>
  <section class="daily-reports-page">
    <div class="page-heading">
      <div><h1>Báo cáo ngày</h1></div>
      <Button v-if="canManage || canSubmit" label="Xuất Excel" icon="pi pi-download" outlined severity="secondary" :loading="exporting" :disabled="isAdmin && selectedTeamId == null" @click="exportHistory" />
    </div>

    <div v-if="loading" class="surface-card empty-page"><div><i class="pi pi-spin pi-spinner" /><h2>Đang tải báo cáo</h2></div></div>
    <Message v-else-if="error" severity="error" :closable="false" class="daily-report-error">{{ error }} <Button label="Thử lại" text @click="load" /></Message>
    <template v-else>
      <div v-if="canSubmit" class="daily-report-layout" :class="{ 'daily-report-layout-member': !canManage, 'daily-report-layout-leader': canManage }">
        <article class="surface-card daily-report-form-card">
          <div class="card-heading daily-report-heading">
            <div><div class="report-date-label"><i class="pi pi-calendar" /> Báo cáo ngày {{ dateLabel(current?.reportDate) }}</div><h2 class="section-title">Kết quả hôm nay</h2></div>
            <Tag v-if="current?.report" value="Đã gửi" severity="success" rounded />
            <Tag v-else value="Chưa gửi" severity="warn" rounded />
          </div>
          <Message :severity="current?.canEdit ? 'info' : 'warn'" :closable="false" class="report-window-message">
            <template v-if="current?.canEdit">Đang trong khung gửi báo cáo: <strong>{{ reportWindowText }}</strong>.</template>
            <template v-else>Khung gửi báo cáo là <strong>{{ reportWindowText }}</strong>. Bạn có thể xem báo cáo hiện tại, nhưng chưa thể lưu lúc này.</template>
          </Message>
          <div class="daily-report-metrics-grid">
            <div v-for="field in fields" :key="field.key" class="daily-report-metric" :class="`tone-${field.tone}`">
              <div class="daily-report-metric-icon"><i :class="field.icon" /></div>
              <FloatLabel variant="on"><InputNumber :input-id="`report-${field.key}`" v-model="form[field.key]" :min="0" :max="1000000" :use-grouping="false" :disabled="!current?.canEdit || saving" class="w-full" input-class="w-full" /><label :for="`report-${field.key}`">{{ field.label }}</label></FloatLabel>
            </div>
          </div>
          <div class="daily-report-form-footer"><Button :label="current?.report ? 'Cập nhật báo cáo' : 'Gửi báo cáo'" icon="pi pi-check" :disabled="!current?.canEdit" :loading="saving" @click="save" /></div>
        </article>

        <aside v-if="canManage && overview" class="daily-report-summary-column">
          <article class="surface-card daily-report-summary-card">
            <div class="card-heading"><div><h2 class="section-title">Tình hình nộp hôm nay</h2><p>{{ dateLabel(overview.reportDate) }}<span v-if="auth.user?.role === 'LEADER'"> · team của bạn</span></p></div><Select v-if="isAdmin" v-model="selectedTeamId" :options="teamOptions" option-label="label" option-value="value" aria-label="Lọc theo team" class="daily-report-team-filter" /></div>
            <div class="submission-score"><strong>{{ overview.submittedCount }}<small> / {{ overview.eligibleCount }}</small></strong><span>{{ submittedPercent }}% đã gửi</span></div>
            <div class="progress-bar submission-progress"><span :style="{ width: `${submittedPercent}%` }" /></div>
            <div class="report-summary-stats"><div v-for="field in fields" :key="field.key"><span>{{ field.label }}</span><strong>{{ overview[field.key].toLocaleString('vi-VN') }}</strong></div></div>
          </article>
        </aside>
        <article v-if="canManage && overview" class="surface-card daily-report-roster-card"><div class="card-heading"><div><h2 class="section-title">Thành viên trong phạm vi</h2></div><span class="registered-count">{{ submissions.length }} người</span></div>
          <div v-if="submissions.length" class="daily-report-roster">
            <div v-for="person in submissions" :key="person.userId" class="daily-report-roster-row"><UserAvatar :name="person.fullName" :avatar-url="person.avatarUrl" class="member-avatar" /><div class="daily-report-roster-person"><strong>{{ person.fullName }}</strong><small>{{ person.teamName }}</small></div><Tag :value="person.submitted ? 'Đã gửi' : 'Chưa gửi'" :severity="person.submitted ? 'success' : 'warn'" rounded /><small v-if="person.submittedAt" class="daily-report-submit-time">{{ timeLabel(person.submittedAt) }}</small></div>
          </div>
          <div v-else class="chart-empty"><i class="pi pi-users" /><span>Không có thành viên thuộc diện báo cáo.</span></div>
        </article>
      </div>

      <div v-if="isAdmin" class="admin-team-reports">
        <div class="surface-card daily-report-history-card">
          <div class="card-heading daily-report-history-heading"><div><h2 class="section-title">Báo cáo theo team</h2></div><Select v-model="selectedTeamId" :options="teamOptions" option-label="label" option-value="value" placeholder="Chọn team" aria-label="Lọc theo team" class="daily-report-team-filter" /><div class="daily-report-filters"><FloatLabel variant="on" class="daily-report-date-filter"><DatePicker input-id="team-report-from" v-model="filterFromDate" date-format="dd/mm/yy" show-icon :manual-input="false" :max-date="filterToDate ?? undefined" /><label for="team-report-from">Từ ngày</label></FloatLabel><FloatLabel variant="on" class="daily-report-date-filter"><DatePicker input-id="team-report-to" v-model="filterToDate" date-format="dd/mm/yy" show-icon :manual-input="false" :min-date="filterFromDate ?? undefined" /><label for="team-report-to">Đến ngày</label></FloatLabel><Button icon="pi pi-search" aria-label="Lọc báo cáo" outlined @click="applyDateFilter" /></div><small v-if="filterError" class="daily-report-filter-error" role="alert">{{ filterError }}</small></div>
        </div>
        <TeamDailyReports v-for="team in visibleTeams" :key="team.id" :team="team" :from="appliedRange.from" :to="appliedRange.to" />
        <div v-if="!visibleTeams.length" class="surface-card chart-empty"><i class="pi pi-sitemap" /><span>Chưa có team trong hệ thống.</span></div>
      </div>

      <article v-if="!isAdmin" class="surface-card daily-report-history-card">
        <div class="card-heading daily-report-history-heading"><div><h2 class="section-title">Lịch sử báo cáo</h2></div><div class="daily-report-filters"><FloatLabel variant="on" class="daily-report-date-filter"><DatePicker input-id="report-from" v-model="filterFromDate" date-format="dd/mm/yy" show-icon :manual-input="false" :max-date="filterToDate ?? undefined" /><label for="report-from">Từ ngày</label></FloatLabel><FloatLabel variant="on" class="daily-report-date-filter"><DatePicker input-id="report-to" v-model="filterToDate" date-format="dd/mm/yy" show-icon :manual-input="false" :min-date="filterFromDate ?? undefined" /><label for="report-to">Đến ngày</label></FloatLabel><Button icon="pi pi-search" aria-label="Lọc báo cáo" outlined @click="applyDateFilter" /></div><small v-if="filterError" class="daily-report-filter-error" role="alert">{{ filterError }}</small></div>
        <div v-if="reports.length" class="daily-report-history-table table-scroll"><table><thead><tr><th>Ngày</th><th>Nhân viên</th><th v-if="isAdmin || auth.user?.role === 'LEADER'">Team</th><th v-for="field in fields" :key="field.key">{{ field.label }}</th><th>Gửi lúc</th></tr></thead><tbody><tr v-for="report in reports" :key="report.id"><td><strong>{{ dateLabel(report.reportDate) }}</strong></td><td><div class="member-inline"><UserAvatar :name="report.userFullName" :avatar-url="report.userAvatarUrl" class="member-avatar" /><span>{{ report.userFullName }}</span></div></td><td v-if="isAdmin || auth.user?.role === 'LEADER'">{{ report.teamName }}</td><td v-for="field in fields" :key="field.key">{{ reportValue(report, field.key).toLocaleString('vi-VN') }}</td><td>{{ timeLabel(report.createdAt) }}</td></tr></tbody></table></div>
        <div v-else class="chart-empty daily-report-no-history"><i class="pi pi-inbox" /><span>Chưa có báo cáo trong khoảng ngày này.</span></div>
        <div v-if="historyTotalPages > 1" class="daily-report-pagination"><span>Trang {{ historyPage + 1 }} / {{ historyTotalPages }}</span><div><Button icon="pi pi-chevron-left" aria-label="Trang trước" text :disabled="historyPage === 0" @click="changeHistoryPage(historyPage - 1)" /><Button icon="pi pi-chevron-right" aria-label="Trang sau" text :disabled="historyPage + 1 >= historyTotalPages" @click="changeHistoryPage(historyPage + 1)" /></div></div>
      </article>
    </template>
  </section>
</template>

<style scoped>
.admin-team-reports { display: grid; gap: 24px; min-width: 0; }
.admin-team-reports .daily-report-history-heading { display: grid; grid-template-columns: max-content minmax(220px, 240px) minmax(0, 1fr); align-items: center; gap: 16px; margin-bottom: 0; }
.admin-team-reports .daily-report-history-heading > div:first-child { min-width: 0; }
.admin-team-reports .daily-report-team-filter { width: 100%; flex: initial; }
.admin-team-reports .daily-report-filters { width: min(100%, 430px); min-width: 0; grid-template-columns: repeat(2, minmax(140px, 1fr)) 42px; justify-self: end; }
.admin-team-reports .daily-report-filter-error { grid-column: 1 / -1; }

@media (max-width: 1200px) {
  .admin-team-reports .daily-report-history-heading { grid-template-columns: minmax(0, 1fr) minmax(200px, 240px); }
  .admin-team-reports .daily-report-filters { grid-column: 1 / -1; width: 100%; justify-self: stretch; }
}

@media (max-width: 560px) {
  .admin-team-reports .daily-report-history-heading { grid-template-columns: minmax(0, 1fr); }
  .admin-team-reports .daily-report-team-filter { max-width: none; }
}
</style>
