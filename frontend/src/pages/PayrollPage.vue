<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useAuthStore } from '@/stores/auth'
import { isAdminRole } from '@/utils/permissions'
import {
  previewPayroll, listLivePayrollContracts, ensureCurrentPayrollPeriod, exportPayroll, getCurrentPayrollPeriod, getPayrollConfiguration,
  getPayrollSummary, listPayrollContracts, listPayrollItems, listPayrollPeriods, listPayrollRuns,
  synchronizePayrollMembers, updatePayrollMember
} from '@/services/app-api'
import type { PayrollConfiguration, PayrollContractSource, PayrollCurrentPeriod, PayrollItem, PayrollPeriod, PayrollPolicy, PayrollRun, PayrollSummary } from '@/types'
import { formatPayrollMoney, formatPayrollPercent, formatContractCommission } from '@/utils/payroll-format'
import { hasPayrollMemberChanges, mergePayrollDrafts, payrollMemberDraft, type PayrollMemberDraft } from '@/utils/payroll-configuration'

const auth = useAuthStore()
const isAdmin = computed(() => isAdminRole(auth.user?.role))
const loading = ref(true)
const busy = ref(false)
const error = ref('')
const notice = ref('')
const periods = ref<PayrollPeriod[]>([])
const current = ref<PayrollCurrentPeriod | null>(null)
const selectedPeriodId = ref<number | null>(null)
const selectedRunId = ref<number | undefined>()
const summary = ref<PayrollSummary | null>(null)
const config = ref<PayrollConfiguration | null>(null)
const runs = ref<PayrollRun[]>([])
const previewAt = ref<string | null>(null)
const previewComplete = ref(true)
const isLive = computed(() => selectedRunId.value == null)
const draft = reactive<Record<number, PayrollMemberDraft>>({})
const configAction = ref<'synchronize' | number | null>(null)
const selectedItem = ref<PayrollItem | null>(null)
const contractSources = ref<PayrollContractSource[]>([])
const sourceLoading = ref(false)
const itemPage = ref<{ content: PayrollItem[]; page: number; size: number; totalElements: number; totalPages: number; first: boolean; last: boolean } | null>(null)
const contractSourcePage = ref(0)
const contractSourceTotal = ref(0)

const selectedPeriod = computed(() => periods.value.find((period) => period.id === selectedPeriodId.value) ?? null)
const visibleItems = computed(() => itemPage.value?.content ?? [])
const changedMembers = computed(() => config.value?.members.filter((member) => hasPayrollMemberChanges(member, draft[member.userId])) ?? [])
const includedCount = computed(() => config.value?.members.filter((member) => draft[member.userId]?.included).length ?? 0)
const unconfiguredCount = computed(() => config.value?.members.filter((member) => !draft[member.userId]?.policy).length ?? 0)
const roleLabels: Record<string, string> = { ADMIN: 'Admin', DIRECTOR: 'Giám đốc', SYSTEM_ADMIN: 'Quản trị hệ thống', LEADER: 'Trưởng nhóm', USER: 'Thành viên' }
const roleName = (role: string) => roleLabels[role] ?? role
const memberInitials = (name: string) => name.trim().split(/\s+/).slice(-2).map((word) => word[0]).join('').toUpperCase()
let periodLoadSequence = 0
let itemLoadSequence = 0
let sourceLoadSequence = 0
const policiesFor = (_role: string): Array<{ value: PayrollPolicy; label: string }> => [
    { value: 'DEPARTMENT_HEAD', label: 'Trưởng phòng' },
    { value: 'LEADER', label: 'Leader · 55% + thưởng team 2%' },
    { value: 'PERCENT_60', label: 'Hoa hồng 60%' },
    { value: 'PERCENT_50', label: 'Hoa hồng 50%' },
    { value: 'PERCENT_45', label: 'Hoa hồng 45%' },
    { value: 'BASE_PLUS_30', label: 'Lương cứng + 30%' },
    { value: 'BASE_PLUS_25', label: 'Lương cứng + 25%' }
  ]
const policyName = (policy: PayrollPolicy) => ({
  DEPARTMENT_HEAD: 'Trưởng phòng', LEADER: 'Leader · 55% + thưởng team', PERCENT_60: 'Hoa hồng 60%',
  PERCENT_50: 'Hoa hồng 50%', PERCENT_45: 'Hoa hồng 45%', BASE_PLUS_30: 'Lương cứng + 30%',
  BASE_PLUS_25: 'Lương cứng + 25%'
}[policy])
const headTierLabels: Record<string, string> = {
  UNDER_50M: 'Dưới 50 triệu',
  FROM_50M_TO_UNDER_100M: 'Từ 50 đến dưới 100 triệu',
  FROM_100M: 'Từ 100 triệu'
}
const headTierName = (tier: string | null) => headTierLabels[tier ?? ''] ?? 'Chưa xác định bậc'
const dateText = (date: string | null | undefined) => date ? new Date(`${date}T00:00:00`).toLocaleDateString('vi-VN') : '—'
function periodEndInclusive(exclusive: string) {
  const date = new Date(`${exclusive}T00:00:00Z`)
  date.setUTCDate(date.getUTCDate() - 1)
  return date.toISOString().slice(0, 10)
}
const timestampText = (date: string | null | undefined) => date ? new Date(date).toLocaleString('vi-VN') : 'Chưa tính'
const salaryMonth = (start: string) => `Lương tháng ${Number(start.slice(5, 7))}/${start.slice(0, 4)}`
const legacyPeriod = (start: string) => !start.endsWith('-06')

function messageOf(cause: unknown) {
  if (cause instanceof Error) return cause.message
  return 'Có lỗi khi tải dữ liệu bảng lương.'
}
function resetDrafts(members: PayrollConfiguration['members']) {
  Object.keys(draft).forEach((key) => delete draft[Number(key)])
  for (const member of members) draft[member.userId] = payrollMemberDraft(member)
}
function applyConfiguration(updated: PayrollConfiguration, savedUserId?: number) {
  const merged = mergePayrollDrafts(config.value?.members ?? [], updated.members, draft, savedUserId)
  config.value = updated
  Object.keys(draft).forEach((key) => delete draft[Number(key)])
  Object.assign(draft, merged)
}

async function loadResult(id: number, runId: number | undefined, page = 0) {
  if (runId == null) return previewPayroll(id, { page, size: 20 })
  const [result, items] = await Promise.all([getPayrollSummary(id, runId), listPayrollItems(id, { runId, page, size: 20 })])
  return { summary: result, page: items, calculatedAt: result.run?.calculatedAt ?? '', complete: true }
}

async function loadInitial() {
  loading.value = true; error.value = ''; notice.value = ''
  try {
    current.value = isAdmin.value ? await ensureCurrentPayrollPeriod() : await getCurrentPayrollPeriod()
    periods.value = await listPayrollPeriods()
    const currentPeriod = periods.value.find((period) => period.id === current.value?.id)
    selectedPeriodId.value = currentPeriod?.id ?? periods.value[0]?.id ?? null
    if (selectedPeriodId.value != null) await loadSelectedPeriod()
  } catch (cause) { error.value = messageOf(cause) }
  finally { loading.value = false }
}

