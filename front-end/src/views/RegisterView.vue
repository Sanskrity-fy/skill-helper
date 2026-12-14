<template>
  <div class="auth">
    <aside class="auth__aside">
      <div class="brand">
        <span class="brand__mark">SH</span>
        <div class="brand__text">
          <strong>skill-helper</strong>
          <small>微服务技能交易平台</small>
        </div>
      </div>
      <h2>注册即可开始选购技能</h2>
      <div class="auth__points">
        <div class="auth__point"><b>账号由系统分配</b>：不用自己想用户名，注册后用手机号/邮箱收验证码即可登录</div>
        <div class="auth__point"><b>注册后默认为客户</b>：浏览、下单、支付、申请退款</div>
        <div class="auth__point"><b>想接单赚钱？</b>：联系管理员开通卖家身份，即可发布技能</div>
      </div>
    </aside>

    <section class="auth__panel">
      <div class="auth__card">
        <h1>注册</h1>
        <p class="auth__sub">填写手机号或邮箱即可注册，账号由系统自动分配</p>

        <form @submit.prevent="submit">
          <div class="field">
            <label class="field__label" for="reg-phone">手机号</label>
            <input
              id="reg-phone"
              v-model.trim="form.phone"
              class="input"
              inputmode="numeric"
              maxlength="11"
              placeholder="11 位手机号，如 13800138000"
            />
            <span class="field__hint">
              手机号与邮箱<strong>至少填写一个</strong>，且不能与已注册的重复
            </span>
          </div>

          <!-- 填了手机号就必须验手机号；邮箱验证码此时不校验（详见 validate() 注释） -->
          <VerifyCodeField
            v-if="form.phone"
            v-model="form.phoneCode"
            label="手机验证码"
            channel="phone"
            scene="register"
            :target="form.phone"
            hint="点击右侧按钮获取，5 分钟内有效"
          />

          <div class="field">
            <label class="field__label" for="reg-email">邮箱</label>
            <input
              id="reg-email"
              v-model.trim="form.email"
              class="input"
              type="email"
              autocomplete="email"
              maxlength="100"
              placeholder="如 name@example.com"
            />
            <span class="field__hint">
              用于找回密码；两个都填时<strong>只校验手机验证码</strong>
            </span>
          </div>

          <!-- 只有「没填手机号」时邮箱验证码才是必须的 -->
          <VerifyCodeField
            v-if="form.email && !form.phone"
            v-model="form.emailCode"
            label="邮箱验证码"
            channel="email"
            scene="register"
            :target="form.email"
            hint="验证码会发送到该邮箱，请一并检查垃圾邮件目录"
          />

          <div class="field">
            <label class="field__label" for="reg-password">密码<span class="req">*</span></label>
            <input
              id="reg-password"
              v-model="form.password"
              class="input"
              type="password"
              autocomplete="new-password"
              placeholder="至少 6 位"
            />
          </div>

          <div class="field">
            <label class="field__label" for="reg-password2">确认密码<span class="req">*</span></label>
            <input
              id="reg-password2"
              v-model="form.confirmPassword"
              class="input"
              type="password"
              autocomplete="new-password"
              placeholder="再输入一次密码"
            />
          </div>
          <button class="btn btn--block" type="submit" :disabled="loading">
            {{ loading ? '提交中…' : '注册' }}
          </button>
        </form>

        <p class="auth__foot">已有账号？<RouterLink to="/login">返回登录</RouterLink></p>
      </div>
    </section>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import VerifyCodeField from '../components/VerifyCodeField.vue'
import { register } from '../api/user'
import { toast, toastError } from '../utils/toast'

const router = useRouter()

const loading = ref(false)

const form = reactive({
  phone: '',
  email: '',
  password: '',
  confirmPassword: '',
  /** 手机号收到的验证码 */
  phoneCode: '',
  /** 邮箱收到的验证码（只有「不填手机号」时才需要） */
  emailCode: ''
})

/** 前端先挡一遍，规则与 RegisterDto 上的注解保持一致，避免白跑一次请求 */
function validate() {
  if (!form.password) return '密码不能为空'
  if (form.password.length < 6) return '密码至少 6 位'
  if (form.password !== form.confirmPassword) return '两次输入的密码不一致'

  // 任务书：「支持手机号或邮箱注册」—— 二选一至少填一个
  if (!form.phone && !form.email) return '手机号和邮箱至少填写一个'
  if (form.phone && !/^1[3-9]\d{9}$/.test(form.phone)) return '手机号格式不正确'
  if (form.email && !/^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/.test(form.email)) {
    return '邮箱格式不正确'
  }

  /*
   * 验证码校验，规则是「手机号优先」，与后端 TUserServiceImpl#checkVerifyCodes 一致：
   *   填了手机号 → 只要求手机号验证码，邮箱验证码即使没填也算通过；
   *   只有邮箱   → 要求邮箱验证码。
   * 两个都填时为什么只验手机号：手机号是更强的身份凭证（SIM 卡在本人手上），
   * 而邮箱在本系统里只作为找回密码的备用通道，没必要让用户收两条码。
   */
  if (form.phone) {
    if (!form.phoneCode) return '请输入手机号收到的验证码'
  } else if (!form.emailCode) {
    return '请输入邮箱收到的验证码'
  }
  return ''
}

async function submit() {
  const message = validate()
  if (message) {
    toast.warn(message)
    return
  }
  loading.value = true
  try {
    await register({
      password: form.password,
      // 没填的传空串：后端 normalize 后落库为 null，
      // 这样 uk_phone / uk_email 的 NULL 多行特性才能生效（两人都不填手机号不会撞唯一键）
      phone: form.phone || '',
      email: form.email || '',
      // 验证码与联系方式一起提交，后端在创建用户前校验。
      // 手机号优先：填了手机号时后端只校验 phoneCode，emailCode 会被忽略。
      phoneCode: form.phoneCode || '',
      emailCode: form.emailCode || ''
    })
    // 账号由系统分配，用户不需要记住：回到登录页用手机号/邮箱收码登录即可
    toast.success('注册成功，请用手机号或邮箱验证码登录')
    router.replace({ path: '/login' })
  } catch (e) {
    toastError(e, '注册失败')
  } finally {
    loading.value = false
  }
}
</script>
