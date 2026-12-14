<template>
  <div class="field">
    <label v-if="label" class="field__label">
      {{ label }}<span v-if="required" class="req">*</span>
    </label>
    <div class="code-row">
      <input
        v-model.trim="code"
        class="input"
        inputmode="numeric"
        :maxlength="maxlength"
        :placeholder="placeholder"
        :disabled="disabled"
        @keyup.enter="$emit('enter')"
      />
      <button
        class="btn btn--ghost code-row__btn"
        type="button"
        :disabled="disabled || sending || countdown > 0"
        @click="send"
      >
        {{ sending ? '发送中…' : countdown > 0 ? `${countdown}s 重发` : '获取验证码' }}
      </button>
    </div>
    <span v-if="hint" class="field__hint">{{ hint }}</span>
    <!--
      开发模式提示：短信通道没有资质时，验证码不会真的发到手机/邮箱，
      而是由服务端回显到这里。答辩演示「收码 → 填码」全流程靠的就是它。
      生产环境（echo-code=false）这一行永远不会出现。
    -->
    <p v-if="debugCode" class="code-dev">
      【开发模式】验证码：<b>{{ debugCode }}</b>
      <span>（未真实发送，仅本地演示）</span>
    </p>
    <p v-else-if="notice" class="code-notice">{{ notice }}</p>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { sendVerifyCode } from '../api/user'
import { toast, toastError } from '../utils/toast'

/**
 * 「验证码输入框 + 获取验证码按钮」组合控件。
 *
 * 抽成组件的原因：注册页有两个（手机号、邮箱），找回密码页有一个，
 * 而这三处的逻辑完全一样 —— 60 秒倒计时、发送中禁用、开发模式回显、
 * 失败提示。复制三份的话，改一处倒计时文案就要改三个文件，早晚不一致。
 *
 * 组件自己负责调用发送接口，父组件只要给「发给谁、什么场景」：
 *   target  —— 手机号或邮箱（父组件的输入框值）
 *   channel —— phone / email
 *   scene   —— register / reset / login
 *   username—— 仅 scene=reset 需要（服务端用它校验联系方式归属）
 */
const props = defineProps({
  /** v-model 绑定的验证码文本 */
  modelValue: { type: String, default: '' },
  label: { type: String, default: '验证码' },
  required: { type: Boolean, default: true },
  /** phone / email */
  channel: { type: String, default: 'phone' },
  /** register / reset / login */
  scene: { type: String, default: 'register' },
  /** 接收验证码的手机号或邮箱 */
  target: { type: String, default: '' },
  /** 找回密码场景需要：账号 */
  username: { type: String, default: '' },
  disabled: { type: Boolean, default: false },
  hint: { type: String, default: '' },
  placeholder: { type: String, default: '请输入验证码' },
  maxlength: { type: [String, Number], default: 10 }
})

const emit = defineEmits(['update:modelValue', 'sent', 'enter'])

const code = computed({
  get: () => props.modelValue,
  set: (v) => emit('update:modelValue', v)
})

const sending = ref(false)
const countdown = ref(0)
const notice = ref('')
const debugCode = ref('')
let timer = null

const PHONE_RE = /^1[3-9]\d{9}$/
const EMAIL_RE = /^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/

function startCountdown(seconds) {
  stopTimer()
  countdown.value = Math.max(1, Number(seconds) || 60)
  timer = setInterval(() => {
    countdown.value -= 1
    if (countdown.value <= 0) stopTimer()
  }, 1000)
}

function stopTimer() {
  if (timer) {
    clearInterval(timer)
    timer = null
  }
  if (countdown.value <= 0) countdown.value = 0
}

async function send() {
  const target = String(props.target || '').trim()
  if (!target) {
    return toast.warn(`请先填写${props.channel === 'email' ? '邮箱' : '手机号'}`)
  }
  // 前端先做一次格式校验：格式都不对就没必要浪费一次请求，也不会占用发送配额
  const valid = props.channel === 'email' ? EMAIL_RE.test(target) : PHONE_RE.test(target)
  if (!valid) {
    return toast.warn(`${props.channel === 'email' ? '邮箱' : '手机号'}格式不正确`)
  }

  sending.value = true
  try {
    const vo = await sendVerifyCode({
      scene: props.scene,
      channel: props.channel,
      target,
      username: props.username || undefined
    })
    notice.value = vo?.notice || ''
    debugCode.value = vo?.debugCode || ''
    startCountdown(vo?.cooldownSeconds)
    emit('sent', vo)
    // 有 debugCode 时不用再弹 toast，页面上已经明明白白写着验证码了
    if (!debugCode.value) {
      toast.success(notice.value || '验证码已发送')
    }
  } catch (e) {
    toastError(e, '获取验证码失败')
  } finally {
    sending.value = false
  }
}

// 目标（手机号/邮箱）被用户改动后，之前那次的「已发送」提示就不成立了，
// 顺手清掉，避免出现「改成了新邮箱，页面还显示已发送至旧邮箱」的误导。
watch(
  () => props.target,
  () => {
    notice.value = ''
    debugCode.value = ''
  }
)

onBeforeUnmount(stopTimer)

/** 供父组件在提交失败后清空回显（例如验证码已被消费） */
defineExpose({
  clear() {
    debugCode.value = ''
    notice.value = ''
  }
})
</script>

<style scoped>
.code-row {
  display: flex;
  gap: 8px;
  align-items: stretch;
}

.code-row .input {
  flex: 1 1 auto;
  min-width: 0;
}

/* 按钮宽度固定，避免倒计时文案变化时整行抖动 */
.code-row__btn {
  flex: 0 0 auto;
  min-width: 104px;
  white-space: nowrap;
}

.code-dev {
  margin: 6px 0 0;
  padding: 6px 8px;
  border-left: 3px solid var(--warn);
  background: var(--warn-soft);
  color: var(--warn);
  font-size: 12.5px;
  line-height: 1.5;
}

.code-dev b {
  font-size: 14px;
  letter-spacing: 2px;
}

.code-dev span {
  color: var(--ink-mute);
  margin-left: 4px;
}

.code-notice {
  margin: 6px 0 0;
  font-size: 12px;
  color: var(--ok);
}
</style>
