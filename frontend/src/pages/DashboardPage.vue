<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import UserAvatar from '@/components/UserAvatar.vue'
import Button from 'primevue/button'
import Select from 'primevue/select'
import { Line } from 'vue-chartjs'
import { Chart as ChartJS, CategoryScale, Filler, Legend, LinearScale, LineElement, PointElement, Tooltip } from 'chart.js'
import type { DashboardData, UserSummary } from '@/types'
import { getDashboard } from '@/services/app-api'
import { useAuthStore } from '@/stores/auth'
import { isAdminRole } from '@/utils/permissions'
import { formatMoney } from '@/utils/format'
import { formatDateLabel, formatDateOnly } from '@/utils/date'
import TeamRevenueSummaryCard from '@/components/TeamRevenueSummaryCard.vue'

ChartJS.register(CategoryScale, Filler, Legend, LinearScale, LineElement, PointElement, Tooltip)

const auth = useAuthStore()
const router = useRouter()
const loading = ref(true)
const error = ref<string | null>(null)
const data = ref<DashboardData | null>(null)
const period = ref('Tuần này')
const periods = ['Tuần này', 'Tháng này']
const todayLabel = computed(() => formatDateLabel(formatDateOnly(new Date())))
const periodMode = computed(() => period.value === 'Tháng này' ? 'month' : 'week')

const chartData = computed(() => ({
  labels: data.value?.trend.map((item) => item.label) ?? [],
  datasets: [{
    label: 'Doanh thu',
    data: data.value?.trend.map((item) => item.value / 1_000_000) ?? [],
    borderColor: '#4f46e5',
    backgroundColor: 'rgba(79, 70, 229, 0.14)',
    fill: true,
    tension: .38,
    pointRadius: 4,
    pointHoverRadius: 7,
    pointBackgroundColor: '#fff',
    pointBorderWidth: 3
  }]
}))
const hasRevenueData = computed(() => data.value?.trend.some((item) => item.value > 0) ?? false)
const chartOptions = {
  responsive: true,
  maintainAspectRatio: false,
  plugins: { legend: { display: false }, tooltip: { backgroundColor: '#0f172a', padding: 11, cornerRadius: 10, callbacks: { label: (ctx: { raw: unknown }) => `${formatMoney(Number(ctx.raw) * 1_000_000)}` } } },
  scales: {
    x: { grid: { display: false }, ticks: { color: '#64748b', font: { size: 11 } } },
    y: { beginAtZero: true, grid: { color: '#eef2f6' }, ticks: { color: '#64748b', font: { size: 11 }, callback: (value: string | number) => `${value}M` } }
  }
}

const canSeeTeams = computed(() => isAdminRole(auth.user?.role))
const canSeeTeamPerformance = computed(() => ['SYSTEM_ADMIN', 'DIRECTOR', 'ADMIN', 'LEADER'].includes(auth.user?.role ?? ''))
const performanceTitle = computed(() => canSeeTeams.value ? 'Hiệu suất theo team' : 'Hiệu suất team của tôi')
function openSchedule() { void router.push('/schedule') }

async function load() {
  loading.value = true
  error.value = null
  try {
    data.value = await getDashboard(periodMode.value)
  } catch (cause: any) {
    data.value = null
    error.value = cause?.message ?? 'Không thể tải dashboard'
  } finally {
    loading.value = false
  }
}

onMounted(load)
watch(period, () => { void load() })
</script>

