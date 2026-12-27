import { defineConfig, loadEnv } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'

/** The address of the backend for the build, without a path. Empty means the same address as the website. */
function apiOrigin(env) {
  const value = env.VITE_API_BASE_URL ?? ''
  if (!value && env.VERCEL) throw new Error('Set VITE_API_BASE_URL in the Vercel project')
  if (value && !/^https?:\/\/[a-z0-9.-]+(:\d+)?$/.test(value)) {
    throw new Error('VITE_API_BASE_URL must look like https://api.example.com, without a slash at the end')
  }
  return value
}

/**
 * Tells the browser what this website may load, so injected code could not run or send data elsewhere. Only in
 * the build, because the development server uses inline scripts. react-hot-toast adds its styles inline.
 */
const contentSecurityPolicy = (api) => ({
  name: 'content-security-policy',
  apply: 'build',
  transformIndexHtml: () => [
    {
      tag: 'meta',
      attrs: {
        'http-equiv': 'Content-Security-Policy',
        content: [
          "default-src 'none'",
          "script-src 'self'",
          "style-src 'self' 'unsafe-inline'",
          "font-src 'self'",
          "img-src 'self' data:",
          `connect-src 'self' ${api}`.trim(),
          // The resume preview shows a file that was loaded by our own code.
          'frame-src blob:',
          // Chrome's PDF viewer is a plugin inside that frame.
          'object-src blob:',
          "base-uri 'none'",
          "form-action 'self'",
        ].join('; '),
      },
      injectTo: 'head-prepend',
    },
  ],
})

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, import.meta.dirname, '')

  return {
    plugins: [react(), tailwindcss(), contentSecurityPolicy(apiOrigin(env))],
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
