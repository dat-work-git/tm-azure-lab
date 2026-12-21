<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import UserAvatar from '@/components/UserAvatar.vue'
import Button from 'primevue/button'
import Column from 'primevue/column'
import DataTable from 'primevue/datatable'
import DatePicker from 'primevue/datepicker'
import FloatLabel from 'primevue/floatlabel'
import InputText from 'primevue/inputtext'
import InputNumber from 'primevue/inputnumber'
import Select from 'primevue/select'
import Dialog from 'primevue/dialog'
import { useToast } from 'primevue/usetoast'
import type { Contract, ContractOwnerOption } from '@/types'
import { cancelContract, createContract, listContracts, listContractOwners, listTeams, updateContract, updateContractCommissionCollection, updateContractNote } from '@/services/app-api'
import type { ContractPayload } from '@/services/real-api'
import { useAuthStore } from '@/stores/auth'
import type { Team } from '@/types'
import StatusBadge from '@/components/StatusBadge.vue'
import { formatMoney, formatDate } from '@/utils/format'
import { formatDateOnly, parseDateOnly } from '@/utils/date'
import { hasContractFieldErrors, normalizeContractPayload, validateContractPayload, type ContractField, type ContractFieldErrors } from '@/utils/contract-validation'

const loading = ref(true)
const error = ref<string | null>(null)
const contracts = ref<Contract[]>([])
const contractOwners = ref<ContractOwnerOption[]>([])
const selectedOwner = ref<ContractOwnerOption | null>(null)
const ownerOptionsLoading = ref(false)
let ownerFilterTimer: ReturnType<typeof setTimeout> | null = null
let ownerSearchRequestId = 0
const teams = ref<Team[]>([])
const auth = useAuthStore()
const toast = useToast()
const formVisible = ref(false)
const noteDialogVisible = ref(false)
const saving = ref(false)
const savingNote = ref(false)
const savingCollections = ref(new Set<number>())
const formError = ref<string | null>(null)
const fieldErrors = ref<ContractFieldErrors>({})
const editingId = ref<number | null>(null)
const form = ref<ContractPayload>({ address: '', closedDate: null, cleanDate: null, roomPrice: 0, depositType: 'MONTH', deposit: 1, contractDuration: 12, commission: 10, discountAmount: 0, note: '' })
const noteContract = ref<Contract | null>(null)
const noteDraft = ref('')
const search = ref('')
const status = ref<string | null>(null)
const teamId = ref<number | null>(null)
const statuses = [{ label: 'Tất cả trạng thái', value: null }, { label: 'Đang hoạt động', value: 'ACTIVE' }, { label: 'Đã hủy', value: 'CANCELLED' }]
const canWrite = computed(() => ['SYSTEM_ADMIN', 'DIRECTOR', 'ADMIN', 'LEADER', 'USER'].includes(auth.user?.role ?? ''))
const canManageCollection = computed(() => ['SYSTEM_ADMIN', 'DIRECTOR', 'ADMIN'].includes(auth.user?.role ?? ''))
const canFilterByTeam = computed(() => ['SYSTEM_ADMIN', 'DIRECTOR', 'ADMIN'].includes(auth.user?.role ?? ''))
const teamById = computed(() => new Map(teams.value.map((team) => [team.id, team])))
const filteredContracts = computed(() => contracts.value.filter((contract) => {
  const ownerName = contractOwners.value.find((user) => user.id === contract.ownerUserId)?.fullName ?? contract.ownerDisplayName ?? ''
  const haystack = `${contract.address} ${ownerName}`.toLowerCase()
  return (!search.value || haystack.includes(search.value.toLowerCase())) && (!status.value || contract.status === status.value) && (!teamId.value || contract.teamId === teamId.value)
}))

