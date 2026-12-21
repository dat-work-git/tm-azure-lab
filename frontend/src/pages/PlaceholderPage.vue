<script setup lang="ts">
import { useRoute } from 'vue-router'
import Button from 'primevue/button'

const route = useRoute()
</script>

<template>
  <section class="surface-card empty-page">
    <div>
      <i class="pi pi-sparkles" />
      <h2>{{ route.meta.title ?? 'Tính năng' }} đang được dựng</h2>
      <p>App shell, mock data và responsive foundation đã sẵn sàng cho module này.</p>
      <Button label="Về dashboard" icon="pi pi-arrow-left" outlined class="mt-4" @click="$router.push('/dashboard')" />
    </div>
  </section>
</template>
