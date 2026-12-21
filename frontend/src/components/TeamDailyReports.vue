<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import UserAvatar from '@/components/UserAvatar.vue'
import Button from 'primevue/button'
import Tag from 'primevue/tag'
import { getDailyReportOverview, listDailyReports, listDailyReportSubmissions } from '@/services/app-api'
import type { DailyReport, DailyReportOverview, DailyReportSubmission, Team } from '@/types'

const props = defineProps<{ team: Team; from: string; to: string }>()
const loading = ref(true)
const error = ref('')
const overview = ref<DailyReportOverview | null>(null)
const submissions = ref<DailyReportSubmission[]>([])
const reports = ref<DailyReport[]>([])
const rosterPage = ref(0)
const rosterTotalPages = ref(0)
const historyPage = ref(0)
const historyTotalPages = ref(0)
let sequence = 0
const fields = [
  { key: 'spamCount', label: 'Spam' }, { key: 'spamCommentCount', label: 'Spam comment' },
  { key: 'postCount', label: 'Bài đăng' }, { key: 'interactionCount', label: 'Tương tác' },
  { key: 'appointmentCount', label: 'Lịch hẹn' }, { key: 'closedCount', label: 'Chốt' }
] as const
const percent = computed(() => overview.value?.eligibleCount ? Math.round(overview.value.submittedCount / overview.value.eligibleCount * 100) : 0)
const dateLabel = (date: string) => new Date(`${date}T12:00:00+07:00`).toLocaleDateString('vi-VN', { timeZone: 'Asia/Ho_Chi_Minh' })
const timeLabel = (time: string | null) => time ? new Date(time).toLocaleTimeString('vi-VN', { timeZone: 'Asia/Ho_Chi_Minh', hour: '2-digit', minute: '2-digit' }) : '—'

async function load() {
  const current = ++sequence
  loading.value = true
  error.value = ''
  try {
    // Every query is scoped on the server; pagination is independent for every team.
    const [totals, roster, history] = await Promise.all([
      getDailyReportOverview(props.team.id),
      listDailyReportSubmissions(props.team.id, rosterPage.value, 20),
      listDailyReports({ teamId: props.team.id, from: props.from, to: props.to, page: historyPage.value, size: 20 })
    ])
    if (current !== sequence) return
    overview.value = totals
    submissions.value = roster.content
    rosterTotalPages.value = roster.totalPages
    reports.value = history.content
    historyTotalPages.value = history.totalPages
  } catch (cause: any) {
    if (current === sequence) error.value = cause?.message ?? 'Không thể tải báo cáo của team.'
  } finally { if (current === sequence) loading.value = false }
}

function movePage(kind: 'roster' | 'history', page: number) {
  const total = kind === 'roster' ? rosterTotalPages.value : historyTotalPages.value
  if (loading.value || page < 0 || page >= total) return
  if (kind === 'roster') rosterPage.value = page
  else historyPage.value = page
  void load()
}

watch(() => [props.team.id, props.from, props.to], () => {
  rosterPage.value = 0
  historyPage.value = 0
  void load()
}, { immediate: true })
</script>

<template>
  <section class="surface-card team-report-card" :data-team-id="team.id">
    <header class="team-report-heading"><div><h2><i class="pi pi-sitemap" /> {{ team.name }}</h2><p>Báo cáo riêng của team<span v-if="overview"> · {{ dateLabel(overview.reportDate) }}</span></p></div><Tag :value="team.status === 'ACTIVE' ? 'Đang hoạt động' : 'Ngừng hoạt động'" :severity="team.status === 'ACTIVE' ? 'info' : 'secondary'" /></header>
    <div v-if="loading" class="team-report-state" role="status"><i class="pi pi-spin pi-spinner" /> Đang tải báo cáo {{ team.name }}…</div>
    <div v-else-if="error" class="team-report-state team-report-error" role="alert">{{ error }} <Button label="Thử lại" text @click="load" /></div>
    <template v-else-if="overview">
      <div class="team-report-summary">
        <div class="team-report-submission"><span>Đã nộp hôm nay</span><strong>{{ overview.submittedCount }}<small> / {{ overview.eligibleCount }}</small></strong><div class="progress-bar"><span :style="{ width: `${percent}%` }" /></div><small>{{ percent }}% đã gửi · {{ overview.missingCount }} chưa gửi</small></div>
        <div v-for="field in fields" :key="field.key" class="team-report-stat"><span>{{ field.label }}</span><strong>{{ overview[field.key].toLocaleString('vi-VN') }}</strong></div>
      </div>
      <h3>Thành viên · trạng thái hôm nay</h3>
      <div v-if="submissions.length" class="team-report-roster">
        <div v-for="person in submissions" :key="person.userId" class="team-report-person"><UserAvatar :name="person.fullName" :avatar-url="person.avatarUrl" class="member-avatar" /><strong>{{ person.fullName }}</strong><Tag :value="person.submitted ? 'Đã gửi' : 'Chưa gửi'" :severity="person.submitted ? 'success' : 'warn'" rounded /><small v-if="person.submittedAt">{{ timeLabel(person.submittedAt) }}</small></div>
      </div>
      <p v-else class="team-report-empty">Team chưa có thành viên thuộc diện báo cáo.</p>
      <div v-if="rosterTotalPages > 1" class="team-report-pagination"><span>Thành viên · trang {{ rosterPage + 1 }} / {{ rosterTotalPages }}</span><div><Button icon="pi pi-chevron-left" aria-label="Trang thành viên trước" text :disabled="rosterPage === 0" @click="movePage('roster', rosterPage - 1)" /><Button icon="pi pi-chevron-right" aria-label="Trang thành viên sau" text :disabled="rosterPage + 1 >= rosterTotalPages" @click="movePage('roster', rosterPage + 1)" /></div></div>
      <div class="team-report-history-heading"><h3>Lịch sử báo cáo · {{ team.name }}</h3><small>{{ dateLabel(from) }} – {{ dateLabel(to) }}</small></div>
      <div v-if="reports.length" class="table-scroll team-report-history"><table><thead><tr><th>Ngày</th><th>Thành viên</th><th v-for="field in fields" :key="field.key">{{ field.label }}</th><th>Gửi lúc</th></tr></thead><tbody><tr v-for="report in reports" :key="report.id"><td>{{ dateLabel(report.reportDate) }}</td><td><strong>{{ report.userFullName }}</strong></td><td v-for="field in fields" :key="field.key">{{ report[field.key].toLocaleString('vi-VN') }}</td><td>{{ timeLabel(report.createdAt) }}</td></tr></tbody></table></div>
      <p v-else class="team-report-empty">Chưa có báo cáo của {{ team.name }} trong khoảng ngày này.</p>
      <div v-if="historyTotalPages > 1" class="team-report-pagination"><span>Lịch sử · trang {{ historyPage + 1 }} / {{ historyTotalPages }}</span><div><Button icon="pi pi-chevron-left" aria-label="Trang lịch sử trước" text :disabled="historyPage === 0" @click="movePage('history', historyPage - 1)" /><Button icon="pi pi-chevron-right" aria-label="Trang lịch sử sau" text :disabled="historyPage + 1 >= historyTotalPages" @click="movePage('history', historyPage + 1)" /></div></div>
    </template>
  </section>
