<script setup lang="ts">
import { computed, ref, watch } from 'vue'

const props = defineProps<{
  name?: string | null
  avatarUrl?: string | null
  label?: string
}>()

const imageFailed = ref(false)
const initials = computed(() => props.label || (props.name ?? 'U').trim().split(/\s+/).filter(Boolean).map((word) => word[0]).slice(-2).join('').toUpperCase() || 'U')
watch(() => props.avatarUrl, () => { imageFailed.value = false })
</script>

<template>
  <span class="user-avatar-image" role="img" :aria-label="name || 'Ảnh đại diện'">
    <img v-if="avatarUrl && !imageFailed" :src="avatarUrl" :alt="name || 'Ảnh đại diện'" loading="lazy" @error="imageFailed = true" />
    <span v-else aria-hidden="true">{{ initials }}</span>
  </span>
</template>
