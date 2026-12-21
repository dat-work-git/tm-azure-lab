<script setup lang="ts">
import { onMounted, ref } from 'vue'
import Button from 'primevue/button'
import { getDashboard } from '@/services/app-api'
import type { DashboardData } from '@/types'
import { formatMoney } from '@/utils/format'

const data = ref<DashboardData | null>(null)
const loading = ref(true)
const error = ref<string | null>(null)
async function load() {
  loading.value = true; error.value = null
  try { data.value = await getDashboard() }
  catch (cause: any) { error.value = cause?.message ?? 'Không thể tải doanh thu' }
  finally { loading.value = false }
}
onMounted(load)
</script>

<template>
  <section><div class="page-heading"><div><h1>Doanh thu</h1><p>Đối chiếu doanh thu backend trả về theo team và kỳ đang chọn.</p></div></div><div v-if="loading" class="surface-card empty-page"><div><i class="pi pi-spin pi-spinner" /></div></div><div v-else-if="error" class="surface-card empty-page"><div><i class="pi pi-exclamation-triangle" /><h2>Không thể tải doanh thu</h2><p>{{ error }}</p><Button label="Thử lại" @click="load" /></div></div><template v-else-if="data"><div class="kpi-grid"><article class="surface-card kpi-card"><div class="kpi-icon blue"><i class="pi pi-chart-line" /></div><div><span class="kpi-label">Tổng doanh thu trong kỳ</span><strong class="kpi-value">{{ formatMoney(data.revenue) }}</strong></div></article><article class="surface-card kpi-card"><div class="kpi-icon green"><i class="pi pi-file" /></div><div><span class="kpi-label">Hợp đồng đang hoạt động</span><strong class="kpi-value">{{ data.activeContracts }}</strong></div></article><article class="surface-card kpi-card"><div class="kpi-icon purple"><i class="pi pi-calendar" /></div><div><span class="kpi-label">Kỳ báo cáo</span><strong class="kpi-value">{{ data.periodLabel }}</strong></div></article></div><div class="surface-card performance-card"><div class="card-heading"><div><h2 class="section-title">Chi tiết theo team</h2><p>Doanh thu và hợp đồng chỉ tính trong kỳ báo cáo.</p></div></div><div v-if="data.teamPerformance.length === 0" class="empty-inline">Không có bảng team trong phạm vi tài khoản này.</div><div v-else class="table-scroll"><table class="performance-table"><thead><tr><th>Team</th><th>Trưởng nhóm</th><th>Doanh thu</th><th>Hợp đồng trong kỳ</th><th>Tỷ lệ báo lịch</th></tr></thead><tbody><tr v-for="item in data.teamPerformance" :key="item.team.id"><td><strong>{{ item.team.name }}</strong></td><td>{{ item.leader?.fullName ?? 'Chưa gán' }}</td><td class="money">{{ formatMoney(item.revenue) }}</td><td>{{ item.contracts }}</td><td>{{ item.total ? Math.round(item.scheduled / item.total * 100) : 0 }}%</td></tr></tbody></table></div></div></template></section>
</template>