</template>

<style scoped>
.team-report-card { min-width: 0; padding: 24px; }
.team-report-heading, .team-report-history-heading, .team-report-pagination { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
.team-report-heading { padding-bottom: 18px; border-bottom: 1px solid var(--tm-border-soft); }
.team-report-heading h2 { display: flex; align-items: center; gap: 10px; margin: 0; font-size: 18px; font-weight: 700; letter-spacing: -0.02em; }
.team-report-heading i { color: var(--tm-primary); font-size: 16px; }
.team-report-heading p, .team-report-card small { margin: 5px 0 0; color: var(--tm-muted); font-size: 12.5px; }
.team-report-summary { display: grid; grid-template-columns: minmax(190px, 1.4fr) repeat(6, minmax(72px, 1fr)); gap: 12px; margin: 20px 0; }
.team-report-submission { display: grid; gap: 8px; padding-right: 10px; }
.team-report-submission > span, .team-report-stat span { color: var(--tm-muted); font-size: 12px; font-weight: 600; }
.team-report-submission > strong { font-size: 28px; font-weight: 700; letter-spacing: -0.03em; font-variant-numeric: tabular-nums; }
.team-report-submission strong small { font-size: 16px; color: var(--tm-subtle); font-weight: 500; }
.team-report-stat { display: flex; flex-direction: column; justify-content: center; gap: 8px; padding: 15px 14px; border: 1px solid var(--tm-border); border-radius: 13px; background: linear-gradient(180deg, #ffffff 0%, #f8fafc 100%); box-shadow: var(--tm-shadow-xs); transition: transform 0.16s, border-color 0.16s; }
.team-report-stat:hover { transform: translateY(-2px); border-color: #c7d2fe; }
.team-report-stat strong { font-size: 20px; font-weight: 700; color: var(--tm-text); font-variant-numeric: tabular-nums; }
.team-report-card h3 { margin: 20px 0 12px; font-size: 14.5px; font-weight: 700; color: var(--tm-text); }
.team-report-roster { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); column-gap: 24px; }
.team-report-person { display: flex; align-items: center; gap: 10px; padding: 12px 4px; border-bottom: 1px solid var(--tm-border-soft); min-width: 0; }
.team-report-person strong { flex: 1; min-width: 0; overflow-wrap: anywhere; font-size: 13px; font-weight: 600; }
.team-report-empty, .team-report-state { padding: 20px 0; color: var(--tm-muted); font-size: 13px; }
.team-report-error { color: var(--tm-danger); }
.team-report-history-heading { margin-top: 18px; padding-top: 4px; border-top: 1px solid var(--tm-border-soft); }
.team-report-history table { width: 100%; border-collapse: collapse; text-align: left; font-size: 13px; }
.team-report-history th, .team-report-history td { padding: 12px 11px; border-bottom: 1px solid var(--tm-border-soft); white-space: nowrap; font-variant-numeric: tabular-nums; }
.team-report-history th { background: linear-gradient(180deg, #f8fafc 0%, #f1f5f9 100%); color: var(--tm-muted); font-size: 11.5px; font-weight: 700; text-transform: uppercase; letter-spacing: 0.04em; border-bottom: 1px solid var(--tm-border); }
.team-report-history tbody tr:hover { background: #f5f7ff; }
.team-report-pagination { margin-top: 12px; color: var(--tm-muted); font-size: 12px; }
@media (max-width: 1200px) { .team-report-summary { grid-template-columns: repeat(3, minmax(0, 1fr)); } .team-report-submission { grid-column: 1 / -1; } }
@media (max-width: 640px) { .team-report-card { padding: 16px; } .team-report-roster { grid-template-columns: minmax(0, 1fr); } .team-report-summary { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
</style>
