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
      <h2>先选角色，<br />再填写注册信息</h2>
      <p>
        角色不是写死的文案：它来自数据库 <code style="color: #9fb6ff">t_role</code>，
        由 <code style="color: #9fb6ff">GET /user/roles/options</code> 下发，注册成功后直接写入
        <code style="color: #9fb6ff">t_user_role</code>。
      </p>
      <div class="auth__points">
        <div class="auth__point"><b>客户</b>：浏览、下单、支付、申请退款</div>
        <div class="auth__point"><b>卖家</b>：发布技能、上下架、接单交付</div>
        <div class="auth__point"><b>管理员</b>：不开放自助注册，由管理端分配</div>
      </div>
    </aside>

    <section class="auth__panel">
      <div class="auth__card">
        <h1>注册</h1>
        <p class="auth__sub">第一步选择你的身份，第二步填写账号信息</p>

        <div class="field__label" style="margin-bottom: 8px">选择角色<span class="req">*</span></div>

        <div v-if="loadingRoles" class="loading">正在读取可选角色…</div>
        <div v-else-if="roleError" class="alert alert--danger" style="margin-bottom: 16px">
          {{ roleError }}
          <div class="row" style="margin-top: 10px">
            <button type="button" class="btn btn--ghost btn--sm" @click="loadRoles">重试</button>
          </div>
        </div>
        <div v-else-if="!roleCards.length" class="alert alert--warn" style="margin-bottom: 16px">
          后端没有返回可注册角色。请确认 user_db.t_role 里存在
          <code>customer</code> / <code>provider</code> 两条未删除的角色。
        </div>

        <div v-if="roleCards.length" class="role-picker">
          <button
            v-for="role in roleCards"
            :key="role.id"
            type="button"
            class="role-card"
            :class="{ 'role-card--active': form.roleId === role.id }"
            @click="form.roleId = role.id"
          >
            <span class="role-card__title">{{ role.roleName }}</span>
            <span class="role-card__desc">
              {{ ROLE_CODE_DESC[role.roleCode] || role.description || role.roleCode }}
            </span>
          </button>
        </div>

        <form @submit.prevent="submit">
          <div class="field">
            <label class="field__label" for="reg-username">账号<span class="req">*</span></label>
            <input
              id="reg-username"
              v-model.trim="form.username"
              class="input"
              autocomplete="username"
              placeholder="登录用的账号，建议英文+数字"
            />
          </div>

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
          <button class="btn btn--block" type="submit" :disabled="loading || !roleCards.length">
            {{ loading ? '提交中…' : currentRole ? `注册为${currentRole.roleName}` : '请先选择角色' }}
          </button>
        </form>

        <p class="auth__foot">已有账号？<RouterLink to="/login">返回登录</RouterLink></p>
      </div>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import VerifyCodeField from '../components/VerifyCodeField.vue'
import { listRegisterRoles, register } from '../api/user'
import { ROLE_CODE_DESC, SELF_REGISTER_ROLE_CODES } from '../utils/constants'
import { toast, toastError } from '../utils/toast'

const router = useRouter()

const roles = ref([])
const loadingRoles = ref(false)
const loading = ref(false)
const roleError = ref('')

const form = reactive({
  roleId: null,
  username: '',
  phone: '',
  email: '',
  password: '',
  confirmPassword: '',
  /** 手机号收到的验证码 */
  phoneCode: '',
  /** 邮箱收到的验证码（只有「不填手机号」时才需要） */
  emailCode: ''
})

/** 后端按白名单返回，这里再按固定顺序排一次，保证「客户」排在第一位 */
const roleCards = computed(() => {
  const order = new Map(SELF_REGISTER_ROLE_CODES.map((code, index) => [code, index]))
  return [...roles.value].sort(
    (a, b) => (order.get(a.roleCode) ?? 99) - (order.get(b.roleCode) ?? 99)
  )
})

const currentRole = computed(() => roles.value.find((r) => r.id === form.roleId) || null)

async function loadRoles() {
  loadingRoles.value = true
  roleError.value = ''
  try {
    roles.value = (await listRegisterRoles()) ?? []
    // 默认选中第一个（客户），少一次点击
    if (!form.roleId && roles.value.length) {
      form.roleId = roleCards.value[0].id
    }
  } catch (e) {
    roles.value = []
    roleError.value =
      e?.message ||
      '可选角色加载失败。请确认 skill-user 已启动，且网关白名单包含 /user/roles/options'
  } finally {
    loadingRoles.value = false
  }
}

/** 前端先挡一遍，规则与 RegisterDto 上的注解保持一致，避免白跑一次请求 */
function validate() {
  if (!form.roleId) return '请选择角色'
  if (!form.username) return '账号不能为空'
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
      username: form.username,
      password: form.password,
      // 没填的传空串：后端 normalize 后落库为 null，
      // 这样 uk_phone / uk_email 的 NULL 多行特性才能生效（两人都不填手机号不会撞唯一键）
      phone: form.phone || '',
      email: form.email || '',
      // 验证码与联系方式一起提交，后端在创建用户前校验。
      // 手机号优先：填了手机号时后端只校验 phoneCode，emailCode 会被忽略。
      phoneCode: form.phoneCode || '',
      emailCode: form.emailCode || '',
      roleId: form.roleId
    })
    toast.success('注册成功，请使用新账号登录')
    router.replace({ path: '/login', query: { username: form.username } })
  } catch (e) {
    toastError(e, '注册失败')
  } finally {
    loading.value = false
  }
}

onMounted(loadRoles)
</script>
