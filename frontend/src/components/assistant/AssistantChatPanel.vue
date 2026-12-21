<script setup lang="ts">
import { nextTick, onMounted, ref, watch } from 'vue'
import Button from 'primevue/button'
import Drawer from 'primevue/drawer'
import { getAssistantConversation, getAssistantStatus, sendAssistantChat } from '@/services/app-api'
import type { AssistantAction, AssistantConversationMessage } from '@/services/real-api'
import { useAuthStore } from '@/stores/auth'

interface ChatMessage extends AssistantConversationMessage {
  action?: AssistantAction
  failed?: boolean
}

const auth = useAuthStore()
const enabled = ref(false)
const visible = ref(false)
const loading = ref(false)
const sending = ref(false)
const draft = ref('')
const messages = ref<ChatMessage[]>([])
const messageList = ref<HTMLElement | null>(null)

function welcomeMessage(): ChatMessage {
  return { role: 'ASSISTANT', content: 'Chào bạn! Mình có thể giúp đăng ký thêm ca làm cho chính bạn. Ví dụ: “Đăng ký ca sáng từ thứ Hai đến thứ Sáu tuần sau”.' }
}

async function loadAssistant() {
  try {
    const status = await getAssistantStatus()
    enabled.value = status.enabled
    if (!enabled.value) return
    loading.value = true
    const history = await getAssistantConversation()
    messages.value = history.length ? history : [welcomeMessage()]
  } catch {
    enabled.value = false
  } finally {
    loading.value = false
  }
}

async function scrollToLatest() {
  await nextTick()
  if (messageList.value) messageList.value.scrollTop = messageList.value.scrollHeight
}

async function sendMessage() {
  const content = draft.value.trim()
  if (!content || sending.value || content.length > 1000) return
  messages.value.push({ role: 'USER', content })
  draft.value = ''
  sending.value = true
  await scrollToLatest()
  try {
    const response = await sendAssistantChat(content, crypto.randomUUID())
    messages.value.push({ role: 'ASSISTANT', content: response.message, action: response.action })
    if (response.action.status === 'APPLIED' && response.action.weekStart) {
      window.dispatchEvent(new CustomEvent('tm:schedule-updated', { detail: { weekStart: response.action.weekStart } }))
    }
  } catch (error: any) {
    const detail = error?.message ?? 'Không thể kết nối tới trợ lý.'
    messages.value.push({
      role: 'ASSISTANT',
      content: `${detail} Nếu request bị ngắt giữa chừng, hãy kiểm tra trang Lịch làm trước khi gửi lại; ca đã có sẽ không bị thêm trùng.`,
      failed: true
    })
  } finally {
    sending.value = false
    await scrollToLatest()
  }
}

function actionLabel(action: AssistantAction) {
  if (action.status === 'APPLIED') return `Đã thêm ${action.addedCount} ca · tuần bắt đầu ${action.weekStart}`
  if (action.status === 'NO_CHANGE') return 'Các ca này đã có trong lịch'
  if (action.status === 'CLARIFY') return 'Cần bổ sung thông tin để tiếp tục'
  if (action.status === 'OUT_OF_SCOPE') return 'Trợ lý chỉ hỗ trợ đăng ký lịch làm'
  return ''
}

watch(() => auth.user?.id, () => {
  visible.value = false
  messages.value = []
  enabled.value = false
  if (auth.isAuthenticated) void loadAssistant()
})

onMounted(() => { void loadAssistant() })
</script>

