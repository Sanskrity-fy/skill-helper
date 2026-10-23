import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

/**
 * 开发环境统一走网关：浏览器只请求 /api/**，由 dev server 代理到 skill-gateway(8080)。
 * 好处：
 * 1. 不产生跨域。网关目前没有配 CORS，直接访问 http://127.0.0.1:8080 会被浏览器拦下。
 * 2. 前端代码里不需要写死任何端口，改后端地址只改这一处（或 .env 里的 VITE_GATEWAY）。
 */
const GATEWAY = process.env.VITE_GATEWAY || 'http://127.0.0.1:8080'

export default defineConfig({
  plugins: [vue()],
  server: {
    port: 5273,
    strictPort: false,
    proxy: {
      '/api': {
        target: GATEWAY,
        changeOrigin: true,
        // /api/user/login -> /user/login（网关要求路径不带 /api 前缀）
        rewrite: (path) => path.replace(/^\/api/, '')
      }
    }
  },
  build: {
    outDir: 'dist',
    sourcemap: false
  }
})
