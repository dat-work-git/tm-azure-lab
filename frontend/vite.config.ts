import { fileURLToPath, URL } from 'node:url'
import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'
import { VitePWA } from 'vite-plugin-pwa'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  const deployBuild = !['development', 'test'].includes(mode)
  if (deployBuild && env.VITE_USE_MOCKS === 'true') {
    throw new Error('VITE_USE_MOCKS=true is not allowed in a production build. Set VITE_USE_MOCKS=false.')
  }
  return ({
  plugins: [
    vue(),
    VitePWA({
      registerType: 'prompt',
      includeAssets: ['branding/ifd-icon-48.png', 'branding/ifd-icon-180.png'],
      manifest: {
        name: 'IFD',
        short_name: 'IFD',
        description: 'Quản lý đội ngũ, lịch làm và hoạt động kinh doanh',
        theme_color: '#3366f5',
        background_color: '#f7f9fc',
        display: 'standalone',
        start_url: '/dashboard',
        icons: [
          { src: '/branding/ifd-icon-192.png', sizes: '192x192', type: 'image/png', purpose: 'any maskable' },
          { src: '/branding/ifd-icon-512.png', sizes: '512x512', type: 'image/png', purpose: 'any maskable' }
        ],
      },
      workbox: {
        navigateFallback: '/index.html',
        navigateFallbackDenylist: [/^\/service(?:\/|$)/],
        runtimeCaching: [{ urlPattern: /\/service\//, handler: 'NetworkOnly' }]
      }
    })
  ],
  resolve: {
    alias: [
      { find: '@/mocks/api', replacement: fileURLToPath(new URL(deployBuild ? './src/mocks/api.prod.ts' : './src/mocks/api.ts', import.meta.url)) },
      { find: '@/components/MockLoginHints.vue', replacement: fileURLToPath(new URL(deployBuild ? './src/components/MockLoginHints.prod.vue' : './src/components/MockLoginHints.vue', import.meta.url)) },
      { find: '@', replacement: fileURLToPath(new URL('./src', import.meta.url)) }
    ]
  },
  server: {
    port: 5174,
    proxy: {
      '/avatars': {
        target: 'http://localhost:9000',
        changeOrigin: true,
        secure: false
      },
      '/service': {
        target: 'http://localhost:9000',
        changeOrigin: true,
        secure: false
      }
    }
  },
  build: {
    outDir: 'dist',
    // Windows dev/PWA processes can keep an older hashed chunk open. Hashed
    // assets are immutable, so retaining them makes a static build retry safe;
    // the release job can clean dist before packaging when no dev server runs.
    emptyOutDir: false,
    sourcemap: false
  }
  })
})
