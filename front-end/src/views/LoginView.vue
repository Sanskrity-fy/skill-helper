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

          <!-- 图形验证码：任务书要求「登录附图形验证码校验」 -->
          <div class="field">
            <label class="field__label" for="login-captcha">图形验证码<span class="req">*</span></label>
            <div class="captcha-row">
              <input
                id="login-captcha"
                v-model.trim="form.captchaCode"
                class="input"
                maxlength="4"
                autocomplete="off"
                placeholder="输入右侧 4 位字符"
              />
              <button
                type="button"
                class="captcha-img"
                :title="captchaLoading ? '加载中…' : '点击换一张'"
                @click="loadCaptcha"
              >
                <img v-if="captcha.image" :src="captcha.image" alt="图形验证码" />
                <span v-else class="captcha-img__ph">{{ captchaLoading ? '…' : '点击获取' }}</span>
              </button>
            </div>
            <span class="field__hint">不区分大小写，点击图片可换一张</span>
          </div>

          <button class="btn btn--block" type="submit" :disabled="loading">
            {{ loading ? '登录中…' : '登录' }}
          </button>
        </form>

        <p class="auth__foot">
          <a href="javascript:void(0)" @click="openForget">忘记密码？</a>
          &nbsp;·&nbsp;
          还没有账号？<RouterLink to="/register">立即注册</RouterLink>
        </p>
      </div>
    </section>

    <!-- ==================== 忘记密码（两步） ==================== -->
    <AppModal v-model="forgetVisible" :title="forgetStep === 1 ? '找回密码（1/2）' : '设置新密码（2/2）'" width="460px">
      <template v-if="forgetStep === 1">
        <p class="field__hint" style="margin-top: 0">
          请输入账号，以及该账号<strong>绑定的手机号或邮箱</strong>用于验证身份。
        </p>
        <div class="field">
          <label class="field__label">账号 <span class="req">*</span></label>
          <input v-model.trim="forgetForm.username" class="input" autocomplete="username" placeholder="注册时填写的账号" />
        </div>
        <div class="field">
          <label class="field__label">手机号或邮箱 <span class="req">*</span></label>
          <input v-model.trim="forgetForm.contact" class="input" placeholder="两者填其一即可" />
        </div>
        <div class="field">
          <label class="field__label">图形验证码 <span class="req">*</span></label>
          <div class="captcha-row">
            <input
              v-model.trim="forgetForm.captchaCode"
              class="input"
              maxlength="4"
              autocomplete="off"
              placeholder="输入右侧 4 位字符"
            />
            <button type="button" class="captcha-img" title="点击换一张" @click="loadForgetCaptcha">
              <img v-if="forgetCaptcha.image" :src="forgetCaptcha.image" alt="图形验证码" />
              <span v-else class="captcha-img__ph">点击获取</span>
            </button>
          </div>
        </div>
      </template>

      <template v-else>
        <div class="alert alert--ok" style="margin-bottom: 14px">
          身份验证通过，请设置新密码（10 分钟内有效）。
        </div>
        <div class="field">
          <label class="field__label">新密码 <span class="req">*</span></label>
          <input v-model="forgetForm.newPassword" class="input" type="password" autocomplete="new-password" placeholder="6~32 位" />
        </div>
        <div class="field">
          <label class="field__label">确认新密码 <span class="req">*</span></label>
          <input
            v-model="forgetForm.confirmPassword"
            class="input"
            type="password"
            autocomplete="new-password"
            placeholder="再输入一次"
            @keyup.enter="submitForgetReset"
          />
        </div>
      </template>

      <template #footer>
        <button class="btn btn--ghost" type="button" @click="forgetVisible = false">取消</button>
        <button
          v-if="forgetStep === 1"
          class="btn"
          type="button"
          :disabled="forgetLoading"
          @click="submitForgetVerify"
        >
          {{ forgetLoading ? '校验中…' : '下一步' }}
        </button>
        <button v-else class="btn" type="button" :disabled="forgetLoading" @click="submitForgetReset">
          {{ forgetLoading ? '提交中…' : '确认重置' }}
        </button>
      </template>
    </AppModal>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import AppModal from '../components/AppModal.vue'
import { useAuthStore } from '../store/auth'
import { forgetReset, forgetVerify, getCaptcha } from '../api/user'
import { toast, toastError } from '../utils/toast'

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()

// 刚注册成功会带 ?username=xxx 回来，直接帮用户填好账号
const form = reactive({
  username: typeof route.query.username === 'string' ? route.query.username : '',
  password: '',
  captchaCode: ''
})
const loading = ref(false)
const expiredTip = computed(() => route.query.reason === 'expired')

/* ==================== 图形验证码 ==================== */
const captcha = reactive({ captchaId: '', image: '' })
const captchaLoading = ref(false)

