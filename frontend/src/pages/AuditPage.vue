<script setup lang="ts">
import { onMounted, ref } from 'vue'
import Button from 'primevue/button'
import FloatLabel from 'primevue/floatlabel'
import InputNumber from 'primevue/inputnumber'
import InputText from 'primevue/inputtext'
import { listAuditLogs } from '@/services/app-api'
import type { AuditLog } from '@/types'

const logs = ref<AuditLog[]>([])
const entityType = ref('')
const entityId = ref<number | null>(null)
const loading = ref(true)
const error = ref<string | null>(null)

function json(value: unknown) {
  if (value == null) return '—'
  try { return JSON.stringify(value) } catch { return '—' }
}

async function load() {
  loading.value = true
  error.value = null
  try { logs.value = await listAuditLogs({ entityType: entityType.value, entityId: entityId.value ?? undefined, size: 100 }) }
  catch (cause: any) { error.value = cause?.message ?? 'Không thể tải nhật ký hệ thống' }
  finally { loading.value = false }
}

onMounted(load)
</script>

<template>
  <section>
    <div class="page-heading"><div><h1>Nhật ký hệ thống</h1><p>Read-only audit log cho các thay đổi quản trị và nghiệp vụ.</p></div></div>
    <div class="surface-card contracts-toolbar">
      <FloatLabel variant="on" class="filter-control"><InputText id="audit-entity" v-model="entityType" class="w-full" /><label for="audit-entity">Loại dữ liệu</label></FloatLabel>
      <FloatLabel variant="on" class="filter-control"><InputNumber id="audit-id" v-model="entityId" class="w-full" :min="1" /><label for="audit-id">ID dữ liệu</label></FloatLabel>
      <Button label="Lọc" icon="pi pi-filter" @click="load" />
    </div>
    <div v-if="loading" class="surface-card empty-page"><div><i class="pi pi-spin pi-spinner" /><h2>Đang tải nhật ký</h2></div></div>
    <div v-else-if="error" class="surface-card empty-page"><div><i class="pi pi-exclamation-triangle" /><h2>Không thể tải nhật ký</h2><p>{{ error }}</p><Button label="Thử lại" @click="load" /></div></div>
    <div v-else-if="logs.length === 0" class="surface-card empty-page"><div><i class="pi pi-inbox" /><h2>Chưa có nhật ký</h2><p>Thay đổi bộ lọc hoặc thử lại sau.</p></div></div>
    <div v-else class="surface-card member-table-card audit-table-card">
      <div v-for="log in logs" :key="log.id" class="member-row audit-row">
        <div><strong>{{ log.action }} · {{ log.entityType }} #{{ log.entityId ?? '—' }}</strong><small>{{ new Date(log.createdAt).toLocaleString('vi-VN') }} · actor #{{ log.actorUserId ?? 'system' }}</small></div>
        <code>{{ json(log.newData) }}</code>
      </div>
    </div>
  </section>
</template>
