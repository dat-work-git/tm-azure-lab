import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', name: 'login', component: () => import('@/pages/LoginPage.vue'), meta: { public: true } },
    { path: '/service-unavailable', name: 'service-unavailable', component: () => import('@/pages/ServiceUnavailablePage.vue'), meta: { public: true } },
    {
      path: '/',
      component: () => import('@/layouts/AppLayout.vue'),
      children: [
        { path: '', redirect: '/dashboard' },
        { path: 'dashboard', name: 'dashboard', component: () => import('@/pages/DashboardPage.vue') },
        { path: 'contracts', name: 'contracts', component: () => import('@/pages/ContractsPage.vue') },
        { path: 'schedule', name: 'schedule', component: () => import('@/pages/SchedulePage.vue'), meta: { title: 'Lịch làm' } },
        { path: 'daily-reports', name: 'daily-reports', component: () => import('@/pages/DailyReportsPage.vue'), meta: { title: 'Báo cáo ngày' } },
        { path: 'teams', name: 'teams', component: () => import('@/pages/TeamsPage.vue'), meta: { title: 'Team', roles: ['SYSTEM_ADMIN', 'DIRECTOR', 'ADMIN'] } },
        { path: 'members', name: 'members', component: () => import('@/pages/MembersPage.vue'), meta: { title: 'Thành viên', roles: ['SYSTEM_ADMIN', 'DIRECTOR', 'ADMIN', 'LEADER'] } },
        { path: 'revenue', name: 'revenue', component: () => import('@/pages/RevenuePage.vue'), meta: { title: 'Doanh thu' } },
        { path: 'payroll', name: 'payroll', component: () => import('@/pages/PayrollPage.vue'), meta: { title: 'Bảng lương' } },
        { path: 'audit', name: 'audit', component: () => import('@/pages/AuditPage.vue'), meta: { title: 'Nhật ký', roles: ['SYSTEM_ADMIN', 'DIRECTOR', 'ADMIN'] } },
        { path: 'profile', name: 'profile', component: () => import('@/pages/ProfilePage.vue'), meta: { title: 'Cá nhân' } }
      ]
    },
    { path: '/:pathMatch(.*)*', redirect: '/dashboard' }
  ]
})

router.beforeEach(async (to) => {
  const auth = useAuthStore()
  await auth.bootstrap()
  if (auth.unavailable && to.name !== 'service-unavailable') return { name: 'service-unavailable', query: { redirect: to.fullPath } }
  if (to.meta.public && auth.isAuthenticated) return '/dashboard'
  if (!to.meta.public && !auth.isAuthenticated) return { name: 'login', query: { redirect: to.fullPath } }
  const roles = to.meta.roles as string[] | undefined
  if (roles && (!auth.user || !roles.includes(auth.user.role))) return { name: 'dashboard' }
  return true
})

export default router
