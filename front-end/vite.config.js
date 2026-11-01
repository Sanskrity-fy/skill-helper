import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

/**
 * 开发环境统一走网关：浏览器只请求 /api/**，由 dev server 代理到 skill-gateway(8080)。
 * 好处：
 * 1. 浏览器不直接跨域访问网关，省掉一大堆预检麻烦。
 * 2. 前端代码里不需要写死任何端口，改后端地址只改这一处（或 .env 里的 VITE_GATEWAY）。
 *
 * 【端口顺延到 5274 也不要紧 —— 但要知道这里踩过什么坑】
 * 下面 strictPort 是 false：5273 被占用时 Vite 会自动顺延到 5274/5275。
 * 这时浏览器给每个 POST/PUT/DELETE 带的 Origin 就变成 http://localhost:5274，
 * 由代理**原样**转给网关 —— 如果网关的 CORS 白名单写死了 5273，
 * 就会收到 403「Invalid CORS request」（纯文本，不是 Result 信封），
 * 前端报「接口返回格式不是 Result 信封（HTTP 403）」，登录/注册全部不可用。
 *
 * 网关那边已经改成用 allowedOriginPatterns 放行本机任意端口，所以端口顺延是安全的。
 * 顺带记住：这个问题 GET 不会复现（浏览器不给 GET 带 Origin），
 * 用 curl/Postman 也复现不了（它们不带 Origin），只有真浏览器里才看得出来。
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