async function loadSelectedPeriod() {
  const sequence = ++periodLoadSequence
  ++itemLoadSequence
  ++sourceLoadSequence
  if (selectedPeriodId.value == null) { summary.value = null; config.value = null; return }
  error.value = ''; notice.value = ''; selectedItem.value = null; itemPage.value = null
  const id = selectedPeriodId.value
  try {
    const [periodsResult, history] = await Promise.all([listPayrollPeriods(), listPayrollRuns(id)])
    if (sequence !== periodLoadSequence) return
    periods.value = periodsResult
    runs.value = history
    const freshPeriod = periodsResult.find((period) => period.id === id)
    const currentPeriod = freshPeriod?.periodStart === current.value?.periodStart
    selectedRunId.value = currentPeriod && !freshPeriod?.automaticallySavedAt ? undefined : freshPeriod?.currentRunId ?? undefined
    const runId = selectedRunId.value
    const [result, configuration] = await Promise.all([
      loadResult(id, runId),
      isAdmin.value ? getPayrollConfiguration(id) : Promise.resolve(null)
    ])
    if (sequence !== periodLoadSequence) return
    summary.value = result.summary
    config.value = configuration
    previewAt.value = result.calculatedAt
    previewComplete.value = result.complete
    itemPage.value = result.page
    if (configuration) resetDrafts(configuration.members)
  } catch (cause) {
    if (sequence === periodLoadSequence) { error.value = messageOf(cause); summary.value = null; config.value = null; itemPage.value = null }
  }
}

async function selectRun() {
  if (selectedPeriodId.value == null) return
  busy.value = true
  const id = selectedPeriodId.value
  const runId = selectedRunId.value
  const sequence = ++itemLoadSequence
  itemPage.value = null
  try {
    const result = await loadResult(id, runId)
    if (sequence !== itemLoadSequence || id !== selectedPeriodId.value || runId !== selectedRunId.value) return
    summary.value = result.summary; itemPage.value = result.page; previewAt.value = result.calculatedAt; previewComplete.value = result.complete; error.value = ''
  }
  catch (cause) { error.value = messageOf(cause) }
  finally { busy.value = false }
}

async function loadItemPage(pageNumber: number) {
  if (selectedPeriodId.value == null) return
  const id = selectedPeriodId.value
  const runId = selectedRunId.value
  const sequence = ++itemLoadSequence
  try {
    const result = await loadResult(id, runId, pageNumber)
    if (sequence === itemLoadSequence && id === selectedPeriodId.value && runId === selectedRunId.value) {
      itemPage.value = result.page; summary.value = result.summary; previewAt.value = result.calculatedAt; previewComplete.value = result.complete
    }
  } catch (cause) { error.value = messageOf(cause) }
}

async function synchronizeRoster() {
  if (!config.value || selectedPeriodId.value == null) return
  const before = new Set(config.value.members.map((member) => member.userId))
  busy.value = true; configAction.value = 'synchronize'; error.value = ''; notice.value = ''
  try {
    const updated = await synchronizePayrollMembers(selectedPeriodId.value, config.value.period.version)
    const added = updated.members.filter((member) => !before.has(member.userId)).length
    applyConfiguration(updated)
    periods.value = await listPayrollPeriods()
    if (isLive.value) await selectRun()
    notice.value = added ? 'Đã bổ sung ' + added + ' nhân sự vào kỳ này. Cấu hình đã lưu và các thay đổi chưa lưu được giữ nguyên.' : 'Danh sách đã đầy đủ, không có nhân sự cần bổ sung. Cấu hình được giữ nguyên.'
  } catch (cause) { error.value = messageOf(cause) }
  finally { busy.value = false; configAction.value = null }
}

async function saveMember(userId: number) {
  if (!config.value || selectedPeriodId.value == null) return
  const row = draft[userId]
  if (!row) return
  const member = config.value.members.find((member) => member.userId === userId)
  if (!member || !hasPayrollMemberChanges(member, row)) return
  if (row.included && !row.policy) { error.value = 'Chọn chính sách trước khi đưa nhân sự vào kỳ lương.'; return }
  if (row.included && ['BASE_PLUS_30', 'BASE_PLUS_25'].includes(row.policy) && !row.baseSalaryInput.trim()) { error.value = 'Nhập lương cứng cho đúng kỳ này.'; return }
  busy.value = true; configAction.value = userId; error.value = ''; notice.value = ''
  try {
    const updated = await updatePayrollMember(selectedPeriodId.value, userId, {
      policy: row.policy || null, baseSalaryInput: ['BASE_PLUS_30', 'BASE_PLUS_25'].includes(row.policy) && row.baseSalaryInput.trim() ? row.baseSalaryInput.trim() : null,
      included: row.included, note: row.note.trim() || null, expectedVersion: config.value.period.version
    })
    applyConfiguration(updated, userId)
    periods.value = await listPayrollPeriods()
    if (isLive.value) await selectRun()
    notice.value = 'Đã lưu cấu hình của ' + member.fullName + '. Lương các kỳ trước được giữ nguyên.'
  } catch (cause) { error.value = messageOf(cause) }
  finally { busy.value = false; configAction.value = null }
}

async function inspectItem(item: PayrollItem) {
  selectedItem.value = item; contractSources.value = []; contractSourcePage.value = 0; contractSourceTotal.value = 0; sourceLoading.value = true
  const sequence = ++sourceLoadSequence
  try {
    const result = item.id == null && selectedPeriodId.value != null
      ? await listLivePayrollContracts(selectedPeriodId.value, item.userId, 0, 20)
      : await listPayrollContracts(item.id!, 0, 20)
    if (sequence !== sourceLoadSequence || selectedItem.value?.id !== item.id) return
    contractSources.value = result.content; contractSourceTotal.value = result.totalElements
  }
  catch (cause) { error.value = messageOf(cause) }
  finally { sourceLoading.value = false }
}

async function loadContractSourcePage(pageNumber: number) {
  if (!selectedItem.value) return
  const itemId = selectedItem.value.id
  const sequence = ++sourceLoadSequence
  sourceLoading.value = true
  try {
    const result = itemId == null && selectedPeriodId.value != null
      ? await listLivePayrollContracts(selectedPeriodId.value, selectedItem.value.userId, pageNumber, 20)
      : await listPayrollContracts(itemId!, pageNumber, 20)
    if (sequence !== sourceLoadSequence || selectedItem.value?.id !== itemId) return
    contractSources.value = result.content; contractSourcePage.value = result.page; contractSourceTotal.value = result.totalElements
  } catch (cause) { error.value = messageOf(cause) }
  finally { sourceLoading.value = false }
}

async function downloadExport() {
  if (!selectedPeriodId.value) return
  busy.value = true; error.value = ''
  try {
    const file = await exportPayroll(selectedPeriodId.value, selectedRunId.value == null ? { live: true } : { runId: selectedRunId.value })
    const url = URL.createObjectURL(file); const link = document.createElement('a')
    link.href = url; link.download = `bang-luong-${selectedPeriod.value?.periodStart ?? selectedPeriodId.value}.xlsx`
    document.body.append(link); link.click(); link.remove(); URL.revokeObjectURL(url)
  } catch (cause) { error.value = messageOf(cause) }
  finally { busy.value = false }
}

