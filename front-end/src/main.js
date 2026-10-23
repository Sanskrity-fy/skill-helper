import { createApp } from 'vue'
import { createPinia } from 'pinia'
import App from './App.vue'
import router from './router'
import { useAuthStore } from './store/auth'
import './styles/main.css'

const app = createApp(App)
const pinia = createPinia()

app.use(pinia)
app.use(router)
app.mount('#app')

// 任何请求拿到 401（网关 JWT 校验失败）→ 清登录态并回登录页。
// 放在这里而不是网络层里，是为了让 api/request.js 保持无 UI / 无 store 依赖。
window.addEventListener('sh:unauthorized', () => {
  const current = router.currentRoute.value
  if (current.meta?.public) return
  // 必须把内存里的 store 一起清掉：只删 localStorage 的话，
  // 路由守卫仍认为「已登录」，会把 /login 又重定向回 /dashboard，形成死循环。
  useAuthStore().logout()
  router.replace({ path: '/login', query: { redirect: current.fullPath, reason: 'expired' } })
})
