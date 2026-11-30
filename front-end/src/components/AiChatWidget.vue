<template>
  <!--
    右下角悬浮的 AI 助手。
    ------------------------------------------------------------------
    为什么做成「悬浮球 + 弹出面板」而不是一个独立页面：
      智能客服的价值在于「随时能问」。做成页面意味着用户要先离开当前操作，
      问完再回来，中间丢上下文（比如正在填的下单表单）。
      悬浮面板可以从任何页面唤起，且不打断主流程。

    为什么只有登录后才有（本组件挂在 MainLayout 里）：
      问答要按角色给不同提示词，还要把对话落到「谁的会话」上，
      匿名用户这两件事都做不了。放在 MainLayout 里天然满足这个约束。
  -->
  <div class="aiw">
    <transition name="aiw-pop">
      <section v-if="open" class="aiw__panel" aria-label="智能助手">
        <header class="aiw__head">
          <div class="aiw__head-main">
            <b class="aiw__title">智能助手</b>
            <span class="tag tag--muted">{{ roleLabel }}</span>
          </div>
          <div class="aiw__head-actions">
            <button
              v-if="selectableRoles.length > 1"
              class="aiw__icon-btn"
              type="button"
              :title="`切换视角（当前：${roleLabel}）`"
              @click="switchRole"
            >换视角</button>
            <button class="aiw__icon-btn" type="button" title="新对话" @click="resetChat">新对话</button>
            <button class="aiw__icon-btn" type="button" title="关闭" @click="open = false">关闭</button>
          </div>
        </header>

        <p v-if="notReadyReason" class="aiw__banner">{{ notReadyReason }}</p>

        <div ref="scroller" class="aiw__body">
          <!-- 空态：欢迎语 + 推荐问题 -->
          <div v-if="!messages.length && !streaming" class="aiw__empty">
            <p class="aiw__welcome">{{ greeting.welcomeMsg || '你好，有什么可以帮你？' }}</p>
            <p class="aiw__hint">我会依据平台知识库回答，并给出出处。</p>
            <div v-if="quickQuestions.length" class="aiw__quick">
              <button
                v-for="q in quickQuestions"
                :key="q"
                class="aiw__quick-btn"
                type="button"
                @click="ask(q)"
              >{{ q }}</button>
            </div>
          </div>

          <div
            v-for="(m, i) in messages"
            :key="i"
            class="aiw__msg"
            :class="m.role === 1 ? 'aiw__msg--user' : 'aiw__msg--ai'"
          >
            <div class="aiw__bubble">
              <!--
                刻意不使用 v-html 渲染 Markdown：
                回答内容来自大模型，直接注入 HTML 等于把 XSS 的口子交给模型。
                用 white-space: pre-wrap 保留换行，可读性已经够用。
              -->
              <p class="aiw__text">{{ m.content }}<span v-if="m.typing" class="aiw__caret"></span></p>

              <div v-if="m.sources && m.sources.length" class="aiw__sources">
                <div class="aiw__sources-title">参考来源</div>
                <ul class="aiw__sources-list">
                  <li v-for="(s, si) in m.sources" :key="si">
                    <span class="aiw__src-name">{{ s.docName }}</span>
                    <span class="aiw__src-meta">第 {{ (s.chunkIndex ?? 0) + 1 }} 段 · 相似度 {{ (s.score ?? 0).toFixed(2) }}</span>
                  </li>
                </ul>
              </div>
              <p v-if="m.hitWords" class="aiw__hit">命中违规词：{{ m.hitWords }}</p>
            </div>
          </div>

          <p v-if="errorText" class="aiw__error">{{ errorText }}</p>
        </div>

        <footer class="aiw__foot">
          <textarea
            ref="inputRef"
            v-model="draft"
            class="aiw__input"
            rows="2"
            maxlength="1000"
            :placeholder="placeholder"
            :disabled="!chatReady"
            @keydown="onKeydown"
          />
          <div class="aiw__foot-bar">
            <span class="aiw__count">{{ draft.length }}/1000</span>
            <button
              v-if="streaming"
              class="btn btn--ghost btn--sm"
              type="button"
              @click="stopStream"
            >停止</button>
            <button
              class="btn btn--sm"
              type="button"
              :disabled="!chatReady || streaming || !draft.trim()"
              @click="ask(draft)"
            >发送</button>
          </div>
        </footer>
      </section>
    </transition>

    <button
      class="aiw__fab"
      type="button"
      :aria-expanded="open ? 'true' : 'false'"
      :title="open ? '收起智能助手' : '打开智能助手'"
      @click="toggle"
    >
      <!-- 机器人头像用内联 SVG：不依赖任何图标库，也不用 emoji（emoji 在不同系统上长得不一样，而且不符合当前视觉规范） -->
      <svg class="aiw__fab-icon" viewBox="0 0 32 32" aria-hidden="true">
        <rect x="9" y="4" width="2" height="4" fill="currentColor" />
        <rect x="6" y="8" width="20" height="16" stroke="currentColor" stroke-width="2" fill="none" />
        <rect x="11" y="14" width="3" height="3" fill="currentColor" />
        <rect x="18" y="14" width="3" height="3" fill="currentColor" />
        <rect x="12" y="20" width="8" height="1.5" fill="currentColor" />
        <rect x="4" y="13" width="2" height="6" fill="currentColor" />
        <rect x="26" y="13" width="2" height="6" fill="currentColor" />
      </svg>
      <span v-if="!open && unreadTip" class="aiw__fab-dot"></span>
    </button>
  </div>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useAuthStore } from '../store/auth'
