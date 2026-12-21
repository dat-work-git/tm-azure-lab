/* Kept in its own scope so it cannot replace the VitePWA Workbox service worker. */
importScripts('https://www.gstatic.com/firebasejs/12.12.1/firebase-app-compat.js')
importScripts('https://www.gstatic.com/firebasejs/12.12.1/firebase-messaging-compat.js')

firebase.initializeApp({
  apiKey: 'AIzaSyDARUxh2g6OETDw3sls4sv3C6IjOFeEMao',
  authDomain: 'team-management-c4695.firebaseapp.com',
  projectId: 'team-management-c4695',
  storageBucket: 'team-management-c4695.firebasestorage.app',
  messagingSenderId: '509709614336',
  appId: '1:509709614336:web:fc15e964fc3d9c3fd087e5'
})

const messaging = firebase.messaging()
messaging.onBackgroundMessage((payload) => {
  const data = payload.data || {}
  self.registration.showNotification(data.title || 'IFD', {
    body: data.body || 'Bạn có thông báo mới.',
    icon: '/branding/ifd-icon-192.png',
    data: { path: data.path || '/daily-reports' }
  })
})

self.addEventListener('notificationclick', (event) => {
  event.notification.close()
  const rawPath = event.notification.data?.path || '/daily-reports'
  const path = typeof rawPath === 'string' && rawPath.startsWith('/') && !rawPath.startsWith('//') ? rawPath : '/daily-reports'
  event.waitUntil(self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then((clients) => {
    const existing = clients.find((client) => new URL(client.url).origin === self.location.origin)
    if (existing) return existing.navigate(path).then(() => existing.focus())
    return self.clients.openWindow(path)
  }))
})
