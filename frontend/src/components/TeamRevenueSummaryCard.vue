<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import Button from 'primevue/button'
import Dialog from 'primevue/dialog'
import { getTeamRevenue, getTeamRevenueDetails, listContracts } from '@/services/app-api'
import { useAuthStore } from '@/stores/auth'
import { isAdminRole } from '@/utils/permissions'
import { currentRevenueMonth, formatTeamRevenueMoney, moveRevenueMonth, revenuePeriod } from '@/utils/revenue-period'
import { formatDate, formatMoney } from '@/utils/format'
import type { Contract, TeamRevenueDetails, TeamRevenueRow, TeamRevenueSummary } from '@/types'

const auth = useAuthStore()
const isAdmin = computed(() => isAdminRole(auth.user?.role))
const month = ref(currentRevenueMonth())
const summary = ref<TeamRevenueSummary | null>(null)
const loading = ref(true)
const error = ref('')
const selectedTeam = ref<TeamRevenueRow | null>(null)
const details = ref<TeamRevenueDetails | null>(null)
const contracts = ref<Contract[]>([])
const detailLoading = ref(false)
const detailError = ref('')
const selectedMemberId = ref<number | null>(null)
const contractPage = ref(0)
const pageSize = 10
let loadSequence = 0
let detailSequence = 0
const dialogVisible = computed({ get: () => selectedTeam.value != null, set: (visible) => { if (!visible) closeDetails() } })
const rangeLabel = computed(() => summary.value ? `${formatDate(summary.value.periodStart)} – ${formatDate(revenuePeriod(summary.value.periodStart.slice(0, 7)).to)}` : '')
const memberName = computed(() => details.value?.members.find(member => member.userId === selectedMemberId.value)?.fullName)
const visibleContracts = computed(() => contracts.value.filter(contract => selectedMemberId.value == null || contract.ownerUserId === selectedMemberId.value))
const contractPages = computed(() => Math.ceil(visibleContracts.value.length / pageSize))
const contractRows = computed(() => visibleContracts.value.slice(contractPage.value * pageSize, (contractPage.value + 1) * pageSize))

function closeDetails() {
  ++detailSequence
  selectedTeam.value = null
  details.value = null
  contracts.value = []
}

async function load() {
  const sequence = ++loadSequence
  closeDetails()
  summary.value = null
  error.value = ''
  if (!isAdmin.value) { loading.value = false; return }
  loading.value = true
  try {
    const { from } = revenuePeriod(month.value)
    const result = await getTeamRevenue(from)
    if (sequence === loadSequence && isAdmin.value) summary.value = result
  } catch (cause: any) {
    if (sequence === loadSequence) error.value = cause?.message ?? 'Không thể tải doanh thu các team.'
  } finally { if (sequence === loadSequence) loading.value = false }
}

function changeMonth(offset: number) {
  try { month.value = moveRevenueMonth(month.value, offset) }
  catch { month.value = currentRevenueMonth() }
}

async function openDetails(team: TeamRevenueRow) {
  if (!summary.value || !isAdmin.value) return
  const sequence = ++detailSequence
  const start = summary.value.periodStart
  const range = revenuePeriod(start.slice(0, 7))
  selectedTeam.value = team
  selectedMemberId.value = null
  contractPage.value = 0
  details.value = null
  contracts.value = []
  detailError.value = ''
  detailLoading.value = true
  try {
    const [result, sources] = await Promise.all([
      getTeamRevenueDetails(team.teamId, start),
      listContracts({ teamId: team.teamId, from: range.from, to: range.to, status: 'ACTIVE' })
    ])
    if (sequence !== detailSequence || selectedTeam.value?.teamId !== team.teamId) return
    details.value = result
    contracts.value = sources
  } catch (cause: any) {
    if (sequence === detailSequence) detailError.value = cause?.message ?? 'Không thể tải chi tiết doanh thu.'
  } finally { if (sequence === detailSequence) detailLoading.value = false }
}

function selectMember(userId: number | null) {
  selectedMemberId.value = userId
  contractPage.value = 0
}

onMounted(load)
watch(month, load)
watch(isAdmin, load)
</script>

