<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import UserAvatar from '@/components/UserAvatar.vue'
import Button from 'primevue/button'
import Dialog from 'primevue/dialog'
import InputText from 'primevue/inputtext'
import FloatLabel from 'primevue/floatlabel'
import Select from 'primevue/select'
import type { Team, User } from '@/types'
import { assignTeamLeader, changeTeamStatus, createTeam, listTeams, listUsers, updateTeam } from '@/services/app-api'
import StatusBadge from '@/components/StatusBadge.vue'

const teams = ref<Team[]>([])
const users = ref<User[]>([])
const loading = ref(true)
const error = ref<string | null>(null)
const formVisible = ref(false)
const formError = ref<string | null>(null)
const saving = ref(false)
const form = ref({ code: '', name: '', description: '', expectedVersion: null as number | null })
const editingId = ref<number | null>(null)
const leaderUserId = ref<number | null>(null)
const leaders = computed(() => new Map(teams.value.flatMap((team) => {
  const leader = users.value.find((user) => user.id === team.leaderUserId)
  return leader ? [[team.id, leader] as const] : []
})))
const membersCount = (teamId: number) => users.value.filter((user) => user.teamId === teamId && ['USER', 'LEADER', 'ADMIN'].includes(user.role)).length
async function load() {
  error.value = null
  loading.value = true
  try { [teams.value, users.value] = await Promise.all([listTeams(), listUsers()]) } catch (cause: any) { error.value = cause?.message ?? 'Không thể tải team' } finally { loading.value = false }
}
onMounted(load)
function openCreate() { editingId.value = null; leaderUserId.value = null; form.value = { code: '', name: '', description: '', expectedVersion: null }; formError.value = null; formVisible.value = true }
function openEdit(team: Team) {
  editingId.value = team.id
  leaderUserId.value = leaders.value.get(team.id)?.id ?? null
  form.value = { code: team.code, name: team.name, description: team.description ?? '', expectedVersion: team.version ?? null }
  formError.value = null
  formVisible.value = true
}
async function saveTeam() {
  formError.value = null
  if (!form.value.code.trim() || !form.value.name.trim()) { formError.value = 'Vui lòng nhập mã và tên team'; return }
  saving.value = true
  try {
    const saved = editingId.value == null ? await createTeam(form.value) : await updateTeam(editingId.value, form.value)
    if (leaderUserId.value != null) await assignTeamLeader(saved.id, leaderUserId.value, saved.version)
    formVisible.value = false
    await load()
  }
  catch (cause: any) { formError.value = cause?.message ?? 'Không thể tạo team' }
  finally { saving.value = false }
}
async function toggleStatus(team: Team) {
  const next = team.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE'
  if (!window.confirm(`${next === 'INACTIVE' ? 'Ngừng hoạt động' : 'Kích hoạt'} team ${team.name}?`)) return
  try { await changeTeamStatus(team.id, next, team.version); await load() }
  catch (cause: any) { error.value = cause?.message ?? 'Không thể đổi trạng thái team' }
}
</script>

<template>
  <section><div class="page-heading"><div><h1>Team</h1><p>Quản lý phòng, trưởng nhóm và phạm vi thành viên.</p></div><Button label="Tạo team" icon="pi pi-plus" @click="openCreate" /></div><div v-if="loading" class="surface-card empty-page"><div><i class="pi pi-spin pi-spinner" /></div></div><div v-else-if="error" class="surface-card empty-page"><div><i class="pi pi-exclamation-triangle" /><h2>Không thể tải team</h2><p>{{ error }}</p><Button label="Thử lại" @click="load" /></div></div><div v-else class="entity-grid"><article v-for="team in teams" :key="team.id" class="surface-card entity-card"><div class="entity-card-head"><div class="team-mark"><i class="pi pi-sitemap" /></div><div><StatusBadge :value="team.status" /><Button icon="pi pi-pencil" text rounded size="small" aria-label="Sửa team" @click="openEdit(team)" /></div></div><h2>{{ team.name }}</h2><p>{{ team.description }}</p><div class="entity-meta"><span><i class="pi pi-users" /> {{ membersCount(team.id) }} thành viên</span><span><i class="pi pi-hashtag" /> {{ team.code }}</span></div><div class="entity-leader"><UserAvatar :name="leaders.get(team.id)?.fullName ?? 'Chưa gán'" :avatar-url="leaders.get(team.id)?.avatarUrl" class="member-avatar" /><div><small>Trưởng nhóm</small><strong>{{ leaders.get(team.id)?.fullName ?? 'Chưa gán' }}</strong></div><Button :label="team.status === 'ACTIVE' ? 'Ngừng team' : 'Kích hoạt'" text rounded size="small" :severity="team.status === 'ACTIVE' ? 'danger' : 'success'" @click="toggleStatus(team)" /></div></article></div><Dialog v-model:visible="formVisible" modal class="app-form-dialog" :header="editingId == null ? 'Tạo team' : 'Sửa team'" :style="{ width: 'min(520px, 94vw)' }"><form class="contract-form" @submit.prevent="saveTeam"><p v-if="formError" class="form-error form-span-2">{{ formError }}</p><FloatLabel variant="on"><InputText id="team-code" v-model="form.code" class="w-full" /><label for="team-code">Mã team *</label></FloatLabel><FloatLabel variant="on"><InputText id="team-name" v-model="form.name" class="w-full" /><label for="team-name">Tên team *</label></FloatLabel><FloatLabel variant="on"><InputText id="team-description" v-model="form.description" class="w-full" /><label for="team-description">Mô tả</label></FloatLabel><FloatLabel variant="on"><Select input-id="team-leader" v-model="leaderUserId" :options="users.filter((user) => user.status === 'ACTIVE' && ((editingId != null && user.teamId === editingId) || (user.role === 'ADMIN' && user.teamId == null)) && ['USER', 'LEADER', 'ADMIN'].includes(user.role))" option-label="fullName" option-value="id" class="w-full" /><label for="team-leader">Trưởng nhóm</label></FloatLabel><div class="form-actions form-span-2"><Button type="button" label="Hủy" text severity="secondary" @click="formVisible = false" /><Button type="submit" label="Lưu" icon="pi pi-check" :loading="saving" /></div></form></Dialog></section>
</template>
