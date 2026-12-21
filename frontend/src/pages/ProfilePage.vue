<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import Button from 'primevue/button'
import FloatLabel from 'primevue/floatlabel'
import InputText from 'primevue/inputtext'
import Message from 'primevue/message'
import { useAuthStore } from '@/stores/auth'
import { changeMyPassword, getNotificationPreference, setNotificationPreference, updateUser, uploadMyAvatar, removeMyAvatar } from '@/services/app-api'
import type { NotificationPreference } from '@/types'
import { notificationPermission, registerCurrentDevice } from '@/services/push-client'
import { useRouter } from 'vue-router'
import UserAvatar from '@/components/UserAvatar.vue'

const auth = useAuthStore()
const router = useRouter()
const loggingOut = ref(false)
const changingPassword = ref(false)
const showPasswordForm = ref(false)
const editingProfile = ref(false)
const savingProfile = ref(false)
const profileError = ref<string | null>(null)
const avatarInput = ref<HTMLInputElement | null>(null)
const selectedAvatar = ref<File | null>(null)
const avatarPreviewUrl = ref<string | null>(null)
const avatarError = ref<string | null>(null)
const savingAvatar = ref(false)
const profileForm = ref({ fullName: '', email: '', phone: '' })
const passwordError = ref<string | null>(null)
const passwordForm = ref({ currentPassword: '', newPassword: '', confirmPassword: '' })
const notificationPreference = ref<NotificationPreference | null>(null)
const pushBusy = ref(false)
const pushStatus = ref<string | null>(null)
const pushPermission = ref<NotificationPermission | 'unsupported'>(notificationPermission())
watch(() => auth.user, (user) => {
  if (user) { profileForm.value = { fullName: user.fullName, email: user.email, phone: user.phone ?? '' } }
}, { immediate: true })

function clearAvatarSelection() {
  if (avatarPreviewUrl.value) URL.revokeObjectURL(avatarPreviewUrl.value)
  avatarPreviewUrl.value = null
  selectedAvatar.value = null
}

function chooseAvatar(event: Event) {
  const input = event.currentTarget as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file) return
  avatarError.value = null
  if (!['image/jpeg', 'image/png'].includes(file.type)) {
    avatarError.value = 'Chỉ hỗ trợ ảnh JPEG hoặc PNG.'
    return
  }
  if (file.size > 5 * 1024 * 1024) {
    avatarError.value = 'Ảnh đại diện tối đa 5 MB.'
    return
  }
  clearAvatarSelection()
  selectedAvatar.value = file
  avatarPreviewUrl.value = URL.createObjectURL(file)
}

async function saveAvatar() {
  if (!auth.user || !selectedAvatar.value || savingAvatar.value) return
  avatarError.value = null
  savingAvatar.value = true
  try {
    auth.user = await uploadMyAvatar(selectedAvatar.value, auth.user.version ?? 0)
    clearAvatarSelection()
  } catch (error: any) {
    avatarError.value = error?.message ?? 'Không thể cập nhật ảnh đại diện.'
  } finally { savingAvatar.value = false }
}

async function removeAvatar() {
  if (!auth.user || !auth.user.avatarUrl || savingAvatar.value) return
  avatarError.value = null
  savingAvatar.value = true
  try {
    auth.user = await removeMyAvatar(auth.user.version ?? 0)
  } catch (error: any) {
    avatarError.value = error?.message ?? 'Không thể xóa ảnh đại diện.'
  } finally { savingAvatar.value = false }
}

async function saveProfile() {
  if (!auth.user) return
  profileError.value = null; savingProfile.value = true
  try { auth.user = await updateUser(auth.user.id, { ...profileForm.value, expectedVersion: auth.user.version }); editingProfile.value = false }
  catch (error: any) { profileError.value = error?.message ?? 'Không thể cập nhật hồ sơ.' }
  finally { savingProfile.value = false }
}

async function logoutAll() {
  loggingOut.value = true
  try { await auth.logoutAll(); await router.push({ name: 'login', query: { reason: 'logout-all' } }) } finally { loggingOut.value = false }
}