const closedDateModel = computed<Date | null>({
  get: () => form.value.closedDate ? parseDateOnly(form.value.closedDate) : null,
  set: (value) => { form.value.closedDate = value ? formatDateOnly(value) : null }
})
const cleanDateModel = computed<Date | null>({
  get: () => form.value.cleanDate ? parseDateOnly(form.value.cleanDate) : null,
  set: (value) => { form.value.cleanDate = value ? formatDateOnly(value) : null }
})
const editingContract = computed(() => contracts.value.find((contract) => contract.id === editingId.value))
const ownerOptions = computed(() => {
  const options = new Map(contractOwners.value.map((owner) => [owner.id, owner]))
  if (selectedOwner.value && selectedOwner.value.id === form.value.ownerUserId) options.set(selectedOwner.value.id, selectedOwner.value)
  const current = editingContract.value
  if (current && current.ownerUserId === form.value.ownerUserId && !options.has(current.ownerUserId)) {
    options.set(current.ownerUserId, {
      id: current.ownerUserId,
      username: '',
      fullName: current.ownerDisplayName ?? 'Người sở hữu hiện tại',
      email: null,
      avatarUrl: null,
      role: current.ownerRoleAtClose ?? 'USER',
      teamId: current.teamId
    })
  }
  return [...options.values()]
})
const legacyDeposit = computed(() => {
  const contract = editingContract.value
  return contract && (contract.depositType !== 'MONTH' || ![1, 1.5].includes(contract.deposit)) ? contract : null
})
const depositChoice = computed({
  get: () => form.value.depositType === 'MONTH' && [1, 1.5].includes(form.value.deposit) ? String(form.value.deposit) : 'legacy',
  set: (value: string) => {
    if (value === 'legacy' && legacyDeposit.value) {
      form.value.depositType = legacyDeposit.value.depositType
      form.value.deposit = legacyDeposit.value.deposit
    } else if (value === '1' || value === '1.5') {
      form.value.depositType = 'MONTH'
      form.value.deposit = Number(value)
    }
  }
})
const commissionPreview = computed(() => {
  const roomPrice = Number(form.value.roomPrice ?? 0)
  const commission = Number(form.value.commission ?? 0)
  if (!Number.isFinite(roomPrice) || !Number.isFinite(commission)) return 0
  return Math.round((roomPrice * commission / 100 + Number.EPSILON) * 100) / 100
})
const revenuePreview = computed(() => {
  const discountAmount = Number(form.value.discountAmount ?? 0)
  return Math.max(0, commissionPreview.value - (Number.isFinite(discountAmount) ? discountAmount : 0))
})

