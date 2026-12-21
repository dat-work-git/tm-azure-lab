import { getApp, getApps, initializeApp } from 'firebase/app'
import { deleteToken, getMessaging, getToken, isSupported, onMessage } from 'firebase/messaging'
import { registerNotificationDevice, unregisterNotificationDevice } from '@/services/app-api'

const firebaseConfig = {
  apiKey: 'AIzaSyDARUxh2g6OETDw3sls4sv3C6IjOFeEMao',
  authDomain: 'team-management-c4695.firebaseapp.com',
  projectId: 'team-management-c4695',
  storageBucket: 'team-management-c4695.firebasestorage.app',
  messagingSenderId: '509709614336',
  appId: '1:509709614336:web:fc15e964fc3d9c3fd087e5'
}
const vapidKey = import.meta.env.VITE_FCM_VAPID_KEY || 'BL04YID9DNpJZLluCsVPUlMdbvrBBC3OfnP7f7nfzDkwKWJK4I6z2SrsmqhUtfFJblXru4VfK7_I5EsfaKVhKUg'
const workerPath = '/firebase-cloud-messaging-push-scope/firebase-messaging-sw.js'
const workerScope = '/firebase-cloud-messaging-push-scope/'
let foregroundListenerReady = false

function app() {
  return getApps().length ? getApp() : initializeApp(firebaseConfig)
}

export async function supportsPush(): Promise<boolean> {
  if (typeof window === 'undefined' || !('Notification' in window) || !('serviceWorker' in navigator)) return false
  try { return await isSupported() } catch { return false }
}

async function messaging() {
  if (!await supportsPush()) throw new Error('Trình duyệt hoặc chế độ cài PWA này chưa hỗ trợ push notification.')
  return getMessaging(app())
}

async function serviceWorkerRegistration(): Promise<ServiceWorkerRegistration> {
  return navigator.serviceWorker.register(workerPath, { scope: workerScope })
}

export async function registerCurrentDevice(requestPermission: boolean): Promise<void> {
  const supported = await supportsPush()
  if (!supported) throw new Error('Trình duyệt này chưa hỗ trợ thông báo đẩy.')
  if (requestPermission) {
    const permission = await Notification.requestPermission()
    if (permission !== 'granted') throw new Error(permission === 'denied' ? 'Bạn đã chặn thông báo trong cài đặt trình duyệt.' : 'Chưa cấp quyền nhận thông báo.')
  }
  if (Notification.permission !== 'granted') throw new Error('Hãy cấp quyền thông báo cho trình duyệt trước.')
  if (!vapidKey) throw new Error('Thiếu VITE_FCM_VAPID_KEY trong cấu hình frontend.')
  const instance = await messaging()
  const registration = await serviceWorkerRegistration()
  const token = await getToken(instance, { vapidKey, serviceWorkerRegistration: registration })
  if (!token) throw new Error('Không lấy được mã thiết bị từ Firebase.')
  await registerNotificationDevice(token, navigator.userAgent.slice(0, 300))
  if (!foregroundListenerReady) {
    onMessage(instance, () => window.dispatchEvent(new CustomEvent('tm:push-received')))
    foregroundListenerReady = true
  }
}

export async function unregisterCurrentDevice(): Promise<void> {
  try {
    if (!await supportsPush()) return
    const instance = await messaging()
    const registration = await serviceWorkerRegistration()
    const token = await getToken(instance, { vapidKey, serviceWorkerRegistration: registration })
    if (token) await unregisterNotificationDevice(token)
    await deleteToken(instance)
  } catch {
    // Backend logout also disables the current session's device binding.
  }
}

export function notificationPermission(): NotificationPermission | 'unsupported' {
  return typeof window !== 'undefined' && 'Notification' in window ? Notification.permission : 'unsupported'
}