import { ROLE_CODE_LABEL } from '../utils/constants'
import { getGreeting, streamAiChat } from '../api/ai'
import { toastError } from '../utils/toast'

const auth = useAuthStore()

const open = ref(false)
const chatReady = ref(true)
const notReadyReason = ref('')
const greeting = ref({ welcomeMsg: '', quickQuestions: [], roleCode: '', roleName: '' })
const messages = ref([])
const draft = ref('')
const streaming = ref(false)
const errorText = ref('')
/** 首次打开时给悬浮球一个小红点，提示「这里有个东西可以点」 */
const unreadTip = ref(true)

const scroller = ref(null)
const inputRef = ref(null)
const sessionId = ref('')
let controller = null

/** 当前视角：优先用用户手动切过的，否则用服务端纠正后的角色码 */
const activeRole = ref('')
const selectableRoles = ref([])

const roleLabel = computed(
  () => ROLE_CODE_LABEL[activeRole.value] || greeting.value.roleName || '客户'
)
const quickQuestions = computed(() => greeting.value.quickQuestions || [])
const placeholder = computed(() =>
  chatReady.value ? '描述你的问题，Enter 发送，Shift+Enter 换行' : '智能助手当前不可用'
)

/**
 * 可选视角：只列出用户真实拥有的角色。
 * 服务端还会再校验一次（传了不属于自己的角色会被忽略），
 * 这里过滤只是为了不显示一个点了没反应的按钮。
 */
function computeSelectableRoles() {
  const owned = new Set(auth.roles || [])
  const list = []
  if (owned.has('admin')) list.push('admin')
  if (owned.has('provider')) list.push('provider')
  if (owned.has('customer') || owned.has('user')) list.push('customer')
  if (!list.length) list.push('customer')
  selectableRoles.value = list
}

async function loadGreeting() {
  try {
    const data = await getGreeting(activeRole.value || undefined)
    greeting.value = data || {}
    activeRole.value = data?.roleCode || 'customer'
    chatReady.value = data?.chatReady !== false
    notReadyReason.value = data?.notReadyReason || ''
  } catch (e) {
    chatReady.value = false
    notReadyReason.value = e?.message || '无法获取智能助手状态'
  }
}

function toggle() {
  open.value = !open.value
  unreadTip.value = false
  if (open.value) {
    loadGreeting()
    nextTick(() => inputRef.value?.focus())
  }
}

function switchRole() {
  const list = selectableRoles.value
  const index = list.indexOf(activeRole.value)
  activeRole.value = list[(index + 1) % list.length]
  // 换视角等于换了提示词，历史对话留着会串味，直接开新会话
  resetChat()
  loadGreeting()
}

function resetChat() {
  stopStream()
  sessionId.value = ''
  messages.value = []
  errorText.value = ''
  draft.value = ''
}

function onKeydown(e) {
  if (e.key === 'Enter' && !e.shiftKey) {
    e.preventDefault()
    ask(draft.value)
  }
}

function stopStream() {
  if (controller) {
    controller.abort()
    controller = null
  }
  streaming.value = false
  // 把「正在输入」的占位气泡收尾，否则它会一直带着光标停在那里
  const last = messages.value[messages.value.length - 1]
  if (last && last.typing) {
    last.typing = false
    if (!last.content) {
      last.content = '（已停止生成）'
    }
  }
}

function scrollToBottom() {
  nextTick(() => {
    const el = scroller.value
    if (el) el.scrollTop = el.scrollHeight
  })
}

