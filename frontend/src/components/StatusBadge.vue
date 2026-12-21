<script setup lang="ts">
import Tag from 'primevue/tag'

defineProps<{ value: string }>()

const severity = (value: string) => {
  if (['ACTIVE', 'Đã báo lịch'].includes(value)) return 'success'
  if (['CANCELLED', 'Đã hủy'].includes(value)) return 'danger'
  return 'warn'
}

const label = (value: string) => ({ ACTIVE: 'Đang hoạt động', CANCELLED: 'Đã hủy' }[value] ?? value)
</script>

<template>
  <Tag :value="label(value)" :severity="severity(value)" rounded />
</template>