async function changePassword() {
  passwordError.value = null
  if (passwordForm.value.newPassword !== passwordForm.value.confirmPassword) {
    passwordError.value = 'Mật khẩu xác nhận không khớp.'
    return
  }
  changingPassword.value = true
  try {
    await changeMyPassword(passwordForm.value.currentPassword, passwordForm.value.newPassword)
    auth.clear()
    await router.push({ name: 'login', query: { reason: 'password-changed' } })
  } catch (error: any) {
    passwordError.value = error?.message ?? 'Không thể đổi mật khẩu.'
  } finally {
    changingPassword.value = false
  }
}

async function loadNotificationPreference() {
  try {
    notificationPreference.value = await getNotificationPreference()
    pushPermission.value = notificationPermission()
    if (notificationPreference.value.effectiveEnabled && pushPermission.value === 'granted') {
      try { await registerCurrentDevice(false) } catch { /* Inbox remains available without this browser's push binding. */ }
    }
  } catch (error: any) { pushStatus.value = error?.message ?? 'Không tải được cài đặt thông báo.' }
}

async function changePushPreference(enabled: boolean) {
  pushStatus.value = null
  try {
    notificationPreference.value = await setNotificationPreference(enabled)
    if (!enabled) pushStatus.value = 'Thông báo trong ứng dụng vẫn hoạt động; chỉ tắt push trên các thiết bị.'
    else if (!notificationPreference.value.effectiveEnabled) pushStatus.value = 'Push chưa được bật ở cấu hình hệ thống; inbox trong ứng dụng vẫn dùng được.'
  } catch (error: any) { pushStatus.value = error?.message ?? 'Không cập nhật được cài đặt thông báo.' }
}

async function enableDevicePush() {
  pushStatus.value = null
  pushBusy.value = true
  try {
    if (!notificationPreference.value?.userEnabled) notificationPreference.value = await setNotificationPreference(true)
    if (!notificationPreference.value.effectiveEnabled) throw new Error('Push đang tắt ở cấu hình hệ thống; hãy dùng inbox trong ứng dụng hoặc nhờ quản trị viên bật FCM.')
    await registerCurrentDevice(true)
    pushPermission.value = notificationPermission()
    pushStatus.value = 'Thiết bị này đã đăng ký nhận thông báo.'
  } catch (error: any) {
    pushPermission.value = notificationPermission()
    pushStatus.value = error?.message ?? 'Không thể bật thông báo trên thiết bị này.'
  } finally { pushBusy.value = false }
}

onMounted(loadNotificationPreference)
onBeforeUnmount(clearAvatarSelection)
</script>

