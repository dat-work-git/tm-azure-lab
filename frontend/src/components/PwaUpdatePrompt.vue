<script setup lang="ts">
import Button from 'primevue/button'
import { useRegisterSW } from 'virtual:pwa-register/vue'

const { needRefresh, updateServiceWorker } = useRegisterSW()
</script>

<template>
  <div v-if="needRefresh" class="pwa-update-toast">
    <span><i class="pi pi-refresh" /> Có phiên bản mới của ứng dụng.</span>
    <Button label="Cập nhật" size="small" @click="updateServiceWorker()" />
  </div>
</template>
