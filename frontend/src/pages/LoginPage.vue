<script setup lang="ts">
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import Button from 'primevue/button'
import FloatLabel from 'primevue/floatlabel'
import InputText from 'primevue/inputtext'
import Password from 'primevue/password'
import { useAuthStore } from '@/stores/auth'
import { apiMode } from '@/services/app-api'
import MockLoginHints from '@/components/MockLoginHints.vue'

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()
const isMock = apiMode === 'mock'
const username = ref(isMock ? 'admin.demo' : '')
const password = ref(isMock ? 'Demo@12345' : '')
const error = ref('')

async function submit() {
  error.value = ''
  try {
    await auth.login(username.value, password.value)
    router.push(safeRedirect(route.query.redirect))
  } catch (err) {
    error.value = err instanceof Error ? err.message : 'Không thể đăng nhập'
  }
}

function applyPersona(value: { username: string; password: string }) {
  username.value = value.username
  password.value = value.password
}

function safeRedirect(value: unknown) {
  if (typeof value !== 'string' || !value.startsWith('/') || value.startsWith('//') || value.includes('\\')) return '/dashboard'
  return value
}
</script>

<template>
  <main class="login-page">
    <section class="login-visual">
      <div class="login-kicker"><img class="brand-logo" src="/branding/ifd-icon-48.png" alt="" /> IFD</div>
      <h1>Kết nối đội ngũ.<br />Tạo dựng giá trị.</h1>
      <p>Một không gian gọn gàng để phòng kinh doanh theo dõi lịch làm, hợp đồng và doanh thu theo đúng phạm vi của mình.</p>
    </section>
    <section class="login-form-wrap">
      <form class="login-card" @submit.prevent="submit">
        <h2>Chào mừng trở lại</h2>
        <p>Đăng nhập để tiếp tục công việc của bạn.</p>
        <div class="login-fields">
          <FloatLabel variant="on">
            <InputText id="username" v-model="username" class="w-full" autocomplete="username" />
            <label for="username">Tên đăng nhập</label>
          </FloatLabel>
          <FloatLabel variant="on">
            <Password id="password" v-model="password" class="w-full" input-class="w-full" :feedback="false" toggle-mask autocomplete="current-password" />
            <label for="password">Mật khẩu</label>
          </FloatLabel>
          <p v-if="error" class="login-error"><i class="pi pi-exclamation-circle" /> {{ error }}</p>
          <Button type="submit" label="Đăng nhập" icon="pi pi-arrow-right" icon-pos="right" :loading="auth.loading" class="w-full" />
        </div>
        <MockLoginHints v-if="isMock" @select="applyPersona" />
      </form>
    </section>
  </main>
</template>