function owner(id: number) {
  const loadedOwner = contractOwners.value.find((user) => user.id === id)
  if (loadedOwner) return loadedOwner
  return selectedOwner.value?.id === id ? selectedOwner.value : undefined
}
function teamName(id: number, contract?: Contract) { return teamById.value.get(id)?.name ?? contract?.teamName ?? '—' }
function ownerLabel(contract: Contract) { return owner(contract.ownerUserId)?.fullName ?? contract.ownerDisplayName ?? '—' }
function openCreate() {
  editingId.value = null
  formError.value = null
  fieldErrors.value = {}
  selectedOwner.value = null
  const initialOwner = ownerOptions.value.find((owner) => owner.id === auth.user?.id) ?? ownerOptions.value[0] ?? null
  selectedOwner.value = initialOwner
  form.value = { ownerUserId: auth.user?.role === 'USER' ? auth.user.id : initialOwner?.id, address: '', closedDate: null, cleanDate: null, roomPrice: 0, depositType: 'MONTH', deposit: 1, contractDuration: 12, source: '', customerSupport: '', commission: 10, discountAmount: 0, note: '' }
  formVisible.value = true
}
function openEdit(contract: Contract) {
  editingId.value = contract.id
  formError.value = null
  fieldErrors.value = {}
  selectedOwner.value = contractOwners.value.find((owner) => owner.id === contract.ownerUserId) ?? null
  form.value = { ownerUserId: contract.ownerUserId, address: contract.address, closedDate: contract.closedDate, cleanDate: contract.cleanDate, roomPrice: contract.roomPrice, depositType: contract.depositType, deposit: contract.deposit, contractDuration: contract.contractDuration, source: contract.source, customerSupport: contract.customerSupport, commission: contract.commission, discountAmount: contract.discountAmount, note: contract.note ?? '', expectedVersion: contract.version }
  formVisible.value = true
}
function openNoteEditor(contract: Contract) {
  noteContract.value = contract
  noteDraft.value = contract.note ?? ''
  noteDialogVisible.value = true
}
function setContractRow(updated: Contract) {
  const index = contracts.value.findIndex((contract) => contract.id === updated.id)
  if (index >= 0) contracts.value[index] = updated
  if (noteContract.value?.id === updated.id) noteContract.value = updated
}
function onCommissionCollectionChange(contract: Contract, event: Event) {
  const collected = (event.target as HTMLInputElement).checked
  void saveCommissionCollection(contract, collected)
}
async function saveCommissionCollection(contract: Contract, collected: boolean) {
  if (!canManageCollection.value || contract.status !== 'ACTIVE' || savingCollections.value.has(contract.id)) return
  savingCollections.value = new Set(savingCollections.value).add(contract.id)
  try {
    setContractRow(await updateContractCommissionCollection(contract.id, collected, contract.version ?? 0))
    toast.add({ severity: 'success', summary: collected ? 'Đã ghi nhận thu hoa hồng' : 'Đã cập nhật chưa thu', life: 2200 })
  } catch (cause: any) {
    toast.add({ severity: 'error', summary: 'Không thể cập nhật trạng thái thu', detail: cause?.message ?? 'Vui lòng tải lại hợp đồng.', life: 3500 })
    if (cause?.response?.status === 409) await load()
  } finally {
    const next = new Set(savingCollections.value)
    next.delete(contract.id)
    savingCollections.value = next
  }
}
async function saveNote() {
  const target = noteContract.value
  if (!target || savingNote.value) return
  if (noteDraft.value.length > 500) return
  savingNote.value = true
  try {
    setContractRow(await updateContractNote(target.id, noteDraft.value, target.version ?? 0))
    noteDialogVisible.value = false
    toast.add({ severity: 'success', summary: 'Đã lưu ghi chú hợp đồng', life: 2200 })
  } catch (cause: any) {
    toast.add({ severity: 'error', summary: 'Không thể lưu ghi chú', detail: cause?.message ?? 'Vui lòng thử lại.', life: 3500 })
    if (cause?.response?.status === 409) {
      await load()
      const latest = contracts.value.find((contract) => contract.id === target.id)
      if (latest) {
        noteContract.value = latest
        noteDraft.value = latest.note ?? ''
        toast.add({ severity: 'info', summary: 'Đã tải ghi chú mới nhất', detail: 'Hãy nhập lại thay đổi rồi lưu.', life: 3500 })
      }
    }
  } finally {
    savingNote.value = false
  }
}
function onOwnerChange(event: { value?: number | null }) {
  selectedOwner.value = ownerOptions.value.find((owner) => owner.id === event.value) ?? null
}
function onOwnerFilter(event: { value?: string }) {
  if (ownerFilterTimer) clearTimeout(ownerFilterTimer)
  const requestId = ++ownerSearchRequestId
  const keyword = event.value?.trim() ?? ''
  ownerFilterTimer = setTimeout(async () => {
    ownerOptionsLoading.value = true
    try {
      const page = await listContractOwners({ keyword, page: 0, size: 20 })
      if (requestId === ownerSearchRequestId) contractOwners.value = page.content
    } catch (cause: any) {
      if (requestId === ownerSearchRequestId) formError.value = cause?.message ?? 'Không thể tìm người sở hữu hợp đồng'
    } finally {
      if (requestId === ownerSearchRequestId) ownerOptionsLoading.value = false
    }
  }, 250)
}
async function saveForm() {
  formError.value = null
  fieldErrors.value = validateContractPayload(form.value, editingContract.value)
  if (hasContractFieldErrors(fieldErrors.value)) {
    formError.value = 'Vui lòng kiểm tra lại các trường được đánh dấu.'
    return
  }
  const payload = normalizeContractPayload(form.value)
  saving.value = true
  try {
    if (editingId.value == null) await createContract(payload)
    else await updateContract(editingId.value, payload)
    formVisible.value = false
    await load()
  } catch (cause: any) {
    fieldErrors.value = {}
    if (cause?.code === 'ERROR.CONTRACT.INVALID_MONTH_DEPOSIT') fieldErrors.value.deposit = cause.message
    if (Array.isArray(cause?.data)) {
      cause.data.forEach((violation: { field?: string; message?: string }) => {
        if (violation.field && violation.field in form.value) fieldErrors.value[violation.field as ContractField] = violation.message ?? 'Dữ liệu không hợp lệ.'
      })
    }
    formError.value = cause?.message ?? 'Không thể lưu hợp đồng'
  }
  finally { saving.value = false }
}
async function cancelItem(contract: Contract) {
  if (contract.status !== 'ACTIVE' || !window.confirm('Hủy hợp đồng này? Hợp đồng sẽ không còn được tính doanh thu.')) return
  try { await cancelContract(contract.id, contract.version); await load() } catch (cause: any) { error.value = cause?.message ?? 'Không thể hủy hợp đồng' }
}

