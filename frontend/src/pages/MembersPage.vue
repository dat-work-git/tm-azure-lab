<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import UserAvatar from '@/components/UserAvatar.vue'
import Button from 'primevue/button'
import FloatLabel from 'primevue/floatlabel'
import InputText from 'primevue/inputtext'
import Select from 'primevue/select'
import Dialog from 'primevue/dialog'
import type { Role, User, UserManagementPayload } from '@/types'
import { changeUserStatus, createUser, getUser, listTeams, listUsers, manageUser } from '@/services/app-api'
import type { Team } from '@/types'
import StatusBadge from '@/components/StatusBadge.vue'
import { useAuthStore } from '@/stores/auth'
import { isAdminRole } from '@/utils/permissions'
import { useRouter } from 'vue-router'

const users = ref<User[]>([])
const teams = ref<Team[]>([])
const loading = ref(true)
const error = ref<string | null>(null)
const formVisible = ref(false)
const formError = ref<string | null>(null)
const saving = ref(false)
const formLoading = ref(false)
const editingId = ref<number | null>(null)
const editingTarget = ref<User | null>(null)
const form = ref({ username: '', password: '', fullName: '', email: '', phone: '', role: 'USER' as Role, teamId: null as number | null })
const auth = useAuthStore()
const router = useRouter()
const canManageMembers = computed(() => isAdminRole(auth.user?.role))
const canEditUsers = computed(() => auth.user?.role === 'SYSTEM_ADMIN')
const search = ref('')
const role = ref<string | null>(null)
const visibleUsers = computed(() => users.value.filter((user) => (!search.value || `${user.fullName} ${user.username}`.toLowerCase().includes(search.value.toLowerCase())) && (!role.value || user.role === role.value)))
const roles = [{ label: 'Tất cả vai trò', value: null }, { label: 'Giám đốc', value: 'DIRECTOR' }, { label: 'Leader', value: 'LEADER' }, { label: 'Member', value: 'USER' }, { label: 'Admin', value: 'ADMIN' }]
const managementRoles = [
  { label: 'System Admin', value: 'SYSTEM_ADMIN' },
  { label: 'Giám đốc', value: 'DIRECTOR' },
  { label: 'Admin', value: 'ADMIN' },
  { label: 'Leader', value: 'LEADER' },
  { label: 'Member', value: 'USER' },
]
const createRoles = computed(() => roles.filter((item) => item.value && (auth.user?.role === 'SYSTEM_ADMIN'
  || auth.user?.role === 'DIRECTOR' && item.value !== 'DIRECTOR'
  || auth.user?.role === 'ADMIN' && ['USER', 'LEADER'].includes(item.value))))
const roleLabels: Record<string, string> = { SYSTEM_ADMIN: 'Quản trị hệ thống', DIRECTOR: 'Giám đốc', ADMIN: 'Admin', LEADER: 'Leader', USER: 'Thành viên' }
const roleLabel = (value: string) => roleLabels[value] ?? value
const canToggleStatus = (user: User) => user.role === 'SYSTEM_ADMIN'
  ? auth.user?.role === 'SYSTEM_ADMIN'
  : user.role === 'DIRECTOR' ? auth.user?.role === 'SYSTEM_ADMIN'
    : user.role === 'ADMIN' ? ['SYSTEM_ADMIN', 'DIRECTOR'].includes(auth.user?.role ?? '')
      : canManageMembers.value