async function loadCaptcha() {
  captchaLoading.value = true
  form.captchaCode = ''
  try {
    const vo = await getCaptcha()
    captcha.captchaId = vo.captchaId
    captcha.image = vo.image
  } catch (e) {
    // 验证码拉不到就别让用户白输密码，直接把原因说出来
    captcha.image = ''
    toastError(e, '图形验证码加载失败')
  } finally {
    captchaLoading.value = false
  }
}

async function submit() {
  if (!form.username || !form.password) {
    toast.warn('账号和密码都不能为空')
    return
  }
  if (!form.captchaCode) {
    toast.warn('请输入图形验证码')
    return
  }
  loading.value = true
  try {
    const vo = await auth.login({
      username: form.username,
      password: form.password,
      captchaId: captcha.captchaId,
      captchaCode: form.captchaCode
    })
    toast.success(`欢迎回来，${vo.username}`)
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/dashboard'
    router.replace(redirect)
  } catch (e) {
    toastError(e, '登录失败')
    // 验证码是一次性的：不管失败原因是验证码错还是密码错，服务端都已经把它消费掉了，
    // 不换一张的话用户下次提交必然还是「验证码已过期」。
    loadCaptcha()
  } finally {
    loading.value = false
  }
}

/* ==================== 忘记密码 ==================== */
const forgetVisible = ref(false)
const forgetStep = ref(1)
const forgetLoading = ref(false)
const forgetCaptcha = reactive({ captchaId: '', image: '' })
const forgetForm = reactive({
  username: '',
  contact: '',
  captchaCode: '',
  resetToken: '',
  newPassword: '',
  confirmPassword: ''
})

async function loadForgetCaptcha() {
  forgetForm.captchaCode = ''
  try {
    const vo = await getCaptcha()
    forgetCaptcha.captchaId = vo.captchaId
    forgetCaptcha.image = vo.image
  } catch (e) {
    forgetCaptcha.image = ''
    toastError(e, '图形验证码加载失败')
  }
}

function openForget() {
  // 预填登录框里已经输入的账号，少打一次字
  forgetForm.username = form.username
  forgetForm.contact = ''
  forgetForm.resetToken = ''
  forgetForm.newPassword = ''
  forgetForm.confirmPassword = ''
  forgetStep.value = 1
  forgetVisible.value = true
  loadForgetCaptcha()
}

async function submitForgetVerify() {
  if (!forgetForm.username) return toast.warn('请输入账号')
  if (!forgetForm.contact) return toast.warn('请输入账号绑定的手机号或邮箱')
  if (!forgetForm.captchaCode) return toast.warn('请输入图形验证码')

  forgetLoading.value = true
  try {
    const token = await forgetVerify({
      username: forgetForm.username,
      contact: forgetForm.contact,
      captchaId: forgetCaptcha.captchaId,
      captchaCode: forgetForm.captchaCode
    })
    forgetForm.resetToken = token
    forgetStep.value = 2
  } catch (e) {
    toastError(e, '身份验证失败')
    // 同登录：验证码已被消费，换一张再让用户重试
    loadForgetCaptcha()
  } finally {
    forgetLoading.value = false
  }
}

async function submitForgetReset() {
  if (!forgetForm.newPassword || forgetForm.newPassword.length < 6) {
    return toast.warn('新密码至少 6 位')
  }
  if (forgetForm.newPassword.length > 32) return toast.warn('新密码最多 32 位')
  if (forgetForm.newPassword !== forgetForm.confirmPassword) {
    return toast.warn('两次输入的新密码不一致')
  }

  forgetLoading.value = true
  try {
    await forgetReset({
      resetToken: forgetForm.resetToken,
      newPassword: forgetForm.newPassword
    })
    forgetVisible.value = false
    toast.success('密码已重置，请用新密码登录')
    // 回填账号并清掉密码，省得用户再输一次账号
    form.username = forgetForm.username
    form.password = ''
    loadCaptcha()
  } catch (e) {
    toastError(e, '密码重置失败')
  } finally {
    forgetLoading.value = false
  }
}

onMounted(loadCaptcha)
</script>

<style scoped>
.captcha-row {
  display: flex;
  gap: 10px;
  align-items: stretch;
}

.captcha-row .input {
  flex: 1;
  min-width: 0;
}

.captcha-img {
  flex: 0 0 120px;
  height: 40px;
  padding: 0;
  border: 1px solid var(--line);
  border-radius: 9px;
  background: #fff;
  cursor: pointer;
  overflow: hidden;
  display: grid;
  place-items: center;
}

.captcha-img:hover {
  border-color: var(--brand);
}

.captcha-img img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.captcha-img__ph {
  font-size: 12px;
  color: var(--ink-mute);
}
</style>