async function load() {
  loading.value = true
  error.value = null
  try {
    const teamsPromise = canFilterByTeam.value ? listTeams() : Promise.resolve([] as Team[])
    const [nextContracts, ownerPage, nextTeams] = await Promise.all([
      listContracts(), listContractOwners({ page: 0, size: 20 }), teamsPromise
    ])
    contracts.value = nextContracts
    contractOwners.value = ownerPage.content
    teams.value = nextTeams
  } catch (cause: any) {
    error.value = cause?.message ?? 'Không thể tải danh sách hợp đồng'
  } finally {
    loading.value = false
  }
}
onMounted(load)
</script>

<template>
  <section>
    <div class="page-heading">
      <div><h1>Hợp đồng</h1></div>
      <div class="page-heading-actions"><Button v-if="canWrite" label="Thêm hợp đồng" icon="pi pi-plus" @click="openCreate" /></div>
    </div>
    <div class="surface-card contracts-toolbar">
      <div class="search-control"><i class="pi pi-search" /><input v-model="search" placeholder="Tìm kiếm địa chỉ, người sở hữu..." /></div>
      <FloatLabel variant="on" class="filter-control"><Select v-model="status" input-id="status" :options="statuses" option-label="label" option-value="value" placeholder="Tất cả trạng thái" class="w-full" /><label for="status">Trạng thái</label></FloatLabel>
      <FloatLabel v-if="canFilterByTeam" variant="on" class="filter-control"><Select v-model="teamId" input-id="team" :options="[{ label: 'Tất cả team', value: null }, ...teams.map((team) => ({ label: team.name, value: team.id }))]" option-label="label" option-value="value" placeholder="Tất cả team" class="w-full" /><label for="team">Team</label></FloatLabel>
    </div>

    <div v-if="loading" class="surface-card empty-page"><div><i class="pi pi-spin pi-spinner" /><h2>Đang tải hợp đồng</h2></div></div>
    <div v-else-if="error" class="surface-card empty-page"><div><i class="pi pi-exclamation-triangle" /><h2>Không thể tải hợp đồng</h2><p>{{ error }}</p><Button label="Thử lại" @click="load" /></div></div>
    <template v-else>
      <div class="surface-card contract-table-card desktop-contract-table">
        <DataTable :value="filteredContracts" paginator :rows="8" responsive-layout="scroll" striped-rows empty-message="Không có hợp đồng phù hợp.">
          <Column header="Địa chỉ" style="min-width: 220px"><template #body="slotProps"><div class="address-cell"><strong>{{ slotProps.data.address }}</strong><small>{{ teamName(slotProps.data.teamId, slotProps.data) }}</small></div></template></Column>
          <Column header="Người sở hữu" style="min-width: 160px"><template #body="slotProps"><div class="member-inline"><UserAvatar :name="owner(slotProps.data.ownerUserId)?.fullName ?? ownerLabel(slotProps.data)" :avatar-url="owner(slotProps.data.ownerUserId)?.avatarUrl" class="member-avatar" />{{ ownerLabel(slotProps.data) }}</div></template></Column>
          <Column field="closedDate" header="Ngày chốt"><template #body="slotProps">{{ formatDate(slotProps.data.closedDate) }}</template></Column>
          <Column field="cleanDate" header="Ngày dọn"><template #body="slotProps">{{ formatDate(slotProps.data.cleanDate) }}</template></Column>
          <Column header="Thu hoa hồng" style="min-width: 145px"><template #body="slotProps"><label class="commission-collected-cell"><input type="checkbox" :checked="Boolean(slotProps.data.commissionCollected)" :disabled="!canManageCollection || slotProps.data.status !== 'ACTIVE' || savingCollections.has(slotProps.data.id)" :aria-label="`${slotProps.data.commissionCollected ? 'Đã thu' : 'Chưa thu'} hoa hồng: ${slotProps.data.address}`" @change="onCommissionCollectionChange(slotProps.data, $event)" /><span>{{ slotProps.data.commissionCollected ? 'Đã thu' : 'Chưa thu' }}</span></label></template></Column>
          <Column header="Ghi chú" style="min-width: 180px; max-width: 240px"><template #body="slotProps"><button type="button" class="contract-note-button" :disabled="!canWrite" :title="slotProps.data.note || 'Chưa có ghi chú'" @click="openNoteEditor(slotProps.data)"><i :class="slotProps.data.note ? 'pi pi-file-edit' : 'pi pi-plus'" /><span>{{ slotProps.data.note || 'Thêm ghi chú' }}</span></button></template></Column>
          <Column field="roomPrice" header="Giá phòng"><template #body="slotProps"><span class="money">{{ formatMoney(slotProps.data.roomPrice) }}</span></template></Column>
          <Column field="commission" header="Hoa hồng"><template #body="slotProps">{{ slotProps.data.commission }}%</template></Column>
          <Column field="discountAmount" header="Chiết khấu"><template #body="slotProps"><span class="money">{{ formatMoney(slotProps.data.discountAmount) }}</span></template></Column>
          <Column field="revenue" header="Doanh thu"><template #body="slotProps"><strong class="money">{{ formatMoney(slotProps.data.revenue) }}</strong></template></Column>
          <Column header="Trạng thái"><template #body="slotProps"><StatusBadge :value="slotProps.data.status" /></template></Column>
          <Column v-if="canWrite" header="" style="width: 100px"><template #body="slotProps"><div class="row-actions"><Button icon="pi pi-pencil" text rounded size="small" aria-label="Sửa" @click="openEdit(slotProps.data)" /><Button v-if="slotProps.data.status === 'ACTIVE'" icon="pi pi-ban" text rounded severity="danger" size="small" aria-label="Hủy" @click="cancelItem(slotProps.data)" /></div></template></Column>
        </DataTable>
      </div>
      <div class="mobile-contract-list">
        <article v-for="contract in filteredContracts" :key="contract.id" class="surface-card contract-card">
          <div class="contract-card-top"><div><h3>{{ contract.address }}</h3><small>{{ teamName(contract.teamId, contract) }}</small></div><StatusBadge :value="contract.status" /></div>
          <div class="contract-owner"><UserAvatar :name="owner(contract.ownerUserId)?.fullName ?? ownerLabel(contract)" :avatar-url="owner(contract.ownerUserId)?.avatarUrl" class="member-avatar" /><div><strong>{{ ownerLabel(contract) }}</strong><small>Chốt: {{ formatDate(contract.closedDate) }} · Dọn: {{ formatDate(contract.cleanDate) }}</small></div></div>
          <div class="contract-meta"><div><span>Giá phòng</span><strong>{{ formatMoney(contract.roomPrice) }}</strong></div><div><span>Hoa hồng</span><strong>{{ contract.commission }}%</strong></div><div><span>Chiết khấu</span><strong>{{ formatMoney(contract.discountAmount) }}</strong></div></div>
          <div class="contract-card-status"><label class="commission-collected-cell"><input type="checkbox" :checked="Boolean(contract.commissionCollected)" :disabled="!canManageCollection || contract.status !== 'ACTIVE' || savingCollections.has(contract.id)" :aria-label="`${contract.commissionCollected ? 'Đã thu' : 'Chưa thu'} hoa hồng: ${contract.address}`" @change="onCommissionCollectionChange(contract, $event)" /><span>Thu hoa hồng: {{ contract.commissionCollected ? 'Đã thu' : 'Chưa thu' }}</span></label><button type="button" class="contract-note-button" :disabled="!canWrite" @click="openNoteEditor(contract)"><i class="pi pi-file-edit" /><span>{{ contract.note || 'Thêm ghi chú' }}</span></button></div>
          <div class="contract-revenue"><span>Doanh thu</span><strong>{{ formatMoney(contract.revenue) }}</strong><div v-if="canWrite"><Button icon="pi pi-pencil" text rounded size="small" aria-label="Sửa" @click="openEdit(contract)" /><Button v-if="contract.status === 'ACTIVE'" icon="pi pi-ban" text rounded severity="danger" size="small" aria-label="Hủy" @click="cancelItem(contract)" /></div></div>
        </article>
        <div v-if="filteredContracts.length === 0" class="surface-card empty-page"><div><i class="pi pi-inbox" /><h2>Chưa có hợp đồng</h2></div></div>
      </div>
    </template>
    <Dialog v-model:visible="formVisible" modal class="app-form-dialog" :header="editingId == null ? 'Thêm hợp đồng' : 'Sửa hợp đồng'" :style="{ width: 'min(720px, 94vw)' }">
      <form class="app-form-grid" @submit.prevent="saveForm" novalidate>
        <p v-if="formError" class="form-error form-span-2" role="alert">{{ formError }}</p>
        <div v-if="auth.user?.role !== 'USER'" class="form-field form-span-2">
          <FloatLabel variant="on"><Select input-id="contract-owner" v-model="form.ownerUserId" :options="ownerOptions" option-label="fullName" option-value="id" filter filter-placeholder="Tìm theo tên, tài khoản hoặc email" :filter-fields="['fullName', 'username', 'email']" :loading="ownerOptionsLoading" class="w-full" :invalid="Boolean(fieldErrors.ownerUserId)" @filter="onOwnerFilter" @change="onOwnerChange" /><label for="contract-owner">Người sở hữu *</label></FloatLabel>
          <small v-if="fieldErrors.ownerUserId" class="field-error">{{ fieldErrors.ownerUserId }}</small>
        </div>
        <div class="form-field form-span-2">
          <FloatLabel variant="on"><InputText id="contract-address" v-model="form.address" class="w-full" :invalid="Boolean(fieldErrors.address)" /><label for="contract-address">Địa chỉ *</label></FloatLabel>
          <small v-if="fieldErrors.address" class="field-error">{{ fieldErrors.address }}</small>
        </div>
        <div class="form-field">
          <label class="field-label" for="contract-closed">Ngày chốt</label>
          <DatePicker id="contract-closed" v-model="closedDateModel" class="w-full" date-format="dd/mm/yy" show-icon :manual-input="false" :invalid="Boolean(fieldErrors.closedDate)" />
          <small v-if="fieldErrors.closedDate" class="field-error">{{ fieldErrors.closedDate }}</small>
        </div>
        <div class="form-field">
          <label class="field-label" for="contract-clean">Ngày dọn</label>
          <DatePicker id="contract-clean" v-model="cleanDateModel" class="w-full" date-format="dd/mm/yy" show-icon :manual-input="false" :invalid="Boolean(fieldErrors.cleanDate)" />
          <small v-if="fieldErrors.cleanDate" class="field-error">{{ fieldErrors.cleanDate }}</small>
        </div>
        <div class="form-field">
          <FloatLabel variant="on"><InputNumber input-id="contract-price" v-model="form.roomPrice" class="w-full" mode="decimal" :min="0" :min-fraction-digits="0" :max-fraction-digits="2" :invalid="Boolean(fieldErrors.roomPrice)" /><label for="contract-price">Giá phòng *</label></FloatLabel>
          <small v-if="fieldErrors.roomPrice" class="field-error">{{ fieldErrors.roomPrice }}</small>
        </div>
        <div class="form-field">
          <FloatLabel variant="on"><InputNumber input-id="contract-commission" v-model="form.commission" class="w-full" mode="decimal" suffix=" %" :min="0" :max="100" :min-fraction-digits="0" :max-fraction-digits="2" :invalid="Boolean(fieldErrors.commission)" /><label for="contract-commission">Hoa hồng *</label></FloatLabel>
          <small v-if="fieldErrors.commission" class="field-error">{{ fieldErrors.commission }}</small>
        </div>
        <div class="form-field">
          <fieldset class="deposit-options" :aria-invalid="Boolean(fieldErrors.deposit)"><legend>Số tháng cọc *</legend>
            <label :class="{ chosen: depositChoice === '1' }"><input v-model="depositChoice" type="radio" name="contract-deposit" value="1" /> 1 tháng</label>
            <label :class="{ chosen: depositChoice === '1.5' }"><input v-model="depositChoice" type="radio" name="contract-deposit" value="1.5" /> 1,5 tháng</label>
            <label v-if="legacyDeposit" :class="{ chosen: depositChoice === 'legacy' }"><input v-model="depositChoice" type="radio" name="contract-deposit" value="legacy" /> Giữ cọc cũ: {{ legacyDeposit.depositType === 'MONTH' ? `${legacyDeposit.deposit} tháng` : formatMoney(legacyDeposit.deposit) }}</label>
          </fieldset>
          <small v-if="fieldErrors.deposit" class="field-error">{{ fieldErrors.deposit }}</small>
        </div>
        <div class="form-field">
          <FloatLabel variant="on"><InputNumber input-id="contract-duration" v-model="form.contractDuration" class="w-full" :min="1" :min-fraction-digits="0" :max-fraction-digits="0" :invalid="Boolean(fieldErrors.contractDuration)" /><label for="contract-duration">Thời hạn (tháng)</label></FloatLabel>
          <small v-if="fieldErrors.contractDuration" class="field-error">{{ fieldErrors.contractDuration }}</small>
        </div>
        <div class="form-field">
          <FloatLabel variant="on"><InputNumber input-id="contract-discount" v-model="form.discountAmount" class="w-full" mode="decimal" locale="vi-VN" :min="0" :max="9999999999999.99" :min-fraction-digits="0" :max-fraction-digits="2" :invalid="Boolean(fieldErrors.discountAmount)" /><label for="contract-discount">Chiết khấu (đ)</label></FloatLabel>
          <small v-if="fieldErrors.discountAmount" class="field-error">{{ fieldErrors.discountAmount }}</small>
        </div>
        <div class="form-field revenue-preview" aria-live="polite">
          <span class="field-label">Doanh thu dự kiến</span>
          <strong>{{ formatMoney(revenuePreview) }}</strong>
        </div>
        <div class="form-field form-span-2">
          <FloatLabel variant="on"><InputText id="contract-support" v-model="form.customerSupport" class="w-full" /><label for="contract-support">Hỗ trợ khách hàng</label></FloatLabel>
        </div>
        <div class="form-field form-span-2">
          <label class="field-label" for="contract-note">Ghi chú <span class="note-counter">{{ (form.note ?? '').length }}/500</span></label>
          <textarea id="contract-note" v-model="form.note" class="contract-note-input" maxlength="500" rows="3" placeholder="Thông tin cần nhớ về hợp đồng" />
        </div>
        <div class="form-actions form-span-2"><Button type="button" label="Hủy" text severity="secondary" @click="formVisible = false" /><Button type="submit" label="Lưu" icon="pi pi-check" :loading="saving" /></div>
      </form>
    </Dialog>
    <Dialog v-model:visible="noteDialogVisible" modal class="app-form-dialog" header="Ghi chú hợp đồng" :style="{ width: 'min(520px, 94vw)' }">
      <form class="note-editor" @submit.prevent="saveNote">
        <strong v-if="noteContract" class="note-contract-address">{{ noteContract.address }}</strong>
        <textarea id="contract-note-editor" v-model="noteDraft" class="contract-note-input" maxlength="500" rows="5" placeholder="Nhập ghi chú cho hợp đồng" />
        <div class="note-editor-footer"><small>{{ noteDraft.length }}/500</small><div class="form-actions"><Button type="button" label="Hủy" text severity="secondary" @click="noteDialogVisible = false" /><Button type="submit" label="Lưu ghi chú" icon="pi pi-check" :loading="savingNote" :disabled="noteDraft.length > 500" /></div></div>
      </form>
    </Dialog>
  </section>