onMounted(loadInitial)
</script>

<template>
  <section class="payroll-page">
    <div class="page-heading payroll-heading">
      <div><h1>Bảng lương</h1></div>
      <div class="payroll-actions">
        <label v-if="periods.length" class="period-select"><span>Kỳ lương</span>
          <select v-model.number="selectedPeriodId" :disabled="busy" @change="loadSelectedPeriod">
            <option v-for="period in periods" :key="period.id" :value="period.id">{{ salaryMonth(period.periodStart) }} · {{ dateText(period.periodStart) }} – {{ dateText(periodEndInclusive(period.periodEndExclusive)) }}{{ legacyPeriod(period.periodStart) ? ' (kỳ cũ)' : '' }}</option>
          </select>
        </label>
        <button v-if="summary" class="button-secondary" :disabled="busy" @click="selectRun"><i class="pi pi-refresh" aria-hidden="true" /> Tải lại</button>
        <button v-if="summary" class="button-secondary" :disabled="busy" @click="downloadExport"><i class="pi pi-download" aria-hidden="true" /> Xuất Excel</button>
      </div>
    </div>

    <div v-if="error" class="payroll-alert error"><i class="pi pi-exclamation-circle" /> {{ error }}</div>
    <div v-if="notice" class="payroll-alert success" role="status"><i class="pi pi-check-circle" /> {{ notice }}</div>
    <div v-if="loading" class="surface-card payroll-empty"><i class="pi pi-spin pi-spinner" /> Đang tải bảng lương…</div>

    <template v-else>
      <div v-if="!selectedPeriod && isAdmin" class="surface-card payroll-empty-state"><div class="empty-symbol"><i class="pi pi-wallet" /></div><h2>Chưa tải được kỳ lương hiện tại</h2><button class="button-secondary" @click="loadInitial">Tải lại</button></div>
      <div v-else-if="!selectedPeriod" class="surface-card payroll-empty-state"><div class="empty-symbol"><i class="pi pi-lock" /></div><h2>Chưa có bảng lương trong phạm vi của bạn</h2></div>

      <template v-else>
        <div v-if="isAdmin" class="surface-card period-tools">
          <div><strong>{{ salaryMonth(selectedPeriod.periodStart) }} · {{ dateText(selectedPeriod.periodStart) }} – {{ dateText(periodEndInclusive(selectedPeriod.periodEndExclusive)) }}{{ legacyPeriod(selectedPeriod.periodStart) ? ' · kỳ cũ' : '' }}</strong></div>
        </div>

        <div class="payroll-kpis">
          <article class="surface-card payroll-kpi"><span><i class="pi pi-chart-line blue" /> Doanh thu trong phạm vi</span><strong>{{ formatPayrollMoney(summary?.revenue) }}</strong></article>
          <article class="surface-card payroll-kpi"><span><i class="pi pi-wallet green" /> {{ isLive ? 'Lương tạm tính trong phạm vi' : 'Tổng lương đã lưu' }}</span><strong>{{ formatPayrollMoney(summary?.totalSalary) }}</strong></article>
          <article class="surface-card payroll-kpi"><span><i class="pi pi-calendar purple" /> Kỳ tính lương</span><strong>{{ dateText(selectedPeriod.periodStart) }} – {{ dateText(periodEndInclusive(selectedPeriod.periodEndExclusive)) }}</strong></article>
        </div>

        <div class="surface-card run-toolbar">
          <div><strong>{{ isLive ? 'Đang tính trực tiếp · chưa lưu' : 'Đang xem bản đã lưu' }}</strong></div>
          <label v-if="runs.length">Chế độ xem<select v-model="selectedRunId" :disabled="busy" @change="selectRun"><option v-if="!selectedPeriod.automaticallySavedAt" :value="undefined">Tính trực tiếp (mới nhất)</option><option v-for="run in runs" :key="run.id" :value="run.id">Bản lưu {{ run.revision }} · {{ timestampText(run.calculatedAt) }}</option></select></label>
        </div>
        <div v-if="isLive && !previewComplete" class="payroll-alert error" role="status"><i class="pi pi-exclamation-triangle" /> Kết quả tạm tính chưa đầy đủ: quản trị viên cần kiểm tra chính sách, lương cứng hoặc phân công nhân sự. Hệ thống không lưu kết quả thiếu cấu hình.</div>

        <section v-if="isAdmin && config" class="surface-card config-card" aria-labelledby="payroll-config-title" :aria-busy="busy">
          <div class="config-header">
            <div class="config-title">
              <span class="config-symbol" aria-hidden="true"><i class="pi pi-users" /></span>
              <div><h2 id="payroll-config-title">Nhân sự tính lương</h2></div>
            </div>
            <button type="button" class="button-secondary roster-button" :disabled="busy" @click="synchronizeRoster">
              <i :class="configAction === 'synchronize' ? 'pi pi-spin pi-spinner' : 'pi pi-sync'" aria-hidden="true" />
              {{ configAction === 'synchronize' ? 'Đang đồng bộ…' : 'Đồng bộ nhân sự' }}
            </button>
          </div>

          <div class="config-overview" aria-label="Tình trạng cấu hình nhân sự">
            <span><i class="pi pi-users" aria-hidden="true" /><strong>{{ config.members.length }}</strong> nhân sự</span>
            <span class="included-count"><span class="status-dot" /><strong>{{ includedCount }}</strong> tham gia tính lương</span>
            <span v-if="unconfiguredCount" class="unconfigured-count"><i class="pi pi-info-circle" aria-hidden="true" /><strong>{{ unconfiguredCount }}</strong> chưa chọn chính sách</span>
            <span v-if="changedMembers.length" class="unsaved-count"><i class="pi pi-pencil" aria-hidden="true" /><strong>{{ changedMembers.length }}</strong> chưa lưu</span>
          </div>
          <div class="table-scroll config-table-scroll">
            <table class="payroll-table config-table" aria-labelledby="payroll-config-title">
              <colgroup><col class="col-person" /><col class="col-role" /><col class="col-policy" /><col class="col-base" /><col class="col-included" /><col class="col-save" /></colgroup>
              <thead><tr><th scope="col">Nhân sự</th><th scope="col">Vai trò / Team</th><th scope="col">Chính sách lương</th><th scope="col">Lương cứng (₫)</th><th scope="col">Tính lương</th><th scope="col"><span class="visually-hidden">Thao tác</span></th></tr></thead>
              <tbody>
                <tr v-for="member in config.members" :key="member.userId" :class="{ 'has-changes': hasPayrollMemberChanges(member, draft[member.userId]) }">
                  <td class="config-person-cell">
                    <div class="config-person"><span class="config-avatar" aria-hidden="true">{{ memberInitials(member.fullName) }}</span><div><strong>{{ member.fullName }}</strong><small>{{ member.username }}</small><span v-if="hasPayrollMemberChanges(member, draft[member.userId])" class="draft-badge">Chưa lưu</span></div></div>
                  </td>
                  <td class="config-role-cell"><span class="config-role" :class="`role-${member.role.toLowerCase()}`">{{ roleName(member.role) }}</span><small>{{ member.teamName ?? 'Toàn phòng' }}</small></td>
                  <td data-label="Chính sách lương" class="config-policy-cell">
                    <select v-model="draft[member.userId].policy" :aria-label="`Chính sách lương của ${member.fullName}`" :aria-invalid="draft[member.userId].included && !draft[member.userId].policy ? true : undefined" :disabled="busy">
                      <option value="">Chọn chính sách</option><option v-for="option in policiesFor(member.role)" :key="option.value" :value="option.value">{{ option.label }}</option>
                    </select>
                    <small v-if="draft[member.userId].included && !draft[member.userId].policy" class="config-field-error">Chọn chính sách trước khi lưu.</small>
                  </td>
                  <td data-label="Lương cứng (₫)" class="config-base-cell">
                    <input v-if="['BASE_PLUS_30', 'BASE_PLUS_25'].includes(draft[member.userId].policy)" v-model="draft[member.userId].baseSalaryInput" :aria-label="`Lương cứng của ${member.fullName}`" :disabled="busy" inputmode="decimal" placeholder="Nhập số tiền" />
                    <span v-else class="base-not-required">{{ draft[member.userId].policy === 'DEPARTMENT_HEAD' ? 'Theo doanh thu' : 'Không áp dụng' }}</span>
                  </td>
                  <td data-label="Tính lương kỳ này" class="config-included-cell">
                    <label class="payroll-switch"><input v-model="draft[member.userId].included" type="checkbox" role="switch" :aria-label="`Tính lương cho ${member.fullName}`" :disabled="busy" /><span class="switch-track" aria-hidden="true" /><span class="switch-value">{{ draft[member.userId].included ? 'Có' : 'Không' }}</span></label>
                  </td>
                  <td class="config-save-cell"><button type="button" class="button-small member-save-button" :aria-label="`Lưu cấu hình của ${member.fullName}`" :disabled="busy || !hasPayrollMemberChanges(member, draft[member.userId])" @click="saveMember(member.userId)"><i :class="configAction === member.userId ? 'pi pi-spin pi-spinner' : 'pi pi-check'" aria-hidden="true" />{{ configAction === member.userId ? 'Đang lưu' : 'Lưu' }}</button></td>
                </tr>
                <tr v-if="!config.members.length"><td colspan="6" class="empty-inline">Chưa có nhân sự trong kỳ. Bấm “Đồng bộ nhân sự” để bổ sung.</td></tr>
              </tbody>
            </table>
          </div>

          <div class="config-footer">
            <div class="config-footer-copy"><strong v-if="changedMembers.length" class="unsaved-reminder">Còn {{ changedMembers.length }} nhân sự có thay đổi chưa lưu</strong><strong v-else>{{ includedCount }} nhân sự được chọn tính lương</strong></div>
          </div>
        </section>

        <div v-if="summary" class="surface-card result-card">
          <div class="card-heading"><div><h2>{{ isLive ? 'Lương tạm tính trong phạm vi' : 'Phiếu lương đã lưu' }}</h2></div></div>
          <div v-if="visibleItems.length" class="table-scroll"><table class="payroll-table result-table"><thead><tr><th>Nhân sự</th><th>Chính sách</th><th>Deal</th><th>Doanh thu cá nhân</th><th>Hoa hồng / thưởng</th><th>Tổng lương</th></tr></thead>
            <tbody><tr v-for="item in visibleItems" :key="item.userId" class="clickable-row" @click="inspectItem(item)"><td><strong>{{ item.fullName }}</strong><small>{{ item.teamName ?? item.role }}</small></td><td>{{ policyName(item.policy) }}</td><td>{{ item.personalDealCount }}</td><td>{{ formatPayrollMoney(item.personalRevenue) }}</td>
              <td><span v-if="item.policy === 'DEPARTMENT_HEAD'">Bậc {{ headTierName(item.headTier) }}<small>Lương {{ formatPayrollMoney(item.baseSalaryApplied) }} + {{ formatPayrollPercent(item.headCommissionRate) }} phần vượt ngưỡng = {{ formatPayrollMoney(item.headCommissionAmount) }}</small></span>
                <span v-else>{{ formatPayrollPercent(item.personalCommissionRate) }} · {{ formatPayrollMoney(item.personalCommissionAmount) }}<small v-if="item.teamBonusEligible">Thưởng team {{ formatPayrollMoney(item.teamBonusAmount) }}</small><small v-if="item.baseSalaryReduction !== '0.00'">Giảm lương cứng {{ formatPayrollMoney(item.baseSalaryReduction) }} (dưới 2 deal)</small></span></td>
              <td class="total-money">{{ formatPayrollMoney(item.totalSalary) }}</td></tr></tbody></table></div>
          <div v-if="itemPage && itemPage.totalPages > 1" class="payroll-pagination"><span>{{ itemPage.totalElements }} phiếu · trang {{ itemPage.page + 1 }}/{{ itemPage.totalPages }}</span><div><button class="button-small" :disabled="itemPage.first || busy" @click="loadItemPage(itemPage.page - 1)">Trước</button><button class="button-small" :disabled="itemPage.last || busy" @click="loadItemPage(itemPage.page + 1)">Sau</button></div></div>
          <div v-if="!visibleItems.length" class="empty-inline">Không có phiếu lương trong phạm vi tài khoản.</div>
          <div class="result-footnote"><i class="pi pi-shield" /> {{ isLive ? 'Số liệu được tính từ hợp đồng và cấu hình hiện tại; xem/tải lại không tạo bản lưu.' : 'Đang đọc bản lưu đã chọn; sửa hợp đồng không ghi đè bản này.' }} Dữ liệu được giới hạn theo vai trò.</div>
        </div>
        <div v-else-if="isAdmin" class="surface-card payroll-empty"><i class="pi pi-info-circle" /> Lưu cấu hình nhân sự để xem lương tạm tính. Không cần bấm tính lương.</div>
      </template>
    </template>

    <div v-if="selectedItem" class="payroll-backdrop" @click.self="selectedItem = null">
      <aside class="payroll-drawer surface-card"><button class="drawer-close" aria-label="Đóng" @click="selectedItem = null"><i class="pi pi-times" /></button>
        <span class="eyebrow">{{ selectedItem.runId == null ? 'LƯƠNG TẠM TÍNH · CHƯA LƯU' : 'PHIẾU LƯƠNG · BẢN LƯU ' + selectedItem.revision }}</span><h2>{{ selectedItem.fullName }}</h2><p>{{ policyName(selectedItem.policy) }} · {{ selectedItem.teamName ?? 'Toàn phòng' }}</p>
        <div class="breakdown-grid"><div><span>Doanh thu cá nhân</span><strong>{{ formatPayrollMoney(selectedItem.personalRevenue) }}</strong></div><div><span>Số deal hợp lệ</span><strong>{{ selectedItem.personalDealCount }}</strong></div>
          <template v-if="selectedItem.policy === 'DEPARTMENT_HEAD'"><div><span>Doanh thu toàn phòng (D)</span><strong>{{ formatPayrollMoney(selectedItem.departmentRevenueBasis) }}</strong></div><div><span>Bậc áp dụng</span><strong>{{ headTierName(selectedItem.headTier) }}</strong></div><div><span>Lương cứng theo bậc</span><strong>{{ formatPayrollMoney(selectedItem.baseSalaryApplied) }}</strong></div><div><span>{{ formatPayrollPercent(selectedItem.headCommissionRate) }} phần vượt ngưỡng</span><strong>{{ formatPayrollMoney(selectedItem.headCommissionAmount) }}</strong></div></template>
          <template v-else><div><span>Lương cứng đầu vào</span><strong>{{ formatPayrollMoney(selectedItem.baseSalaryInput) }}</strong></div><div><span>Lương cứng áp dụng</span><strong>{{ formatPayrollMoney(selectedItem.baseSalaryApplied) }}</strong></div>
          <div><span>Hoa hồng cá nhân · {{ formatPayrollPercent(selectedItem.personalCommissionRate) }}</span><strong>{{ formatPayrollMoney(selectedItem.personalCommissionAmount) }}</strong></div><div v-if="selectedItem.policy === 'LEADER'"><span>Doanh thu team / người khác</span><strong>{{ formatPayrollMoney(selectedItem.teamRevenue) }} / {{ formatPayrollMoney(selectedItem.teamOtherRevenue) }}</strong></div><div v-if="selectedItem.policy === 'LEADER'"><span>Ngưỡng thưởng team ≥ 30 triệu</span><strong>{{ selectedItem.teamBonusEligible ? 'Đạt' : 'Chưa đạt' }} · {{ formatPayrollMoney(selectedItem.teamBonusAmount) }}</strong></div><div v-else><span>Thưởng team · {{ formatPayrollPercent(selectedItem.teamBonusRate) }}</span><strong>{{ formatPayrollMoney(selectedItem.teamBonusAmount) }}</strong></div><div v-if="selectedItem.baseSalaryReduction !== '0.00'"><span>Giảm 50% lương cứng do dưới 2 deal</span><strong>{{ formatPayrollMoney(selectedItem.baseSalaryReduction) }}</strong></div></template>
          <div class="breakdown-total"><span>Tổng lương theo chính sách</span><strong>{{ formatPayrollMoney(selectedItem.totalSalary) }}</strong></div></div>
        <div class="source-heading"><h3>Hợp đồng làm căn cứ</h3><small>{{ sourceLoading ? 'Đang tải…' : `${contractSources.length} hợp đồng` }}</small></div>
        <div v-if="contractSources.length" class="source-list"><article v-for="contract in contractSources" :key="contract.contractId"><strong>#{{ contract.contractId }} · {{ contract.address }}</strong><small>{{ dateText(contract.closedDate) }} · {{ contract.ownerName }} · {{ contract.teamName }}</small><span>{{ formatPayrollMoney(contract.revenue) }}<small>Giá {{ formatPayrollMoney(contract.roomPrice) }} · HH {{ formatContractCommission(contract.commission) }} · giảm {{ formatPayrollMoney(contract.discountAmount) }}</small></span></article></div>
        <div v-else-if="!sourceLoading" class="empty-inline">Không có hợp đồng nguồn trong kỳ này.</div>
        <div v-if="contractSourceTotal > 20" class="payroll-pagination source-pagination"><span>{{ contractSourceTotal }} hợp đồng · trang {{ contractSourcePage + 1 }}/{{ Math.ceil(contractSourceTotal / 20) }}</span><div><button class="button-small" :disabled="contractSourcePage === 0 || sourceLoading" @click="loadContractSourcePage(contractSourcePage - 1)">Trước</button><button class="button-small" :disabled="(contractSourcePage + 1) * 20 >= contractSourceTotal || sourceLoading" @click="loadContractSourcePage(contractSourcePage + 1)">Sau</button></div></div>
        <p class="drawer-stamp">{{ selectedItem.runId == null ? 'Tạm tính lúc ' : 'Bản lưu lúc ' }}{{ timestampText(selectedItem.calculatedAt) }}. {{ selectedItem.runId == null ? 'Hợp đồng hủy sẽ bị loại khi tải lại số liệu.' : 'Bản lưu được giữ nguyên.' }}</p>
      </aside>
    </div>
  </section>