<template>
  <section>
    <div class="page-heading">
      <div>
        <h1>{{ canSeeTeams ? 'Tổng quan phòng' : 'Tổng quan của tôi' }}</h1>
        <p>Theo dõi hiệu suất, doanh thu và lịch làm trong kỳ này.</p>
      </div>
      <div class="page-heading-actions">
        <Select v-model="period" :options="periods" class="filter-control" />
        <Button label="Xuất báo cáo" icon="pi pi-download" outlined severity="secondary" />
      </div>
    </div>

    <div v-if="loading" class="kpi-grid">
      <div v-for="item in 3" :key="item" class="surface-card kpi-card"><div class="kpi-icon blue" /><div><span class="kpi-label">Đang tải dữ liệu...</span><strong class="kpi-value">—</strong></div></div>
    </div>

    <div v-else-if="error" class="surface-card empty-page"><div><i class="pi pi-exclamation-triangle" /><h2>Không thể tải dashboard</h2><p>{{ error }}</p><Button label="Thử lại" @click="load" /></div></div>

    <template v-else-if="data">
      <div class="kpi-grid">
        <article class="surface-card kpi-card"><div class="kpi-icon blue"><i class="pi pi-chart-line" /></div><div><span class="kpi-label">Doanh thu kỳ này</span><strong class="kpi-value money">{{ formatMoney(data.revenue) }}</strong><span class="kpi-change"><i class="pi pi-arrow-up" /> {{ data.revenueChange == null ? 'Chưa có dữ liệu so sánh' : `${data.revenueChange}% so với kỳ trước` }}</span></div></article>
        <article class="surface-card kpi-card"><div class="kpi-icon green"><i class="pi pi-file" /></div><div><span class="kpi-label">Hợp đồng trong kỳ</span><strong class="kpi-value">{{ data.contractsInPeriod }}</strong><span class="kpi-change"><i class="pi pi-arrow-up" /> {{ data.contractsChange == null ? 'Chưa có dữ liệu so sánh' : `${data.contractsChange}% so với kỳ trước` }}</span></div></article>
        <article class="surface-card kpi-card"><div class="kpi-icon purple"><i class="pi pi-users" /></div><div><span class="kpi-label">Nhân sự đã báo lịch</span><strong class="kpi-value">{{ data.staffScheduled }} / {{ data.staffTotal }}</strong><span class="kpi-change muted">Theo lịch làm hôm nay</span></div></article>
      </div>

      <div class="dashboard-grid">
        <article class="surface-card dashboard-card">
          <div class="card-heading"><div><h2 class="section-title">Doanh thu theo ngày</h2><div class="chart-total">{{ formatMoney(data.revenue) }} <span v-if="data.revenueChange != null"><i class="pi pi-arrow-up" /> {{ data.revenueChange }}%</span></div></div><Select model-value="Doanh thu" :options="['Doanh thu']" class="chart-select" /></div>
          <div v-if="hasRevenueData" class="chart-wrap"><Line :data="chartData" :options="chartOptions" /></div>
          <div v-else class="chart-wrap chart-empty"><i class="pi pi-chart-line" /><span>Chưa có doanh thu trong kỳ này</span><small>{{ data.periodLabel }}</small></div>
        </article>
        <article class="surface-card dashboard-card">
          <div class="card-heading"><div><h2 class="section-title">Lịch làm hôm nay</h2><p>{{ todayLabel }}</p></div><Button label="Xem tất cả" link size="small" @click="openSchedule" /></div>
          <div class="shift-list">
            <div v-for="item in data.todayShifts" :key="item.shift.id" class="shift-row">
              <div class="shift-icon" :class="{ night: item.shift.code === 'AFTERNOON' }"><i :class="item.shift.code === 'MORNING' ? 'pi pi-sun' : 'pi pi-moon'" /></div>
              <div><strong class="shift-title">{{ item.shift.name }}</strong><span class="shift-time">{{ item.shift.startTime.slice(0, 5) }} – {{ item.shift.endTime.slice(0, 5) }}</span></div>
              <div class="shift-count"><strong>{{ item.scheduled }}/{{ item.total }}</strong> đã báo lịch</div>
            </div>
          </div>
        </article>
      </div>

      <article v-if="canSeeTeamPerformance && !canSeeTeams" class="surface-card performance-card">
        <div class="card-heading"><div><h2 class="section-title">{{ performanceTitle }}</h2><p>Doanh thu và độ phủ lịch trong kỳ</p></div><Button v-if="data.teamPerformance.length" label="Xem báo cáo" link size="small" /></div>
        <div v-if="data.teamPerformance.length" class="table-scroll">
          <table class="performance-table">
            <thead><tr><th>Team</th><th>Trưởng nhóm</th><th>Doanh thu</th><th>Hợp đồng trong kỳ</th><th>Nhân sự</th><th>Tỷ lệ báo lịch</th></tr></thead>
            <tbody>
              <tr v-for="item in data.teamPerformance" :key="item.team.id">
                <td><strong>{{ item.team.name }}</strong></td>
                <td><div class="member-inline"><UserAvatar :name="item.leader?.fullName ?? 'Chưa gán'" :avatar-url="item.leader?.avatarUrl" class="member-avatar" />{{ item.leader?.fullName ?? 'Chưa gán' }}</div></td>
                <td class="money">{{ formatMoney(item.revenue) }}</td>
                <td>{{ item.contracts }}</td>
                <td>{{ item.scheduled }} / {{ item.total }}</td>
                <td class="progress-cell"><div class="progress-label"><span>{{ item.total ? Math.round(item.scheduled / item.total * 100) : 0 }}%</span></div><div class="progress-bar"><span :style="{ width: `${item.total ? Math.round(item.scheduled / item.total * 100) : 0}%` }" /></div></td>
              </tr>
            </tbody>
          </table>
        </div>
        <div v-else class="chart-empty performance-empty"><i class="pi pi-users" /><span>Chưa có team để hiển thị</span><small>Liên hệ quản trị viên để được gán team.</small></div>
      </article>
    </template>
    <TeamRevenueSummaryCard v-if="canSeeTeams" />
  </section>
</template>