/**
 * 提问。
 *
 * 事件协议（服务端按顺序推）：
 *   session → 会话 id（新会话时才有必要）
 *   sources → 本轮检索命中的知识片段
 *   delta   → 回答的一个增量片段（可能很多条）
 *   done    → 结束，带 token 用量与耗时
 *   error   → 结束，带一句人话错误
 */
async function ask(text) {
  const question = String(text || '').trim()
  if (!question || streaming.value) return
  if (!chatReady.value) return

  errorText.value = ''
  draft.value = ''
  messages.value.push({ role: 1, content: question, sources: [] })

  // 先占位一个 AI 气泡，把「参考来源」在检索一返回时就能显示出来。
  //
  // 【注意】必须从数组里把元素取回来用，不能直接用上面 push 进去的那个字面量对象：
  //   messages 是 ref([]) ，push 进数组后 Vue 在【读取】时才把它包装成响应式代理。
  //   拿着原始对象去改 aiMessage.content，等于绕过了代理的 setter，
  //   视图不会更新 —— 表现就是「流式回答一个字都不显示，结束后才一次性出现」。
  messages.value.push({ role: 2, content: '', sources: [], typing: true })
  const aiMessage = messages.value[messages.value.length - 1]

  streaming.value = true
  scrollToBottom()

  controller = new AbortController()
  try {
    await streamAiChat({
      sessionId: sessionId.value,
      question,
      roleCode: activeRole.value,
      signal: controller.signal,
      onEvent: (evt) => {
        if (evt.type === 'session' && evt.data?.sessionId) {
          sessionId.value = evt.data.sessionId
        } else if (evt.type === 'sources') {
          aiMessage.sources = Array.isArray(evt.data) ? evt.data : []
        } else if (evt.type === 'delta') {
          aiMessage.content += evt.data || ''
          scrollToBottom()
        } else if (evt.type === 'done') {
          if (Array.isArray(evt.data?.sources)) aiMessage.sources = evt.data.sources
          if (evt.data?.hitWords?.length) aiMessage.hitWords = evt.data.hitWords.join('、')
        } else if (evt.type === 'error') {
          errorText.value = evt.data || '智能助手暂时不可用'
        }
      }
    })
  } catch (e) {
    if (e.name !== 'AbortError') {
      errorText.value = e?.message || '请求失败'
      if (e.code === 401) toastError(e, '登录已过期')
    }
  } finally {
    aiMessage.typing = false
    if (!aiMessage.content) aiMessage.content = '（没有收到回答）'
    streaming.value = false
    controller = null
    scrollToBottom()
  }
}

onMounted(() => {
  computeSelectableRoles()
  loadGreeting()
})

onBeforeUnmount(() => {
  stopStream()
})
</script>

<style scoped>
.aiw {
  position: fixed;
  right: 24px;
  bottom: 24px;
  z-index: 900;
  font-family: inherit;
}

/* ===== 悬浮球 ===== */
.aiw__fab {
  position: relative;
  width: 52px;
  height: 52px;
  display: grid;
  place-items: center;
  border: 1px solid var(--brand);
  border-radius: 0;
  background: var(--brand);
  color: #fff;
  cursor: pointer;
  transition: background 0.15s;
}

.aiw__fab:hover {
  background: var(--brand-dark);
}

.aiw__fab-icon {
  width: 26px;
  height: 26px;
}

/* 未读提示点：一个 6px 的方块，呼应「方角」视觉，不用圆形 */
.aiw__fab-dot {
  position: absolute;
  top: 6px;
  right: 6px;
  width: 6px;
  height: 6px;
  background: var(--danger);
}

/* ===== 面板 ===== */
.aiw__panel {
  position: absolute;
  right: 0;
  bottom: 64px;
  width: 384px;
  height: 540px;
  display: flex;
  flex-direction: column;
  background: var(--panel);
  border: 1px solid var(--line-strong);
  border-radius: 0;
  box-shadow: none;
  overflow: hidden;
}

.aiw__head {
  flex: 0 0 auto;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 10px 12px;
  border-bottom: 1px solid var(--line);
}