<template>
  <article v-if="isAdmin" class="surface-card team-revenue-summary" aria-labelledby="team-revenue-title">
    <header class="team-revenue-heading">
      <div><h2 id="team-revenue-title">Tổng doanh thu các team</h2><p>Kỳ kinh doanh từ ngày 6 đến hết ngày 5 tháng sau · theo ngày chốt hợp đồng.</p></div>
      <div class="team-revenue-controls">
        <Button icon="pi pi-chevron-left" aria-label="Tháng doanh thu trước" text @click="changeMonth(-1)" />
        <label>Tháng doanh thu<input v-model="month" type="month" min="1900-01" max="9998-12" aria-label="Tháng doanh thu team" /></label>
        <Button icon="pi pi-chevron-right" aria-label="Tháng doanh thu sau" text @click="changeMonth(1)" />
        <Button icon="pi pi-refresh" aria-label="Tải lại doanh thu team" outlined :loading="loading" @click="load" />
      </div>
    </header>
    <div v-if="loading" class="team-revenue-state" role="status"><i class="pi pi-spin pi-spinner" /> Đang tải doanh thu các team…</div>
    <div v-else-if="error" class="team-revenue-state team-revenue-error" role="alert">{{ error }} <Button label="Thử lại" text @click="load" /></div>
    <template v-else-if="summary">
      <div class="team-revenue-period"><span>{{ rangeLabel }}</span><small>{{ summary.teams.length }} team · Bấm tên team để xem chi tiết</small></div>
      <div class="team-revenue-table-scroll">
        <table class="team-revenue-table">
          <caption class="sr-only">Tổng doanh thu từng team và tổng phòng trong kỳ đang chọn</caption>
          <thead><tr><th scope="col">Team</th><th scope="col">Trưởng nhóm</th><th scope="col" class="numeric">Hợp đồng</th><th scope="col" class="numeric">Tổng doanh thu</th></tr></thead>
          <tbody>
            <tr v-for="team in summary.teams" :key="team.teamId" :data-team-id="team.teamId">
              <td><button class="team-revenue-name" :aria-label="`Xem doanh thu ${team.teamName}`" @click="openDetails(team)">{{ team.teamName }} <i class="pi pi-arrow-up-right" /></button><small v-if="team.teamStatus !== 'ACTIVE'" class="team-revenue-inactive">Ngừng hoạt động</small></td>
              <td>{{ team.leader?.fullName ?? 'Chưa gán' }}</td>
              <td class="numeric">{{ team.contractCount.toLocaleString('vi-VN') }}</td>
              <td class="numeric money">{{ formatTeamRevenueMoney(team.revenue) }}</td>
            </tr>
            <tr v-if="!summary.teams.length"><td colspan="4" class="team-revenue-state">Chưa có team trong hệ thống.</td></tr>
          </tbody>
          <tfoot><tr><th scope="row" colspan="2">Tổng phòng</th><td class="numeric" data-testid="team-total-contracts">{{ summary.totalContracts.toLocaleString('vi-VN') }}</td><td class="numeric money" data-testid="team-total-revenue">{{ formatTeamRevenueMoney(summary.totalRevenue) }}</td></tr></tfoot>
        </table>
      </div>
      <p class="team-revenue-note"><i class="pi pi-info-circle" /> Chỉ tính hợp đồng đang hoạt động có ngày chốt trong kỳ. Chưa thu hoa hồng vẫn được tính; hợp đồng đã hủy không tính.</p>
    </template>
  </article>

  <Dialog v-if="isAdmin" v-model:visible="dialogVisible" modal class="app-form-dialog team-revenue-dialog" :header="`Doanh thu · ${selectedTeam?.teamName ?? ''}`" :style="{ width: 'min(900px, 96vw)' }">
    <div v-if="detailLoading" class="team-revenue-state" role="status"><i class="pi pi-spin pi-spinner" /> Đang tải chi tiết…</div>
    <div v-else-if="detailError" class="team-revenue-state team-revenue-error" role="alert">{{ detailError }} <Button v-if="selectedTeam" label="Thử lại" text @click="openDetails(selectedTeam)" /></div>
    <div v-else-if="details" class="team-revenue-detail">
      <div class="team-revenue-detail-total"><div><span>{{ rangeLabel }}</span><strong>{{ formatTeamRevenueMoney(details.team.revenue) }}</strong></div><span>{{ details.team.contractCount }} hợp đồng</span></div>
      <h3>Doanh thu từng thành viên</h3>
      <div class="team-revenue-table-scroll"><table class="team-revenue-table team-member-revenue"><thead><tr><th>Thành viên</th><th class="numeric">Hợp đồng</th><th class="numeric">Doanh thu</th></tr></thead><tbody><tr v-for="member in details.members" :key="member.userId" :class="{ 'selected-member': selectedMemberId === member.userId }"><td><button class="team-revenue-name" @click="selectMember(member.userId)">{{ member.fullName }}</button></td><td class="numeric">{{ member.contractCount }}</td><td class="numeric money">{{ formatTeamRevenueMoney(member.revenue) }}</td></tr><tr v-if="!details.members.length"><td colspan="3" class="team-revenue-state">Team chưa có thành viên hoặc hợp đồng trong kỳ.</td></tr></tbody></table></div>
      <div class="team-revenue-source-heading"><h3>Hợp đồng nguồn<span v-if="memberName"> · {{ memberName }}</span></h3><Button v-if="selectedMemberId != null" label="Xem cả team" size="small" text @click="selectMember(null)" /></div>
      <div v-if="contractRows.length" class="team-revenue-sources"><article v-for="contract in contractRows" :key="contract.id"><div><strong>{{ contract.address }}</strong><small>{{ contract.ownerDisplayName ?? details.members.find(member => member.userId === contract.ownerUserId)?.fullName ?? '—' }} · Chốt {{ formatDate(contract.closedDate) }}</small></div><strong class="money">{{ formatMoney(contract.revenue) }}</strong></article></div>
      <p v-else class="team-revenue-state">Không có hợp đồng đang hoạt động trong kỳ này.</p>
      <div v-if="contractPages > 1" class="team-revenue-source-heading"><small>Trang {{ contractPage + 1 }} / {{ contractPages }}</small><div><Button icon="pi pi-chevron-left" aria-label="Trang hợp đồng trước" text :disabled="contractPage === 0" @click="contractPage--" /><Button icon="pi pi-chevron-right" aria-label="Trang hợp đồng sau" text :disabled="contractPage + 1 >= contractPages" @click="contractPage++" /></div></div>
    </div>
  </Dialog>