<template>
  <div v-if="enabled" class="ifd-assistant-root">
    <Button class="ifd-assistant-launcher" rounded aria-label="Mở trợ lý lịch làm" @click="visible = true">
      <i class="pi pi-sparkles" />
      <span>Trợ lý</span>
    </Button>

    <Drawer v-model:visible="visible" position="right" class="ifd-assistant-drawer" :block-scroll="true">
      <template #header>
        <div class="ifd-assistant-heading">
          <span class="ifd-assistant-heading-icon"><i class="pi pi-sparkles" /></span>
          <span><strong>Trợ lý IFD</strong><small>Đăng ký lịch làm bằng tin nhắn</small></span>
        </div>
      </template>

      <div class="ifd-assistant-body">
        <div ref="messageList" class="ifd-assistant-messages" role="log" aria-live="polite" aria-label="Tin nhắn với trợ lý">
          <div v-if="loading" class="ifd-assistant-loading"><i class="pi pi-spin pi-spinner" /> Đang tải hội thoại…</div>
          <article v-for="(message, index) in messages" :key="`${index}-${message.role}`" class="ifd-chat-row" :class="message.role === 'USER' ? 'is-user' : 'is-assistant'">
            <div class="ifd-chat-avatar"><i :class="message.role === 'USER' ? 'pi pi-user' : 'pi pi-sparkles'" /></div>
            <div class="ifd-chat-content">
              <div class="ifd-chat-bubble" :class="{ failed: message.failed }">{{ message.content }}</div>
              <div v-if="message.action && message.action.status !== 'NOT_APPLIED'" class="ifd-chat-action" :class="message.action.status.toLowerCase()">
                <i :class="message.action.status === 'APPLIED' ? 'pi pi-check-circle' : 'pi pi-info-circle'" />
                <span>{{ actionLabel(message.action) }}</span>
                <RouterLink v-if="message.action.status === 'APPLIED'" to="/schedule" @click="visible = false">Mở lịch</RouterLink>
              </div>
            </div>
          </article>
          <div v-if="sending" class="ifd-chat-row is-assistant"><div class="ifd-chat-avatar"><i class="pi pi-sparkles" /></div><div class="ifd-chat-bubble ifd-chat-typing"><i class="pi pi-spin pi-spinner" /> Đang xử lý yêu cầu…</div></div>
        </div>

        <form class="ifd-assistant-composer" @submit.prevent="sendMessage">
          <textarea v-model="draft" rows="2" maxlength="1000" placeholder="Ví dụ: đăng ký ca sáng cả tuần sau" :disabled="sending" aria-label="Tin nhắn" @keydown.enter.exact.prevent="sendMessage" />
          <div class="ifd-assistant-composer-footer">
            <small>{{ draft.length }}/1000</small>
            <Button type="submit" label="Gửi" icon="pi pi-send" :loading="sending" :disabled="!draft.trim() || draft.length > 1000" />
          </div>
        </form>
        <p class="ifd-assistant-privacy"><i class="pi pi-lock" /> Trợ lý chỉ thêm lịch cho tài khoản đang đăng nhập. Kiểm tra lịch sau khi được cập nhật.</p>
      </div>
    </Drawer>
  </div>
</template>

