<template>
  <div class="auth">
    <aside class="auth__aside">
      <div class="brand brand--light">
        <span class="brand__mark">SH</span>
        <div class="brand__text">
          <strong style="color: #fff">skill-helper</strong>
          <small style="color: #7d89a4">微服务技能交易平台</small>
        </div>
      </div>
      <h2>技能供需两端,在一个平台里完成交易</h2>
      <p>
        客户下单购买技能服务,服务商发布技能并交付<br />
      </p>
      <div class="auth__points">
        <div class="auth__point"><span>①</span><span><b>校园内技能交换、闲置流转，和同校同学交易，安全靠谱，省心放心</b></span></div>
        <div class="auth__point"><span>②</span><span><b>发挥你的特长变现，课业辅导、设计、编程技能都能上架，把能力变成收入</b></span></div>
        <div class="auth__point"><span>③</span><span><b>轻松淘学长学姐好物，找学习帮手，打造属于我们自己的校园互助交易空间</b></span></div>
      </div>
    </aside>

    <section class="auth__panel">
      <div class="auth__card">
        <h1>登录</h1>
        <p class="auth__sub">使用账号密码登录，账号不是手机号</p>

        <div v-if="expiredTip" class="alert alert--warn" style="margin-bottom: 16px">
          登录状态已失效，请重新登录。
        </div>

        <form @submit.prevent="submit">
          <div class="field">
            <label class="field__label" for="login-username">账号<span class="req">*</span></label>
            <input
              id="login-username"
              v-model.trim="form.username"
              class="input"
              autocomplete="username"
              placeholder="请输入账号"
            />
          </div>
          <div class="field">
            <label class="field__label" for="login-password">密码<span class="req">*</span></label>
            <input
              id="login-password"
              v-model="form.password"
              class="input"
              type="password"
              autocomplete="current-password"
              placeholder="请输入密码"
            />
          </div>

          <button class="btn btn--block" type="submit" :disabled="loading">
            {{ loading ? '登录中…' : '登录' }}
          </button>
        </form>

        <p class="auth__foot">
          还没有账号？<RouterLink to="/register">立即注册</RouterLink>
        </p>
      </div>
    </section>
  </div>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '../store/auth'
import { toast, toastError } from '../utils/toast'

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()

// 刚注册成功会带 ?username=xxx 回来，直接帮用户填好账号
const form = reactive({
  username: typeof route.query.username === 'string' ? route.query.username : '',
  password: ''
})
const loading = ref(false)
const expiredTip = computed(() => route.query.reason === 'expired')

async function submit() {
  if (!form.username || !form.password) {
    toast.warn('账号和密码都不能为空')
    return
  }
  loading.value = true
  try {
    const vo = await auth.login({ username: form.username, password: form.password })
    toast.success(`欢迎回来，${vo.username}`)
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/dashboard'
    router.replace(redirect)
  } catch (e) {
    toastError(e, '登录失败')
  } finally {
    loading.value = false
  }
}
</script>
