import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import type { User } from '@/types'
import { ensureAppCsrf, login as apiLogin, logout as apiLogout, logoutAll as apiLogoutAll, me } from '@/services/app-api'

export const useAuthStore = defineStore('auth', () => {
  const user = ref<User | null>(null)
  const initialized = ref(false)
  const loading = ref(false)
  const unavailable = ref(false)
  let bootstrapPromise: Promise<void> | null = null

  const isAuthenticated = computed(() => user.value !== null)

  async function bootstrap() {
    if (initialized.value) return
    if (bootstrapPromise) return bootstrapPromise
    loading.value = true
    bootstrapPromise = (async () => {
      try {
        await ensureAppCsrf()
        user.value = await me()
        unavailable.value = false
      } catch (error: any) {
        user.value = null
        unavailable.value = error?.status !== 401
      } finally {
        initialized.value = true
        loading.value = false
        bootstrapPromise = null
      }
    })()
    return bootstrapPromise
  }

  async function login(username: string, password: string) {
    loading.value = true
    try {
      user.value = await apiLogin(username, password)
      initialized.value = true
      unavailable.value = false
    } finally {
      loading.value = false
    }
  }

  async function logout() {
    await apiLogout()
    user.value = null
    if (typeof window !== 'undefined') window.localStorage.setItem('tm:logout-at', String(Date.now()))
  }

  async function logoutAll() {
    await apiLogoutAll()
    user.value = null
    if (typeof window !== 'undefined') window.localStorage.setItem('tm:logout-at', String(Date.now()))
  }

  function clear() {
    user.value = null
    initialized.value = true
  }

  if (typeof window !== 'undefined') {
    window.addEventListener('storage', (event) => {
      if (event.key === 'tm:logout-at') clear()
    })
  }

  async function retryBootstrap() {
    initialized.value = false
    unavailable.value = false
    await bootstrap()
  }

  return { user, initialized, loading, unavailable, isAuthenticated, bootstrap, retryBootstrap, login, logout, logoutAll, clear }
})