<template>
  <section>
    <div class="page-heading">
      <div>
        <h1>Cá nhân</h1>
        <p>Thông tin tài khoản và phiên đăng nhập hiện tại.</p>
      </div>
    </div>
    <div class="profile-grid">
      <article class="surface-card profile-card">
        <div class="profile-avatar-editor">
          <UserAvatar :name="auth.user?.fullName" :avatar-url="avatarPreviewUrl ?? auth.user?.avatarUrl" class="profile-avatar" />
          <div class="profile-avatar-actions">
            <input ref="avatarInput" class="profile-avatar-input" type="file" accept="image/jpeg,image/png" @change="chooseAvatar" />
            <Button label="Chọn ảnh" icon="pi pi-image" outlined :disabled="savingAvatar" @click="avatarInput?.click()" />
            <Button v-if="selectedAvatar" label="Lưu ảnh" icon="pi pi-check" :loading="savingAvatar" @click="saveAvatar" />
            <Button v-if="selectedAvatar" label="Bỏ chọn" text severity="secondary" :disabled="savingAvatar" @click="clearAvatarSelection" />
            <Button v-else-if="auth.user?.avatarUrl" label="Xóa ảnh" icon="pi pi-trash" text severity="danger" :loading="savingAvatar" @click="removeAvatar" />
          </div>
        </div>
        <Message v-if="avatarError" severity="error" :closable="false">{{ avatarError }}</Message>
        <h2>{{ auth.user?.fullName }}</h2>
        <p>{{ auth.user?.username }} · {{ auth.user?.role }}</p>

        <div class="profile-details">
          <Message v-if="profileError" severity="error" :closable="false">{{ profileError }}</Message>
          <FloatLabel variant="on"><InputText id="profile-name" v-model="profileForm.fullName" class="w-full" :readonly="!editingProfile" /><label for="profile-name">Họ và tên</label></FloatLabel>
          <FloatLabel variant="on"><InputText id="profile-email" v-model="profileForm.email" class="w-full" type="email" :readonly="!editingProfile" /><label for="profile-email">Email</label></FloatLabel>
          <FloatLabel variant="on"><InputText id="profile-phone" v-model="profileForm.phone" class="w-full" :readonly="!editingProfile" /><label for="profile-phone">Số điện thoại</label></FloatLabel>
        </div>
        <Button :label="editingProfile ? 'Lưu hồ sơ' : 'Sửa hồ sơ'" :icon="editingProfile ? 'pi pi-check' : 'pi pi-pencil'" outlined :loading="savingProfile" @click="editingProfile ? saveProfile() : editingProfile = true" />
        <Button v-if="editingProfile" label="Hủy" text severity="secondary" @click="editingProfile = false; profileForm = { fullName: auth.user?.fullName ?? '', email: auth.user?.email ?? '', phone: auth.user?.phone ?? '' }" />
        <Button label="Đổi mật khẩu" icon="pi pi-lock" outlined @click="showPasswordForm = !showPasswordForm" />

        <form v-if="showPasswordForm" class="password-form" @submit.prevent="changePassword">
          <Message v-if="passwordError" severity="error" :closable="false">{{ passwordError }}</Message>
          <FloatLabel variant="on"><InputText id="current-password" v-model="passwordForm.currentPassword" type="password" autocomplete="current-password" class="w-full" required /><label for="current-password">Mật khẩu hiện tại</label></FloatLabel>
          <FloatLabel variant="on"><InputText id="new-password" v-model="passwordForm.newPassword" type="password" autocomplete="new-password" class="w-full" minlength="10" maxlength="128" required /><label for="new-password">Mật khẩu mới (ít nhất 10 ký tự)</label></FloatLabel>
          <FloatLabel variant="on"><InputText id="confirm-password" v-model="passwordForm.confirmPassword" type="password" autocomplete="new-password" class="w-full" minlength="10" maxlength="128" required /><label for="confirm-password">Nhập lại mật khẩu mới</label></FloatLabel>
          <Button type="submit" label="Lưu mật khẩu" icon="pi pi-check" :loading="changingPassword" />
        </form>
      </article>

      <div class="profile-side-stack">
        <article class="surface-card security-card">
          <div class="card-heading"><div><h2 class="section-title">Thông báo</h2><p>Inbox trong app luôn hoạt động; push chỉ gửi khi thiết bị và hệ thống cho phép.</p></div><i class="pi pi-bell security-icon" /></div>
          <div class="security-row"><span>Push của tài khoản</span><label class="preference-toggle"><input type="checkbox" :checked="notificationPreference?.userEnabled ?? true" @change="changePushPreference(($event.target as HTMLInputElement).checked)" /><span>{{ notificationPreference?.userEnabled ? 'Đang bật' : 'Đang tắt' }}</span></label></div>
          <div class="security-row"><span>Quyền trình duyệt</span><strong>{{ pushPermission === 'unsupported' ? 'Không hỗ trợ' : pushPermission === 'granted' ? 'Đã cấp' : pushPermission === 'denied' ? 'Đã chặn' : 'Chưa hỏi' }}</strong></div>
          <Message v-if="pushStatus" severity="info" :closable="false" class="push-status-message">{{ pushStatus }}</Message>
          <Button label="Bật thông báo trên thiết bị này" icon="pi pi-bell" :loading="pushBusy" :disabled="!notificationPreference?.effectiveEnabled" @click="enableDevicePush" />
        </article>
        <article class="surface-card security-card">
          <div class="card-heading"><div><h2 class="section-title">Bảo mật phiên</h2><p>Session được duy trì bằng cookie HttpOnly của backend.</p></div><i class="pi pi-shield security-icon" /></div>
          <div class="security-row"><span>Phiên hiện tại</span><strong class="success-text">Đang hoạt động</strong></div>
          <div class="security-row"><span>Token frontend</span><strong>Không lưu</strong></div>
          <Button label="Đăng xuất tất cả thiết bị" icon="pi pi-sign-out" severity="danger" outlined :loading="loggingOut" @click="logoutAll" />
        </article>
      </div>
    </div>
  </section>
</template>
