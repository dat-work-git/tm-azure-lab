<script setup lang="ts">
import Button from 'primevue/button'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()

async function retry() {
  await auth.retryBootstrap()
  if (!auth.unavailable) {
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/dashboard'
    await router.push(redirect)
  }
}
</script>

<template>
  <main class="login-page"><section class="login-form-wrap"><div class="login-card"><div class="empty-page"><div><i class="pi pi-cloud" /><h2>Không kết nối được máy chủ</h2><p>Phiên đăng nhập chưa bị xem là hết hạn. Kiểm tra backend/network rồi thử lại.</p><Button label="Thử kết nối lại" icon="pi pi-refresh" :loading="auth.loading" @click="retry" /></div></div></div></section></main>
</template>