</template>

<style scoped>
.payroll-page { min-width: 0; grid-template-columns: minmax(0, 1fr); display: grid; gap: 18px; }
.payroll-page > * { min-width: 0; }
.payroll-heading { align-items: flex-end; }
.payroll-heading p { max-width: 760px; }
.payroll-actions { display: flex; align-items: flex-end; gap: 10px; flex-wrap: wrap; }
.period-select, .run-toolbar label { display: grid; gap: 5px; color: var(--tm-muted); font-size: 11.5px; font-weight: 600; }
.period-select select, .run-toolbar select, .config-table select, .config-table input, .create-period-row input {
  min-height: 40px;
  padding: 0 12px;
  border: 1px solid var(--tm-border);
  border-radius: 10px;
  background: #fff;
  color: var(--tm-text);
  font-size: 13px;
  transition: border-color 0.16s, box-shadow 0.16s;
}
.period-select select:focus, .run-toolbar select:focus, .create-period-row input:focus {
  outline: none;
  border-color: var(--tm-primary);
  box-shadow: 0 0 0 3px var(--tm-primary-ring);
}
.button-primary, .button-secondary, .button-small {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  min-height: 40px;
  padding: 0 16px;
  border: 1px solid transparent;
  border-radius: 11px;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  transition: background 0.16s, border-color 0.16s, transform 0.16s, box-shadow 0.16s;
}
.button-primary { background: var(--tm-primary-gradient); color: #fff; box-shadow: 0 6px 16px -4px rgb(79 70 229 / 0.45); }
.button-primary:hover:not(:disabled) { transform: translateY(-1px); box-shadow: 0 10px 22px -4px rgb(79 70 229 / 0.55); }
.button-secondary, .button-small { border-color: var(--tm-border); background: #fff; color: var(--tm-text-secondary); }
.button-secondary:hover:not(:disabled) { background: var(--tm-surface-subtle); border-color: #cbd5e1; color: var(--tm-text); }
.button-small { min-height: 34px; padding: 0 11px; color: var(--tm-primary-dark); }
.button-primary:disabled, .button-secondary:disabled, .button-small:disabled { opacity: 0.55; cursor: wait; }
.payroll-alert { display: flex; align-items: center; gap: 10px; padding: 13px 16px; border: 1px solid; border-left-width: 4px; border-radius: 12px; font-size: 13px; font-weight: 500; }
.payroll-alert.error { border-color: #fecdd3; border-left-color: var(--tm-danger); background: var(--tm-danger-soft); color: #be123c; }
.payroll-alert.success { border-color: #a7f3d0; border-left-color: var(--tm-success); background: var(--tm-success-soft); color: var(--tm-success-dark); }
.payroll-empty, .payroll-empty-state { padding: 26px; color: var(--tm-muted); }
.payroll-empty { display: flex; align-items: center; gap: 10px; }
.payroll-empty-state { text-align: center; padding: 54px 24px; }
.payroll-empty-state h2 { margin: 12px 0 8px; color: var(--tm-text); font-size: 20px; }
.payroll-empty-state p { max-width: 620px; margin: 0 auto 20px; color: var(--tm-muted); font-size: 13.5px; line-height: 1.65; }
.empty-symbol { width: 54px; height: 54px; margin: 0 auto; display: grid; place-items: center; border-radius: 16px; background: var(--tm-primary-gradient); color: #fff; font-size: 22px; box-shadow: 0 10px 22px -6px rgb(79 70 229 / 0.45); }
.create-period-row { display: flex; justify-content: center; align-items: flex-end; gap: 10px; }
.create-period-row label { display: grid; gap: 5px; text-align: left; color: var(--tm-muted); font-size: 11.5px; font-weight: 600; }
.create-period-row.compact { justify-content: flex-end; }
.period-tools, .run-toolbar { display: flex; justify-content: space-between; align-items: center; gap: 16px; padding: 16px 20px; }
.period-tools > div:first-child, .run-toolbar > div { display: grid; gap: 4px; }
.period-tools strong, .run-toolbar strong { font-size: 14px; font-weight: 700; color: var(--tm-text); }
.period-tools small, .run-toolbar small { color: var(--tm-muted); font-size: 12px; }

.payroll-kpis { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 18px; }
.payroll-kpi {
  position: relative;
  overflow: hidden;
  display: grid;
  gap: 8px;
  padding: 22px 24px;
  transition: transform 0.22s var(--tm-ease), box-shadow 0.22s var(--tm-ease), border-color 0.22s;
}
.payroll-kpi::before { content: ''; position: absolute; top: 0; left: 0; right: 0; height: 3.5px; background: var(--tm-primary-gradient); }
.payroll-kpi:nth-child(2)::before { background: linear-gradient(90deg, #059669, #34d399); }
.payroll-kpi:nth-child(3)::before { background: linear-gradient(90deg, #7c3aed, #a855f7); }
.payroll-kpi:hover { transform: translateY(-3px); border-color: #cbd5e1; box-shadow: var(--tm-shadow-md); }
.payroll-kpi span { display: flex; align-items: center; gap: 8px; color: var(--tm-muted); font-size: 12.5px; font-weight: 600; }
.payroll-kpi span i { font-size: 17px; }
.blue { color: var(--tm-primary); }
.green { color: var(--tm-success); }
.purple { color: #7c3aed; }
.payroll-kpi strong { font-size: 25px; font-weight: 700; letter-spacing: -0.03em; font-variant-numeric: tabular-nums; color: var(--tm-text); }
.payroll-kpi small { color: var(--tm-muted); font-size: 11.5px; }

.run-toolbar { flex-wrap: wrap; }
.stale-warning { color: #b45309 !important; }
.source-state { display: flex; align-items: center; gap: 7px; padding: 7px 13px; border: 1px solid #a7f3d0; border-radius: 999px; background: var(--tm-success-soft); color: var(--tm-success-dark); font-size: 11.5px; font-weight: 700; }
.source-state.changed { border-color: #fde68a; background: var(--tm-warning-soft); color: #b45309; }
.config-card, .result-card { padding: 24px; }
.card-heading { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; margin-bottom: 16px; }
.card-heading h2 { margin: 0 0 5px; font-size: 16.5px; font-weight: 700; }
.card-heading p { margin: 0; color: var(--tm-muted); font-size: 12.5px; }
.version-tag { padding: 5px 11px; border: 1px solid var(--tm-border); border-radius: 999px; background: var(--tm-surface-subtle); color: var(--tm-muted); font-size: 11.5px; font-weight: 600; }
.table-scroll { width: 100%; overflow: auto; }
.payroll-table { width: 100%; border-collapse: collapse; text-align: left; font-size: 13px; }
.payroll-table th {
  padding: 13px 12px;
  background: linear-gradient(180deg, #f8fafc 0%, #f1f5f9 100%);
  border-bottom: 1px solid var(--tm-border);
  color: var(--tm-muted);
  font-size: 11.5px;
  font-weight: 700;
  text-transform: uppercase;
  letter-spacing: 0.04em;
  white-space: nowrap;
}
.payroll-table td { padding: 14px 12px; border-bottom: 1px solid var(--tm-border-soft); vertical-align: middle; font-variant-numeric: tabular-nums; }
.payroll-table td small { display: block; margin-top: 3px; color: var(--tm-muted); font-size: 11.5px; }
.config-table select { width: 100%; min-width: 175px; min-height: 38px; font-size: 12.5px; }
.config-table input { width: 145px; min-height: 38px; font-size: 12.5px; }
.include-toggle { display: flex; align-items: center; gap: 6px; white-space: nowrap; }
.include-toggle input { width: 16px; height: 16px; accent-color: var(--tm-primary); }
.muted { color: var(--tm-subtle); }
.config-footer { display: flex; justify-content: space-between; align-items: center; gap: 12px; margin-top: 14px; padding-top: 14px; border-top: 1px solid var(--tm-border-soft); }
.config-footer > span, .result-footnote { display: flex; align-items: center; gap: 8px; color: var(--tm-muted); font-size: 12px; }
.result-table { min-width: 820px; }
.result-table td { line-height: 1.5; }
.clickable-row { cursor: pointer; transition: background 0.14s; }
.clickable-row:hover { background: #f3f6ff; }
.total-money { font-weight: 700; color: var(--tm-primary-dark); white-space: nowrap; }
.empty-inline { padding: 28px; text-align: center; color: var(--tm-muted); font-size: 13px; }
.result-footnote { margin-top: 14px; padding-top: 14px; border-top: 1px solid var(--tm-border-soft); }

.payroll-backdrop { position: fixed; inset: 0; z-index: 80; display: flex; justify-content: flex-end; background: rgb(15 23 42 / 0.48); backdrop-filter: blur(5px); }
.payroll-drawer { position: relative; width: min(540px, 100vw); height: 100dvh; padding: 30px 26px; overflow: auto; border-radius: 0; background: #fff; box-shadow: -20px 0 54px rgb(15 23 42 / 0.24); }
.drawer-close { position: absolute; top: 18px; right: 18px; width: 36px; height: 36px; border: 1px solid var(--tm-border); border-radius: 10px; background: var(--tm-surface-subtle); color: var(--tm-text-secondary); cursor: pointer; transition: background 0.15s, color 0.15s; }
.drawer-close:hover { background: var(--tm-border-soft); color: var(--tm-text); }
.eyebrow { color: var(--tm-primary); font-size: 11px; font-weight: 700; letter-spacing: 0.08em; text-transform: uppercase; }
.payroll-drawer h2 { margin: 8px 44px 4px 0; font-size: 22px; font-weight: 700; letter-spacing: -0.02em; }
.payroll-drawer > p { margin: 0 0 20px; color: var(--tm-muted); font-size: 12.5px; }
.breakdown-grid { display: grid; grid-template-columns: 1fr 1fr; border: 1px solid var(--tm-border); border-radius: 15px; overflow: hidden; box-shadow: var(--tm-shadow-xs); }
.breakdown-grid > div { display: grid; gap: 6px; padding: 14px 15px; border-bottom: 1px solid var(--tm-border-soft); }
.breakdown-grid > div:nth-child(odd) { border-right: 1px solid var(--tm-border-soft); }
.breakdown-grid span { color: var(--tm-muted); font-size: 11.5px; font-weight: 600; }
.breakdown-grid strong { font-size: 14px; font-weight: 700; font-variant-numeric: tabular-nums; }
.breakdown-grid .breakdown-total { grid-column: 1 / -1; border: 0; background: linear-gradient(135deg, #ecfdf5 0%, #eef2ff 100%); padding: 18px 16px; }
.breakdown-total strong { color: var(--tm-success-dark); font-size: 22px; font-weight: 700; }
.source-heading { display: flex; justify-content: space-between; align-items: center; margin-top: 24px; }
.source-heading h3 { font-size: 14.5px; font-weight: 700; }
.source-heading small { color: var(--tm-muted); font-size: 11.5px; }
.source-list { display: grid; gap: 9px; }
.source-list article { display: grid; gap: 5px; padding: 13px 15px; border: 1px solid var(--tm-border); border-radius: 12px; background: var(--tm-surface-subtle); transition: border-color 0.15s, background 0.15s; }
.source-list article:hover { border-color: #c7d2fe; background: #fff; }
.source-list strong { font-size: 13px; font-weight: 600; }
.source-list small { color: var(--tm-muted); font-size: 11.5px; }
.source-list span { color: var(--tm-success-dark); font-size: 13px; font-weight: 700; }
.payroll-drawer .drawer-stamp { margin-top: 18px; color: var(--tm-subtle); font-size: 11.5px; line-height: 1.5; }

@media (max-width: 900px) {
  .payroll-kpis { grid-template-columns: 1fr; }
  .payroll-heading { align-items: flex-start; flex-direction: column; }
  .payroll-actions { width: 100%; }
  .period-select { flex: 1; }
  .period-select select { width: 100%; }
  .config-footer { align-items: flex-start; flex-direction: column; }
  .period-tools { align-items: flex-start; flex-direction: column; }
  .create-period-row.compact { justify-content: flex-start; }
}
@media (max-width: 560px) {
  .create-period-row { align-items: stretch; flex-direction: column; }
  .create-period-row label, .create-period-row input, .create-period-row button { width: 100%; }
  .payroll-kpi strong { font-size: 22px; }
  .payroll-drawer { padding: 26px 16px; }
  .config-card, .result-card { padding: 16px; }
  .run-toolbar { align-items: flex-start; flex-direction: column; }
}

.config-heading-actions { display: flex; align-items: center; gap: 8px; }
.copy-config-panel { display: grid; grid-template-columns: minmax(0, 1fr) auto; gap: 12px; align-items: center; margin: 0 0 16px; padding: 14px 16px; border: 1px solid var(--tm-border); border-radius: 12px; background: var(--tm-surface-subtle); }
.copy-config-panel > div:first-child { display: grid; gap: 4px; }
.copy-config-panel strong { font-size: 12.5px; font-weight: 600; }
.copy-config-panel small { color: var(--tm-muted); font-size: 11.5px; }
.copy-config-controls { display: flex; gap: 8px; }
.copy-config-controls select { min-height: 36px; min-width: 220px; padding: 0 10px; border: 1px solid var(--tm-border); border-radius: 9px; background: #fff; color: var(--tm-text); font-size: 12.5px; }
.copy-preview { grid-column: 1 / -1; display: grid; gap: 9px; padding-top: 10px; border-top: 1px solid var(--tm-border); }
.copy-preview p { margin: 0; color: var(--tm-text-secondary); font-size: 12px; }
.copy-preview-list { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 6px; max-height: 160px; overflow: auto; }
.copy-preview-list > span { padding: 8px 10px; border: 1px solid var(--tm-border-soft); border-radius: 8px; background: #fff; color: var(--tm-text-secondary); font-size: 11.5px; }
.copy-preview-list small { display: block; margin-top: 3px; color: #b45309; }
.payroll-pagination { display: flex; justify-content: space-between; align-items: center; gap: 10px; padding-top: 12px; color: var(--tm-muted); font-size: 12px; }
.payroll-pagination > div { display: flex; gap: 6px; }
.source-pagination { border-top: 1px solid var(--tm-border-soft); margin-top: 10px; }
.source-list article > span small { display: block; margin-top: 3px; color: var(--tm-muted); font-weight: 400; }

.config-card { container-type: inline-size; min-width: 0; padding: 0; overflow: hidden; }
.config-header { display: flex; align-items: center; justify-content: space-between; gap: 24px; padding: 24px 24px 18px; background: linear-gradient(180deg, #fafbff 0%, #ffffff 100%); }
.config-title { display: flex; align-items: flex-start; gap: 14px; min-width: 0; }
.config-symbol { display: grid; place-items: center; flex: 0 0 46px; height: 46px; border-radius: 14px; background: var(--tm-primary-gradient); color: #fff; font-size: 19px; box-shadow: 0 8px 18px -4px rgb(79 70 229 / 0.42); }
.config-title h2 { margin: 0 0 5px; color: var(--tm-text); font-size: 17.5px; font-weight: 700; line-height: 1.35; }
.config-title p { max-width: 560px; margin: 0; color: var(--tm-muted); font-size: 12.5px; line-height: 1.6; }
.roster-button { flex-shrink: 0; min-height: 40px; padding: 0 15px; color: var(--tm-text-secondary); font-size: 13px; white-space: nowrap; }
.roster-button:hover:not(:disabled) { background: var(--tm-primary-soft); border-color: #c7d2fe; color: var(--tm-primary-dark); }
.roster-button i { color: var(--tm-primary); font-size: 14px; }
.config-overview { display: flex; align-items: center; flex-wrap: wrap; gap: 10px 18px; padding: 0 24px 18px; color: var(--tm-muted); font-size: 12.5px; }
.config-overview > span { display: inline-flex; align-items: center; gap: 6px; padding: 4px 10px; border-radius: 999px; background: var(--tm-surface-subtle); border: 1px solid var(--tm-border-soft); }
.config-overview strong { color: var(--tm-text); font-weight: 700; }
.config-overview .included-count { background: var(--tm-success-soft); border-color: #a7f3d0; color: var(--tm-success-dark); }
.status-dot { width: 7px; height: 7px; border-radius: 50%; background: var(--tm-success); }
.config-overview .unconfigured-count { background: var(--tm-warning-soft); border-color: #fde68a; color: #b45309; }
.config-overview .unsaved-count { background: #fef3c7; border-color: #fcd34d; color: #92400e; font-weight: 600; }
.roster-description { display: flex; align-items: baseline; gap: 8px; margin: 0; padding: 12px 24px; border-top: 1px solid var(--tm-border-soft); border-bottom: 1px solid var(--tm-border-soft); background: var(--tm-surface-subtle); color: var(--tm-muted); font-size: 12px; line-height: 1.65; }
.roster-description i { flex-shrink: 0; color: var(--tm-subtle); }
.config-table { table-layout: fixed; min-width: 900px; font-size: 13px; }
.config-table .col-person { width: 22%; }
.config-table .col-role { width: 14%; }
.config-table .col-policy { width: 25%; }
.config-table .col-base { width: 17%; }
.config-table .col-included { width: 11%; }
.config-table .col-save { width: 11%; }
.config-table th { padding: 13px 16px; }
.config-table td { padding: 16px; border-bottom-color: var(--tm-border-soft); }
.config-table tbody tr:last-child td { border-bottom: 0; }
.config-table tr.has-changes { background: #fffbeb; box-shadow: inset 4px 0 0 #f59e0b; }
.config-person { display: flex; align-items: center; gap: 11px; min-width: 0; }
.config-avatar { display: grid; place-items: center; flex: 0 0 36px; height: 36px; border-radius: 50%; background: var(--tm-primary-gradient); color: #fff; font-size: 11px; font-weight: 700; }
.config-person > div { min-width: 0; }
.config-person strong { display: block; color: var(--tm-text); font-size: 13px; font-weight: 600; line-height: 1.45; overflow-wrap: anywhere; }
.config-table .config-person small { margin-top: 2px; overflow-wrap: anywhere; }
.config-role { display: inline-block; max-width: 100%; padding: 4px 10px; border-radius: 999px; background: #f1f5f9; color: var(--tm-text-secondary); font-size: 11px; font-weight: 600; line-height: 1.4; }
.config-role.role-admin { background: #f3e8ff; color: #6d28d9; }
.config-role.role-leader { background: var(--tm-success-soft); color: var(--tm-success-dark); }
.config-role.role-user { background: var(--tm-primary-soft); color: var(--tm-primary-dark); }
.config-table .config-role-cell small { margin-top: 6px; line-height: 1.4; }
.config-table select, .config-table .config-base-cell input { box-sizing: border-box; width: 100%; min-width: 0; min-height: 40px; padding: 0 11px; border: 1px solid var(--tm-border); border-radius: 10px; background: #fff; color: var(--tm-text); font: inherit; font-size: 12.5px; }
.config-table select:focus-visible, .config-table .config-base-cell input:focus-visible { outline: none; border-color: var(--tm-primary); box-shadow: 0 0 0 3px var(--tm-primary-ring); }
.config-table select[aria-invalid="true"] { border-color: #f59e0b; }
.config-table .config-field-error { margin-top: 6px; color: #b45309; font-size: 11px; line-height: 1.4; }
.base-not-required { color: var(--tm-subtle); font-size: 12px; }
.draft-badge { display: inline-block; margin-top: 5px; color: #b45309; font-size: 11px; font-weight: 600; }
.payroll-switch { position: relative; display: inline-flex; align-items: center; gap: 8px; cursor: pointer; white-space: nowrap; }
.config-table .payroll-switch input { position: absolute; width: 1px; height: 1px; min-height: 0; margin: 0; padding: 0; border: 0; opacity: 0; }
.switch-track { position: relative; display: inline-block; flex: 0 0 38px; width: 38px; height: 22px; border: 1px solid #cbd5e1; border-radius: 20px; background: #e2e8f0; transition: background 0.16s, border-color 0.16s; }
.switch-track::before { position: absolute; top: 2px; left: 2px; width: 16px; height: 16px; border-radius: 50%; background: #fff; box-shadow: 0 1px 3px rgb(15 23 42 / 0.2); content: ''; transition: transform 0.16s; }
.payroll-switch input:checked + .switch-track { border-color: var(--tm-primary); background: var(--tm-primary); }
.payroll-switch input:checked + .switch-track::before { transform: translateX(16px); }
.payroll-switch input:focus-visible + .switch-track { box-shadow: 0 0 0 3px var(--tm-primary-ring); }
.payroll-switch input:disabled + .switch-track { opacity: 0.55; }
.switch-value { color: var(--tm-muted); font-size: 12px; font-weight: 600; }
.config-save-cell { text-align: right; }
.member-save-button { min-width: 74px; min-height: 36px; padding: 0 12px; gap: 5px; border-color: #c7d2fe; background: var(--tm-primary-soft); color: var(--tm-primary-dark); font-size: 12.5px; white-space: nowrap; }
.member-save-button:hover:not(:disabled) { background: var(--tm-primary); border-color: var(--tm-primary); color: #fff; }
.member-save-button:disabled { border-color: var(--tm-border-soft); background: var(--tm-surface-subtle); color: var(--tm-subtle); opacity: 1; cursor: not-allowed; }
.config-footer { display: flex; flex-direction: row; align-items: center; justify-content: space-between; gap: 20px; margin: 0; padding: 18px 24px; border-top: 1px solid var(--tm-border-soft); border-radius: 0 0 var(--tm-radius) var(--tm-radius); background: var(--tm-surface-subtle); }
.config-footer-copy { min-width: 0; }
.config-footer-copy strong { color: var(--tm-text); font-size: 13px; font-weight: 600; }
.config-footer-copy .unsaved-reminder { color: #b45309; }
.config-footer-copy p { max-width: 620px; margin: 5px 0 0; color: var(--tm-muted); font-size: 12px; line-height: 1.6; }
.visually-hidden { position: absolute; width: 1px; height: 1px; padding: 0; overflow: hidden; clip: rect(0, 0, 0, 0); white-space: nowrap; border: 0; }

@container (max-width: 900px) {
  .config-header { flex-wrap: wrap; gap: 16px; }
  .config-title { flex: 1 1 340px; }
  .config-table-scroll { overflow: visible; }
  .config-table { display: block; min-width: 0; width: 100%; }
  .config-table thead, .config-table colgroup { display: none; }
  .config-table tbody { display: grid; gap: 12px; padding: 16px 24px; }
  .config-table tr { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); gap: 18px 16px; padding: 16px; border: 1px solid var(--tm-border); border-radius: 14px; }
  .config-table td { min-width: 0; padding: 0; border: 0; }
  .config-table td[data-label]::before { display: block; margin-bottom: 8px; color: var(--tm-muted); font-size: 11.5px; font-weight: 600; content: attr(data-label); }
  .config-role-cell { text-align: right; }
  .config-included-cell { align-self: end; }
  .config-save-cell { align-self: end; }
  .config-footer { flex-direction: column; align-items: stretch; gap: 14px; }
}

@container (max-width: 500px) {
  .config-header { padding: 20px 16px 16px; }
  .config-title { flex-basis: 100%; }
  .config-title h2 { font-size: 16px; }
  .roster-button { width: 100%; }
  .config-overview { gap: 10px 14px; padding: 0 16px 16px; }
  .roster-description { padding: 11px 16px; }
  .config-table tbody { padding: 12px; }
  .config-table tr { grid-template-columns: minmax(0, 1fr) auto; padding: 14px; }
  .config-policy-cell, .config-base-cell { grid-column: 1 / -1; }
  .config-footer { padding: 16px; }
}
</style>