const teamName = (id: number | null) => teams.value.find((team) => team.id === id)?.name ?? 'Toàn phòng'
const teamFieldVisible = computed(() => ['ADMIN', 'LEADER', 'USER'].includes(form.value.role))
const teamIsRequired = computed(() => ['LEADER', 'USER'].includes(form.value.role))
const teamOptions = computed(() => {
  const options: Array<{ id: number | null; name: string; disabled?: boolean }> = teams.value
    .filter((team) => team.status === 'ACTIVE')
    .map((team) => ({ id: team.id, name: team.name }))
  if (form.value.role === 'ADMIN') options.unshift({ id: null, name: 'Không thuộc team' })
  if (form.value.teamId != null && !options.some((team) => team.id === form.value.teamId)) {
    const currentTeam = teams.value.find((team) => team.id === form.value.teamId)
    options.push({ id: form.value.teamId, name: 'Team ' + form.value.teamId + ' (đã ngừng)', disabled: true })
    if (currentTeam) options[options.length - 1].name = currentTeam.name
  }
  return options
})
watch(() => form.value.role, (nextRole) => {
  if (nextRole === 'DIRECTOR' || nextRole === 'SYSTEM_ADMIN') form.value.teamId = null
})
async function load() {
  error.value = null
  loading.value = true
  try { [users.value, teams.value] = await Promise.all([listUsers(), listTeams()]) } catch (cause: any) { error.value = cause?.message ?? 'Không thể tải thành viên' } finally { loading.value = false }
}
onMounted(load)
function openCreate() {
  if (!canManageMembers.value) return
  editingId.value = null
  editingTarget.value = null
  form.value = { username: '', password: '', fullName: '', email: '', phone: '', role: 'USER', teamId: null }
  formError.value = null
  formVisible.value = true
}
async function openEdit(user: User) {
  if (!canEditUsers.value) return
  formError.value = null
  formLoading.value = true
  editingId.value = user.id
  editingTarget.value = null
  form.value = { username: user.username, password: '', fullName: '', email: '', phone: '', role: user.role, teamId: user.teamId }
  formVisible.value = true
  try {
    const latest = await getUser(user.id)
    editingTarget.value = latest
    form.value = {
      username: latest.username,
      password: '',
      fullName: latest.fullName,
      email: latest.email ?? '',
      phone: latest.phone ?? '',
      role: latest.role,
      teamId: latest.teamId,
    }
  } catch (cause: any) {
    formError.value = cause?.message ?? 'Không thể tải thông tin user.'
  } finally {
    formLoading.value = false
  }
}
async function saveUser() {
  if (!canManageMembers.value) return
  formError.value = null
  if (!form.value.fullName.trim()) { formError.value = 'Vui lòng nhập họ tên.'; return }
  if (editingId.value == null && (!form.value.username.trim() || form.value.password.length < 10 || !form.value.email.trim())) {
    formError.value = 'Nhập đủ thông tin và mật khẩu tối thiểu 10 ký tự.'
    return
  }
  if (teamIsRequired.value && form.value.teamId == null) { formError.value = 'Vui lòng chọn team.'; return }
  saving.value = true
  try {
    if (editingId.value == null) {
      await createUser(form.value)
    } else {
      const target = editingTarget.value
      if (!target || target.version == null) throw new Error('Không có phiên bản user mới nhất. Đóng form rồi mở lại.')
      const payload: UserManagementPayload = {
        fullName: form.value.fullName.trim(),
        email: form.value.email.trim(),
        phone: form.value.phone.trim(),
        role: form.value.role,
        teamId: teamFieldVisible.value ? form.value.teamId : null,
        expectedVersion: target.version,
      }
      const emailChanged = (target.email ?? '') !== payload.email
      const accessChanged = target.role !== payload.role || target.teamId !== payload.teamId
      const updatingSelf = target.id === auth.user?.id
      const updated = await manageUser(target.id, payload)
      formVisible.value = false
      if (updatingSelf && (emailChanged || accessChanged)) {
        auth.clear()
        await router.replace({ name: 'login', query: { reason: 'account-updated' } })
        return
      }
      if (updatingSelf) auth.user = updated
    }
    formVisible.value = false
    await load()
  } catch (cause: any) { formError.value = cause?.message ?? (editingId.value == null ? 'Không thể tạo thành viên.' : 'Không thể cập nhật user.') }
  finally { saving.value = false }
}
async function toggleStatus(user: User) {
  if (!canManageMembers.value) return
  if (!canToggleStatus(user)) return
  const next = user.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE'
  if (!window.confirm(`${next === 'INACTIVE' ? 'Ngừng' : 'Kích hoạt'} tài khoản ${user.fullName}?`)) return
  try { await changeUserStatus(user.id, next, user.version); await load() }
  catch (cause: any) { error.value = cause?.message ?? 'Không thể đổi trạng thái tài khoản' }
}
</script>