<style>
.ifd-assistant-launcher {
  position: fixed !important;
  z-index: 30;
  right: 24px;
  bottom: 24px;
  display: inline-flex !important;
  align-items: center;
  gap: 8px;
  padding: 13px 19px !important;
  border: 0 !important;
  border-radius: 999px !important;
  background: var(--tm-primary-gradient) !important;
  box-shadow: 0 12px 28px -4px rgb(79 70 229 / 0.55);
  transition: transform 0.2s var(--tm-ease), box-shadow 0.2s var(--tm-ease) !important;
}
.ifd-assistant-launcher:hover { transform: translateY(-2px); box-shadow: 0 16px 34px -4px rgb(79 70 229 / 0.65); }
.ifd-assistant-launcher .pi { font-size: 16px; }
.p-drawer.ifd-assistant-drawer { width: min(460px, 100vw) !important; height: 100dvh; }
.ifd-assistant-drawer .p-drawer-header { padding: 18px 20px; border-bottom: 1px solid var(--tm-border); background: #fff; }
.ifd-assistant-drawer .p-drawer-content { display: flex; min-height: 0; flex: 1; padding: 0; overflow: hidden; background: var(--tm-surface); }
.ifd-assistant-heading { display: flex; align-items: center; gap: 12px; }
.ifd-assistant-heading-icon { display: grid; width: 42px; height: 42px; place-items: center; border-radius: 12px; background: var(--tm-primary-gradient); color: #fff; font-size: 17px; box-shadow: 0 6px 14px -4px rgb(79 70 229 / 0.45); }
.ifd-assistant-heading strong, .ifd-assistant-heading small { display: block; }
.ifd-assistant-heading strong { font-size: 15.5px; font-weight: 700; color: var(--tm-text); }
.ifd-assistant-heading small { margin-top: 2px; color: var(--tm-muted); font-size: 12px; }
.ifd-assistant-body { display: flex; width: 100%; min-height: 0; flex-direction: column; }
.ifd-assistant-messages { display: flex; flex: 1; flex-direction: column; gap: 16px; overflow-y: auto; padding: 20px 16px; scroll-behavior: smooth; }
.ifd-assistant-loading { display: flex; justify-content: center; align-items: center; gap: 8px; color: var(--tm-muted); font-size: 12.5px; }
.ifd-chat-row { display: flex; align-items: flex-start; gap: 10px; max-width: 100%; }
.ifd-chat-row.is-user { flex-direction: row-reverse; }
.ifd-chat-avatar { display: grid; width: 32px; height: 32px; flex: 0 0 32px; place-items: center; border-radius: 50%; background: #e2e8f0; color: #475569; font-size: 12px; }
.ifd-chat-row.is-assistant .ifd-chat-avatar { background: var(--tm-primary-gradient); color: #fff; }
.ifd-chat-content { display: grid; gap: 7px; max-width: min(85%, 355px); }
.ifd-chat-bubble { padding: 12px 14px; border: 1px solid var(--tm-border); border-radius: 4px 16px 16px 16px; background: #fff; color: var(--tm-text); font-size: 13.5px; line-height: 1.55; white-space: pre-wrap; overflow-wrap: anywhere; box-shadow: var(--tm-shadow-xs); }
.is-user .ifd-chat-bubble { border-color: transparent; border-radius: 16px 4px 16px 16px; background: var(--tm-primary-gradient); color: #fff; box-shadow: 0 6px 18px -4px rgb(79 70 229 / 0.42); }
.ifd-chat-bubble.failed { border-color: #fecdd3; background: var(--tm-danger-soft); color: #9f1239; }
.ifd-chat-typing { color: var(--tm-muted); }
.ifd-chat-action { display: flex; align-items: center; flex-wrap: wrap; gap: 6px; padding: 8px 11px; border-radius: 10px; background: var(--tm-success-soft); color: var(--tm-success-dark); font-size: 12px; font-weight: 500; }
.ifd-chat-action.no_change { background: #e2e8f0; color: var(--tm-text-secondary); }
.ifd-chat-action.clarify { background: var(--tm-warning-soft); color: #b45309; }
.ifd-chat-action.out_of_scope { background: #e2e8f0; color: var(--tm-text-secondary); }
.ifd-chat-action a { margin-left: auto; color: var(--tm-primary); font-weight: 600; }
.ifd-assistant-composer { margin: 0 14px; padding: 10px 12px; border: 1px solid var(--tm-border); border-radius: 14px; background: #fff; box-shadow: var(--tm-shadow); transition: border-color 0.16s, box-shadow 0.16s; }
.ifd-assistant-composer:focus-within { border-color: var(--tm-primary); box-shadow: 0 0 0 3px var(--tm-primary-ring); }
.ifd-assistant-composer textarea { display: block; width: 100%; min-height: 54px; max-height: 140px; resize: vertical; border: 0; outline: 0; background: transparent; color: var(--tm-text); font: inherit; font-size: 13.5px; line-height: 1.5; }
.ifd-assistant-composer textarea::placeholder { color: var(--tm-subtle); }
.ifd-assistant-composer-footer { display: flex; align-items: center; justify-content: space-between; margin-top: 6px; }
.ifd-assistant-composer-footer small { color: var(--tm-subtle); font-size: 11px; }
.ifd-assistant-composer-footer .p-button { padding: 7px 14px; }
.ifd-assistant-privacy { display: flex; align-items: flex-start; gap: 7px; margin: 10px 16px calc(12px + env(safe-area-inset-bottom)); color: var(--tm-muted); font-size: 11px; line-height: 1.5; }
@media (max-width: 700px) {
  .ifd-assistant-launcher { right: 14px; bottom: calc(82px + env(safe-area-inset-bottom)); padding: 11px 15px !important; }
  .p-drawer.ifd-assistant-drawer { width: 100vw !important; max-width: 100vw; }
  .ifd-assistant-drawer .p-drawer-header { padding-top: calc(14px + env(safe-area-inset-top)); }
  .ifd-assistant-messages { padding: 16px 12px; }
  .ifd-chat-content { max-width: calc(100% - 42px); }
}
</style>
