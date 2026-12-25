import { defineConfig, loadEnv } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, import.meta.dirname, '')

  return {
    plugins: [react(), tailwindcss()],
    server: {
      port: 5173,
      strictPort: true,
      // The browser only talks to :5173, so the backend needs no CORS setup in development.
      proxy: {
        '/api': {
          target: env.BACKEND_URL || 'http://localhost:8080',
          changeOrigin: true,
          // Browsers share localhost cookies between all ports, so other projects' cookies arrive here too.
          // This API uses only the Authorization header, and Tomcat rejects headers over 8 KB.
          configure: (proxy) => proxy.on('proxyReq', (request) => request.removeHeader('cookie')),
        },
      },
    },
  }
})