<template>
  <section>
    <div class="page-heading">
      <div><h1>Thành viên</h1><p>{{ canManageMembers ? 'Quản lý tài khoản và phạm vi thành viên.' : 'Danh sách nhân sự trong team của bạn.' }}</p></div>
      <Button v-if="canManageMembers" label="Thêm thành viên" icon="pi pi-plus" @click="openCreate" />
    </div>
    <div class="surface-card contracts-toolbar">
      <div class="search-control"><i class="pi pi-search" /><input v-model="search" placeholder="Tìm tên hoặc username..." /></div>
      <FloatLabel variant="on" class="filter-control"><Select v-model="role" input-id="member-role" :options="roles" option-label="label" option-value="value" class="w-full" /><label for="member-role">Vai trò</label></FloatLabel>
    </div>
    <div v-if="loading" class="surface-card empty-page"><div><i class="pi pi-spin pi-spinner" /></div></div>
    <div v-else-if="error" class="surface-card empty-page"><div><i class="pi pi-exclamation-triangle" /><h2>Không thể tải thành viên</h2><p>{{ error }}</p><Button label="Thử lại" @click="load" /></div></div>
    <div v-else class="surface-card member-table-card">
      <div v-for="user in visibleUsers" :key="user.id" class="member-row">
        <div class="member-inline"><UserAvatar :name="user.fullName" :avatar-url="user.avatarUrl" class="member-avatar" /><div><strong>{{ user.fullName }}</strong><small>{{ user.username }} · {{ teamName(user.teamId) }}</small></div></div>
        <span class="role-pill">{{ roleLabel(user.role) }}</span>
        <StatusBadge :value="user.status" />
        <div class="member-actions">
          <Button v-if="canEditUsers" icon="pi pi-pencil" text rounded size="small" aria-label="Sửa user" @click="openEdit(user)" />
          <Button v-if="canManageMembers && canToggleStatus(user)" :label="user.status === 'ACTIVE' ? 'Ngừng' : 'Kích hoạt'" text rounded size="small" :severity="user.status === 'ACTIVE' ? 'danger' : 'success'" @click="toggleStatus(user)" />
        </div>
      </div>
    </div>
    <Dialog v-if="canManageMembers" v-model:visible="formVisible" modal class="app-form-dialog" :header="editingId == null ? 'Thêm thành viên' : 'Sửa user'" :style="{ width: 'min(680px, 94vw)' }">
      <div v-if="formLoading" class="empty-page"><i class="pi pi-spin pi-spinner" /></div>
      <form v-else class="contract-form" @submit.prevent="saveUser">
        <p v-if="formError" class="form-error form-span-2">{{ formError }}</p>
        <FloatLabel v-if="editingId == null" variant="on"><InputText id="user-username" v-model="form.username" class="w-full" /><label for="user-username">Username *</label></FloatLabel>
        <FloatLabel v-else variant="on"><InputText id="user-username-readonly" :model-value="form.username" class="w-full" disabled /><label for="user-username-readonly">Username</label></FloatLabel>
        <FloatLabel variant="on"><InputText id="user-full-name" v-model="form.fullName" class="w-full" /><label for="user-full-name">Họ tên *</label></FloatLabel>
        <FloatLabel variant="on"><InputText id="user-email" v-model="form.email" class="w-full" type="email" /><label for="user-email">{{ editingId == null ? 'Email *' : 'Email' }}</label></FloatLabel>
        <FloatLabel v-if="editingId == null" variant="on"><InputText id="user-password" v-model="form.password" type="password" class="w-full" /><label for="user-password">Mật khẩu tạm *</label></FloatLabel>
        <FloatLabel v-else variant="on"><InputText id="user-phone" v-model="form.phone" class="w-full" /><label for="user-phone">Số điện thoại</label></FloatLabel>
        <FloatLabel v-if="editingId == null" variant="on"><InputText id="user-phone" v-model="form.phone" class="w-full" /><label for="user-phone">Số điện thoại</label></FloatLabel>
        <FloatLabel variant="on"><Select input-id="user-role" v-model="form.role" :options="editingId == null ? createRoles : managementRoles" option-label="label" option-value="value" class="w-full" /><label for="user-role">Vai trò</label></FloatLabel>
        <FloatLabel v-if="teamFieldVisible" variant="on">
          <Select input-id="user-team" v-model="form.teamId" :options="teamOptions" option-label="name" option-value="id" option-disabled="disabled" :show-clear="form.role === 'ADMIN'" placeholder="Chọn team" class="w-full" />
          <label for="user-team">Team{{ teamIsRequired ? ' *' : '' }}</label>
        </FloatLabel>
        <div class="form-actions form-span-2">
          <Button type="button" label="Hủy" text severity="secondary" @click="formVisible = false" />
          <Button type="submit" :label="editingId == null ? 'Tạo user' : 'Lưu thay đổi'" icon="pi pi-check" :loading="saving" :disabled="formLoading" />
        </div>
      </form>
    </Dialog>
  </section>
</template>