</template>

<style scoped>
.deposit-options { display: flex; flex-wrap: wrap; gap: 9px; margin: 0; padding: 8px 0 0; border: 0; min-width: 0; }
.deposit-options legend { margin-bottom: 4px; color: var(--tm-muted); font-size: 12px; font-weight: 600; }
.deposit-options label { display: flex; align-items: center; gap: 8px; padding: 10px 15px; border: 1.5px solid var(--tm-border); border-radius: 11px; background: var(--tm-surface-subtle); cursor: pointer; font-size: 13px; font-weight: 500; transition: border-color 0.16s, background 0.16s, color 0.16s, transform 0.16s; }
.deposit-options label:hover { border-color: #a5b4fc; background: #fff; transform: translateY(-1px); }
.deposit-options .chosen { border-color: var(--tm-primary); background: var(--tm-primary-soft); color: var(--tm-primary-dark); font-weight: 600; box-shadow: 0 4px 12px -4px rgb(79 70 229 / 0.25); }
.deposit-options input { accent-color: var(--tm-primary); }
.deposit-options[aria-invalid="true"] label { border-color: var(--tm-danger); }

.revenue-preview {
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 5px;
  min-height: 58px;
  padding: 11px 15px;
  border: 1px solid #c7d2fe;
  border-radius: 12px;
  background: linear-gradient(135deg, #eef2ff 0%, #f5f3ff 100%);
}
.revenue-preview strong { color: var(--tm-primary-dark); font-size: 20px; font-weight: 700; font-variant-numeric: tabular-nums; }

.commission-collected-cell {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 5px 11px;
  border: 1px solid #fde68a;
  border-radius: 999px;
  background: var(--tm-warning-soft);
  color: #b45309;
  white-space: nowrap;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  transition: background 0.16s, border-color 0.16s, color 0.16s, transform 0.16s;
}
.commission-collected-cell:hover { transform: translateY(-1px); }
.commission-collected-cell:has(input:checked) {
  border-color: #a7f3d0;
  background: var(--tm-success-soft);
  color: var(--tm-success-dark);
}
.commission-collected-cell:has(input:disabled) { cursor: default; opacity: 0.78; transform: none; }
.commission-collected-cell input { width: 15px; height: 15px; margin: 0; accent-color: var(--tm-success); cursor: inherit; }

.contract-note-button {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  max-width: 225px;
  padding: 5px 10px;
  border: 1px dashed #cbd5e1;
  border-radius: 9px;
  background: var(--tm-surface-subtle);
  color: var(--tm-text-secondary);
  font-size: 12px;
  font-weight: 500;
  cursor: pointer;
  text-align: left;
  transition: border-color 0.15s, background 0.15s, color 0.15s;
}
.contract-note-button:not(:disabled):hover {
  border-style: solid;
  border-color: #a5b4fc;
  background: var(--tm-primary-soft);
  color: var(--tm-primary-dark);
}
.contract-note-button:has(.pi-file-edit) {
  border-style: solid;
  border-color: #dbeafe;
  background: #f0f9ff;
  color: #0369a1;
}
.contract-note-button:disabled { cursor: default; opacity: 0.85; }
.contract-note-button span { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.contract-note-button i { flex: 0 0 auto; font-size: 12px; opacity: 0.85; }

.contract-note-input {
  box-sizing: border-box;
  width: 100%;
  min-height: 86px;
  resize: vertical;
  padding: 11px 13px;
  border: 1px solid var(--tm-border);
  border-radius: 11px;
  background: var(--tm-surface-subtle);
  color: var(--tm-text);
  font: inherit;
  font-size: 13.5px;
  transition: border-color 0.16s, box-shadow 0.16s, background 0.16s;
}
.contract-note-input:focus { outline: none; border-color: var(--tm-primary); background: #fff; box-shadow: 0 0 0 3px var(--tm-primary-ring); }
.note-counter { float: right; color: var(--tm-muted); font-weight: 500; }
.note-editor { display: grid; gap: 14px; }
.note-contract-address { overflow-wrap: anywhere; color: var(--tm-text); font-size: 14px; }
.note-editor-footer { display: flex; align-items: center; justify-content: space-between; gap: 12px; color: var(--tm-muted); font-size: 12px; }
.note-editor-footer .form-actions { display: flex; justify-content: flex-end; gap: 8px; }
.contract-card-status { display: grid; gap: 10px; padding-top: 12px; border-top: 1px solid var(--tm-border-soft); }
</style>
