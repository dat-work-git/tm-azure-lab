<script setup lang="ts">
const emit = defineEmits<{ select: [{ username: string; password: string }] }>()
function select(username: string) { emit('select', { username, password: 'Demo@12345' }) }
</script>

<template>
  <div class="demo-box">
    <strong>Mock local để review giao diện</strong>
    <button type="button" @click="select('admin.demo')">Admin</button> ·
    <button type="button" @click="select('leader.team1')">Leader Team 1</button> ·
    <button type="button" @click="select('member.team1')">Member</button>
    <br />Mật khẩu chung: <code>Demo@12345</code>
  </div>
</template>
