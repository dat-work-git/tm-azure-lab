<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import UserAvatar from '@/components/UserAvatar.vue'
import Button from 'primevue/button'
import Drawer from 'primevue/drawer'
import Menu from 'primevue/menu'
import AssistantChatPanel from '@/components/assistant/AssistantChatPanel.vue'
import { useAuthStore } from '@/stores/auth'
import { isAdminRole } from '@/utils/permissions'
import { getNotificationPreference, getNotificationUnreadCount, listNotifications, markNotificationRead } from '@/services/app-api'
import { notificationPermission, registerCurrentDevice } from '@/services/push-client'
import type { NotificationItem } from '@/types'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()
const drawerVisible = ref(false)
const accountMenu = ref<InstanceType<typeof Menu> | null>(null)
const notificationOpen = ref(false)
const notifications = ref<NotificationItem[]>([])
const unreadCount = ref(0)
let notificationTimer: ReturnType<typeof setInterval> | undefined

const isAdmin = computed(() => isAdminRole(auth.user?.role))
const isLeader = computed(() => auth.user?.role === 'LEADER')

const menuItems = computed(() => {
  const items = [
    { label: 'Tổng quan', icon: 'pi pi-home', to: '/dashboard' },
    { label: 'Lịch làm', icon: 'pi pi-calendar', to: '/schedule' },
    { label: 'Báo cáo ngày', icon: 'pi pi-chart-bar', to: '/daily-reports' },
    { label: 'Hợp đồng', icon: 'pi pi-file', to: '/contracts' },
    { label: 'Bảng lương', icon: 'pi pi-wallet', to: '/payroll' }
  ]
  if (isAdmin.value) items.push({ label: 'Team', icon: 'pi pi-sitemap', to: '/teams' }, { label: 'Thành viên', icon: 'pi pi-users', to: '/members' }, { label: 'Nhật ký', icon: 'pi pi-history', to: '/audit' })
  if (isLeader.value) items.push({ label: 'Thành viên', icon: 'pi pi-users', to: '/members' })
  return items
})

const accountItems = [
  { label: 'Cá nhân', icon: 'pi pi-user', command: () => router.push('/profile') },
  { separator: true },
  { label: 'Đăng xuất', icon: 'pi pi-sign-out', command: async () => { await auth.logout(); router.push('/login') } }
]

const pageTitle = computed(() => {
  const found = menuItems.value.find((item) => item.to === route.path)
  return (route.meta.title as string | undefined) ?? found?.label ?? 'Tổng quan'
})

async function refreshNotifications() {
  if (!auth.isAuthenticated) return
  try {
    const [page, count] = await Promise.all([listNotifications(0, 8), getNotificationUnreadCount()])
    notifications.value = page.content
    unreadCount.value = count
  } catch { /* Keep the app usable if inbox is temporarily unavailable. */ }
}

async function syncPushBindingForCurrentAccount() {
  try {
    const preference = await getNotificationPreference()
    if (preference.effectiveEnabled && notificationPermission() === 'granted') await registerCurrentDevice(false)
  } catch { /* Do not prompt on login; profile settings can enable this device explicitly. */ }
}

async function openNotification(item: NotificationItem) {
  notificationOpen.value = false
  try { if (!item.read) await markNotificationRead(item.id) } catch { /* A subsequent inbox refresh can reconcile this. */ }
  await refreshNotifications()
  const target = item.targetPath.startsWith('/') && !item.targetPath.startsWith('//') ? item.targetPath : '/daily-reports'
  await router.push(target)
}

function handlePushReceived() { void refreshNotifications() }

watch(() => auth.user?.id, () => {
  notifications.value = []
  unreadCount.value = 0
  notificationOpen.value = false
  if (auth.isAuthenticated) {
    void refreshNotifications()
    void syncPushBindingForCurrentAccount()
  }
})

onMounted(() => {
  void refreshNotifications()
  void syncPushBindingForCurrentAccount()
  notificationTimer = setInterval(() => { if (document.visibilityState === 'visible') void refreshNotifications() }, 60_000)
  window.addEventListener('tm:push-received', handlePushReceived)
})
onUnmounted(() => {
  if (notificationTimer) clearInterval(notificationTimer)
  window.removeEventListener('tm:push-received', handlePushReceived)
})
</script>