.aiw__head-main {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.aiw__title {
  font-size: 13.5px;
}

.aiw__head-actions {
  display: flex;
  align-items: center;
  gap: 2px;
}

.aiw__icon-btn {
  padding: 3px 6px;
  border: 0;
  border-radius: 0;
  background: transparent;
  color: var(--ink-mute);
  font-family: inherit;
  font-size: 12px;
  cursor: pointer;
}

.aiw__icon-btn:hover {
  background: var(--brand-soft);
  color: var(--ink);
}

.aiw__banner {
  margin: 0;
  padding: 8px 12px;
  border-bottom: 1px solid var(--line);
  border-left: 3px solid var(--warn);
  background: var(--warn-soft);
  color: var(--warn);
  font-size: 12px;
  line-height: 1.5;
}

/* ===== 消息区 ===== */
.aiw__body {
  flex: 1 1 auto;
  overflow-y: auto;
  padding: 12px;
  background: var(--bg);
}

.aiw__empty {
  padding: 8px 2px;
}

.aiw__welcome {
  margin: 0 0 6px;
  font-size: 13px;
  line-height: 1.6;
  color: var(--ink);
}

.aiw__hint {
  margin: 0 0 12px;
  font-size: 12px;
  color: var(--ink-mute);
}

.aiw__quick {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.aiw__quick-btn {
  padding: 7px 10px;
  border: 1px solid var(--line);
  border-radius: 0;
  background: var(--panel);
  color: var(--ink-soft);
  font-family: inherit;
  font-size: 12.5px;
  text-align: left;
  cursor: pointer;
}

.aiw__quick-btn:hover {
  border-color: var(--line-strong);
  background: var(--brand-soft);
  color: var(--ink);
}

.aiw__msg {
  display: flex;
  margin-bottom: 10px;
}

.aiw__msg--user {
  justify-content: flex-end;
}

.aiw__msg--ai {
  justify-content: flex-start;
}

.aiw__bubble {
  max-width: 88%;
  padding: 8px 10px;
  border: 1px solid var(--line);
  border-radius: 0;
  background: var(--panel);
}

.aiw__msg--user .aiw__bubble {
  border-color: var(--brand);
  background: var(--brand);
  color: #fff;
}

.aiw__text {
  margin: 0;
  font-size: 13px;
  line-height: 1.65;
  /* 保留换行：回答里有列表和分段，压成一行会难读 */
  white-space: pre-wrap;
  word-break: break-word;
}

.aiw__caret {
  display: inline-block;
  width: 6px;
  height: 13px;
  margin-left: 2px;
  background: currentColor;
  vertical-align: text-bottom;
  animation: aiw-blink 1s steps(2, start) infinite;
}

@keyframes aiw-blink {
  to {
    visibility: hidden;
  }
}

.aiw__sources {
  margin-top: 8px;
  padding-top: 8px;
  border-top: 1px dashed var(--line);
}

.aiw__sources-title {
  font-size: 11.5px;
  color: var(--ink-mute);
  margin-bottom: 4px;
}

.aiw__sources-list {
  margin: 0;
  padding: 0;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.aiw__sources-list li {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  align-items: baseline;
  font-size: 11.5px;
  line-height: 1.5;
}

.aiw__src-name {
  color: var(--ink-soft);
}

.aiw__src-meta {
  color: var(--ink-mute);
}

.aiw__hit {
  margin: 6px 0 0;
  font-size: 11.5px;
  color: var(--warn);
}

.aiw__error {
  margin: 8px 0 0;
  padding: 6px 8px;
  border-left: 3px solid var(--danger);
  background: var(--danger-soft);
  color: var(--danger);
  font-size: 12px;
  line-height: 1.5;
}

/* ===== 输入区 ===== */
.aiw__foot {
  flex: 0 0 auto;
  padding: 8px 10px 10px;
  border-top: 1px solid var(--line);
  background: var(--panel);
}

.aiw__input {
  width: 100%;
  padding: 7px 8px;
  border: 1px solid var(--line-strong);
  border-radius: 0;
  font-family: inherit;
  font-size: 13px;
  line-height: 1.55;
  resize: none;
  outline: none;
  background: var(--panel);
  color: var(--ink);
}

.aiw__input:focus {
  border-color: var(--accent);
}

.aiw__input:disabled {
  background: var(--brand-soft);
  color: var(--ink-mute);
}

.aiw__foot-bar {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 6px;
}

.aiw__count {
  margin-right: auto;
  font-size: 11px;
  color: var(--ink-mute);
}

/* ===== 弹出动画：只做位移，不做缩放（缩放观感偏「AI 感」） ===== */
.aiw-pop-enter-active,
.aiw-pop-leave-active {
  transition: opacity 0.12s ease, transform 0.12s ease;
}

.aiw-pop-enter-from,
.aiw-pop-leave-to {
  opacity: 0;
  transform: translateY(6px);
}

@media (max-width: 520px) {
  .aiw {
    right: 12px;
    bottom: 12px;
  }

  .aiw__panel {
    width: calc(100vw - 24px);
    height: 66vh;
  }
}
</style>