</template>

<style scoped>
.team-revenue-summary { min-width: 0; margin-top: 20px; padding: 24px; }
.team-revenue-heading, .team-revenue-controls, .team-revenue-period, .team-revenue-source-heading, .team-revenue-detail-total { display: flex; align-items: center; justify-content: space-between; gap: 14px; }
.team-revenue-heading { align-items: flex-start; flex-wrap: wrap; }
.team-revenue-heading h2 { margin: 0 0 6px; font-size: 18px; font-weight: 700; letter-spacing: -0.02em; color: var(--tm-text); }
.team-revenue-heading p, .team-revenue-period small, .team-revenue-note, .team-revenue-detail small { color: var(--tm-muted); font-size: 12.5px; line-height: 1.6; }
.team-revenue-heading p { margin: 0; }
.team-revenue-controls { gap: 8px; }
.team-revenue-controls label { display: grid; gap: 5px; color: var(--tm-muted); font-size: 11.5px; font-weight: 600; }
.team-revenue-controls input { box-sizing: border-box; min-width: 0; min-height: 40px; max-width: 175px; padding: 7px 11px; border: 1px solid var(--tm-border); border-radius: 10px; color: var(--tm-text); background: var(--tm-surface-subtle); font: inherit; font-size: 13px; transition: border-color 0.16s, box-shadow 0.16s, background 0.16s; }
.team-revenue-controls input:focus { outline: none; border-color: var(--tm-primary); background: #fff; box-shadow: 0 0 0 3px var(--tm-primary-ring); }
.team-revenue-period { flex-wrap: wrap; margin: 20px 0 14px; color: var(--tm-text-secondary); font-size: 13px; }
.team-revenue-table-scroll { min-width: 0; max-width: 100%; overflow-x: auto; }
.team-revenue-table { width: 100%; border-collapse: collapse; text-align: left; font-size: 13px; }
.team-revenue-table th, .team-revenue-table td { padding: 14px 13px; border-bottom: 1px solid var(--tm-border-soft); }
.team-revenue-table thead th { background: linear-gradient(180deg, #f8fafc 0%, #f1f5f9 100%); color: var(--tm-muted); font-size: 11.5px; font-weight: 700; text-transform: uppercase; letter-spacing: 0.04em; border-bottom: 1px solid var(--tm-border); white-space: nowrap; }
.team-revenue-table tbody tr { transition: background 0.14s; }
.team-revenue-table tbody tr:hover { background: #f5f7ff; }
.team-revenue-table tfoot { background: linear-gradient(90deg, #ecfdf5 0%, #f0fdf4 100%); font-weight: 700; }
.team-revenue-table tfoot td, .team-revenue-table tfoot th { border-bottom: 0; border-top: 2px solid #a7f3d0; color: var(--tm-success-dark); }
.team-revenue-table .numeric { text-align: right; white-space: nowrap; font-variant-numeric: tabular-nums; }
.team-revenue-table .money { font-weight: 700; }
.team-revenue-name { padding: 0; border: 0; background: none; color: var(--tm-primary-dark); cursor: pointer; text-align: left; font: inherit; font-weight: 600; transition: color 0.14s; }
.team-revenue-name:hover { color: var(--tm-primary); text-decoration: underline; }
.team-revenue-name:focus-visible { outline: 2px solid var(--tm-primary); outline-offset: 4px; border-radius: 3px; }
.team-revenue-name i { margin-left: 4px; font-size: 11px; }
.team-revenue-inactive { display: block; margin-top: 4px; color: var(--tm-subtle); font-size: 11px; }
.team-revenue-note { display: flex; align-items: baseline; gap: 8px; margin: 16px 0 0; }
.team-revenue-state { padding: 28px 12px; color: var(--tm-muted); font-size: 13px; }
.team-revenue-error { color: var(--tm-danger); }
.team-revenue-detail { min-width: 0; }
.team-revenue-detail h3 { font-size: 14.5px; font-weight: 700; margin: 20px 0 12px; }
.team-revenue-detail-total { padding: 20px; border: 1px solid #a7f3d0; border-radius: 14px; background: linear-gradient(135deg, #ecfdf5 0%, #eef2ff 100%); color: var(--tm-success-dark); }
.team-revenue-detail-total > div { display: grid; gap: 6px; }
.team-revenue-detail-total > div > span { color: var(--tm-muted); font-size: 12px; font-weight: 600; }
.team-revenue-detail-total strong { font-size: 26px; font-weight: 700; font-variant-numeric: tabular-nums; }
.selected-member { background: var(--tm-primary-soft); }
.team-revenue-sources { display: grid; gap: 10px; }
.team-revenue-sources article { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; padding: 14px; border: 1px solid var(--tm-border); border-radius: 12px; background: var(--tm-surface-subtle); font-size: 12.5px; transition: border-color 0.15s, background 0.15s; }
.team-revenue-sources article:hover { border-color: #c7d2fe; background: #fff; }
.team-revenue-sources article > div { display: grid; gap: 5px; min-width: 0; overflow-wrap: anywhere; }
.team-revenue-sources article > .money { flex-shrink: 0; font-weight: 700; color: var(--tm-primary-dark); }
.sr-only { position: absolute; width: 1px; height: 1px; padding: 0; overflow: hidden; clip: rect(0,0,0,0); white-space: nowrap; }
@media (max-width: 640px) { .team-revenue-summary { padding: 16px; } .team-revenue-controls { width: 100%; justify-content: flex-start; } .team-revenue-table { font-size: 12.5px; } .team-revenue-table th, .team-revenue-table td { padding: 12px 9px; } .team-revenue-sources article { flex-direction: column; } }
</style>