<template>
  <div class="app-shell">
    <aside class="sidebar">
      <div class="brand-block">
        <img class="brand-logo" src="/branding/ifd-icon-48.png" alt="" />
        <div>
          <strong>IFD</strong>
          <small>Quản lý đội ngũ</small>
        </div>
      </div>
      <nav class="sidebar-nav">
        <RouterLink v-for="item in menuItems" :key="item.to" :to="item.to" class="nav-item" :class="{ active: route.path === item.to }">
          <i :class="item.icon" />
          <span>{{ item.label }}</span>
        </RouterLink>
      </nav>
      <div class="sidebar-footer">
        <div class="sidebar-hint"><i class="pi pi-shield" /><span>Session bảo mật</span></div>
      </div>
    </aside>

    <Drawer v-model:visible="drawerVisible" position="left" class="mobile-drawer">
      <template #header>
        <div class="brand-block compact"><img class="brand-logo" src="/branding/ifd-icon-48.png" alt="" /><strong>IFD</strong></div>
      </template>
      <nav class="drawer-nav">
        <RouterLink v-for="item in menuItems" :key="item.to" :to="item.to" class="nav-item" :class="{ active: route.path === item.to }" @click="drawerVisible = false">
          <i :class="item.icon" /><span>{{ item.label }}</span>
        </RouterLink>
      </nav>
    </Drawer>

    <main class="main-shell">
      <header class="topbar">
        <div class="topbar-left">
          <Button class="mobile-menu-button" text rounded icon="pi pi-bars" aria-label="Mở menu" @click="drawerVisible = true" />
          <div class="breadcrumb"><span>IFD</span><i class="pi pi-angle-right" /><strong>{{ pageTitle }}</strong></div>
        </div>
        <div class="topbar-actions">
          <div class="notification-menu-wrap">
            <button class="notification-button" type="button" aria-label="Thông báo" :aria-expanded="notificationOpen" @click="notificationOpen = !notificationOpen"><i class="pi pi-bell" /><span v-if="unreadCount" class="notification-badge">{{ unreadCount > 9 ? '9+' : unreadCount }}</span></button>
            <section v-if="notificationOpen" class="notification-popover surface-card">
              <div class="notification-popover-heading"><strong>Thông báo</strong><span>{{ unreadCount }} chưa đọc</span></div>
              <button v-for="item in notifications" :key="item.id" type="button" class="notification-item" :class="{ unread: !item.read && !item.resolved }" @click="openNotification(item)"><span class="notification-item-icon"><i :class="item.type === 'DAILY_REPORT_REMINDER' ? 'pi pi-chart-bar' : 'pi pi-bell'" /></span><span class="notification-item-copy"><strong>{{ item.title }}</strong><small>{{ item.body }}</small><em>{{ new Date(item.createdAt).toLocaleString('vi-VN') }}</em></span><span v-if="!item.read && !item.resolved" class="notification-unread-dot" /></button>
              <div v-if="!notifications.length" class="notification-empty"><i class="pi pi-inbox" /><span>Chưa có thông báo mới</span></div>
              <RouterLink class="notification-footer-link" to="/daily-reports" @click="notificationOpen = false">Mở báo cáo ngày</RouterLink>
            </section>
          </div>
          <button class="profile-trigger" type="button" @click="accountMenu?.toggle($event)">
            <UserAvatar :name="auth.user?.fullName" :avatar-url="auth.user?.avatarUrl" class="user-avatar" />
            <span class="profile-copy"><strong>{{ auth.user?.fullName }}</strong><small>{{ auth.user?.role }}</small></span>
            <i class="pi pi-chevron-down" />
          </button>
          <Menu ref="accountMenu" :model="accountItems" :popup="true" />
        </div>
      </header>

      <div class="content-shell">
        <RouterView />
      </div>

      <nav class="mobile-bottom-nav">
        <RouterLink to="/dashboard" :class="{ active: route.path === '/dashboard' }"><i class="pi pi-home" /><span>Tổng quan</span></RouterLink>
        <RouterLink to="/schedule" :class="{ active: route.path === '/schedule' }"><i class="pi pi-calendar" /><span>Lịch làm</span></RouterLink>
        <RouterLink to="/daily-reports" :class="{ active: route.path === '/daily-reports' }"><i class="pi pi-chart-bar" /><span>Báo cáo</span></RouterLink>
        <RouterLink to="/contracts" :class="{ active: route.path === '/contracts' }"><i class="pi pi-file" /><span>Hợp đồng</span></RouterLink>
        <RouterLink to="/profile" :class="{ active: route.path === '/profile' }"><i class="pi pi-user" /><span>Cá nhân</span></RouterLink>
      </nav>
    </main>
    <AssistantChatPanel v-if="auth.isAuthenticated" />
  </div>
</template>
