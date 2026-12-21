<script setup lang="ts">
import Toast from 'primevue/toast'
import PwaUpdatePrompt from '@/components/PwaUpdatePrompt.vue'
</script>

<template>
  <Toast position="top-right" />
  <PwaUpdatePrompt />
  <RouterView />
</template>
