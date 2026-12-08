<template>
  <div class="card consult">
    <!-- ==================== 左：会话列表 ==================== -->
    <aside class="consult__list">
      <div class="consult__list-head">
        <b>咨询会话</b>
        <span class="row" style="gap: 6px">
          <span class="tag" :class="liveBadge.tone">{{ liveBadge.label }}</span>
          <button class="btn btn--ghost btn--sm" :disabled="sessionsLoading" @click="loadSessions">
            {{ sessionsLoading ? '…' : '刷新' }}
          </button>
        </span>
      </div>

      <div v-if="sessionsLoading && !sessions.length" class="loading">加载中…</div>
      <div v-else-if="!sessions.length" class="empty" style="padding: 24px 12px">
        还没有咨询。<br />到技能详情页点「咨询服务商」发起会话。
      </div>
      <ul v-else class="session-list">
        <li
          v-for="s in sessions"
          :key="s.id"
          class="session"
          :class="{ 'session--active': s.id === activeId }"
          @click="selectSession(s.id)"
        >
          <img v-if="s.peerAvatar" :src="s.peerAvatar" class="session__avatar" alt="avatar" />
          <span v-else class="session__avatar session__avatar--text">
            {{ avatarLetter(s.peerNickname) }}
          </span>
          <div class="session__body">
            <div class="session__row">
              <b class="session__name">{{ s.peerNickname || `用户${s.peerUserId}` }}</b>
              <span class="session__time">{{ formatRelative(s.lastMsgTime) }}</span>
            </div>
            <div class="session__row">
              <span class="session__preview">{{ s.lastMsgPreview || '（还没有消息）' }}</span>
              <span v-if="s.myUnread" class="session__badge">{{ s.myUnread > 99 ? '99+' : s.myUnread }}</span>
            </div>
            <div class="session__row">
              <span class="tag tag--muted" style="font-size: 10.5px">
                {{ CONSULT_ROLE_LABEL[s.myRole] || s.myRole }}
              </span>
              <span v-if="s.skillTitle" class="session__skill">关于：{{ s.skillTitle }}</span>
            </div>
          </div>
        </li>
      </ul>
    </aside>

    <!-- ==================== 右：聊天窗口 ==================== -->
    <section class="consult__chat">
      <div v-if="!activeSession" class="consult__placeholder">
        <div>
          <p style="font-size: 15px; font-weight: 600">选择一个会话开始沟通</p>
          <p class="cell-mute" style="font-size: 12.5px; max-width: 420px; margin: 8px auto 0">
            为保障双方权益，请使用站内咨询沟通 —— 平台会对消息中的手机号、邮箱、
            微信/QQ 号自动脱敏，避免站外交易带来的纠纷风险。
          </p>
        </div>
      </div>

      <template v-else>
        <header class="consult__chat-head">
          <div class="row" style="gap: 10px">
            <b>{{ activeSession.peerNickname || `用户${activeSession.peerUserId}` }}</b>
            <span class="tag tag--info">{{ CONSULT_ROLE_LABEL[activeSession.myRole] }}</span>
            <span v-if="activeSession.status === 2" class="tag tag--muted">会话已关闭</span>
          </div>
          <span class="cell-mute" style="font-size: 12px">
            {{ liveBadge.hint }}
          </span>
        </header>

        <div ref="scrollBox" class="consult__messages">
          <div v-if="messagesLoading" class="loading">加载中…</div>
          <template v-else>
            <div v-if="hasMore" class="consult__more">
              <button class="btn--link" :disabled="historyLoading" @click="loadMoreHistory">
                {{ historyLoading ? '加载中…' : '↑ 加载更早的消息' }}
              </button>
            </div>

            <div v-if="!messages.length" class="empty" style="padding: 24px">
              还没有消息，打个招呼吧
            </div>

            <div
              v-for="m in messages"
              :key="m.id || m.localId"
              class="msg"
              :class="m.fromMe ? 'msg--mine' : 'msg--peer'"
            >
              <!--
                发送人昵称：双方都显示。
                服务端已经在消息里带了 fromNickname（取 displayName：昵称 → 账号兜底），
                这里再留两层兜底是为了防「本地乐观插入的那条消息还没有昵称」时的空白。
                昵称自动分配规则见后端 NicknameGenerator（形容词+意象名词+3位数字）。
              -->
              <span class="msg__sender">{{ senderName(m) }}</span>
              <div class="msg__bubble" :class="{ 'msg__bubble--pending': m.pending }">
                <span class="msg__text">{{ m.content }}</span>
                <span class="msg__meta">
                  {{ m.pending ? '发送中…' : formatRelative(m.createTime) }}
                  <template v-if="m.fromMe && !m.pending">
                    · {{ m.isRead === 1 ? '已读' : '未读' }}
                  </template>
                </span>
              </div>
              <span v-if="m.riskFlag === 1" class="msg__risk" title="内容含联系方式，已被平台脱敏">
                已脱敏
              </span>
            </div>
          </template>
        </div>

        <footer class="consult__composer">
          <textarea
            v-model="draft"
            class="textarea"
            maxlength="2000"
            placeholder="输入消息，Enter 发送，Shift+Enter 换行"
            style="min-height: 62px"
            :disabled="activeSession.status === 2"
            @keydown.enter.exact.prevent="onSend"
          ></textarea>
          <div class="row" style="justify-content: space-between">
            <span class="cell-mute" style="font-size: 11.5px">
              消息中的手机号 / 邮箱 / 微信会被自动打码，命中时消息旁会标记「已脱敏」
            </span>
            <button
              class="btn"
              :disabled="sending || !draft.trim() || activeSession.status === 2"
              @click="onSend"
            >
              {{ sending ? '发送中…' : '发送' }}
            </button>
          </div>
        </footer>
      </template>
    </section>
  </div>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  historyMessages,
  markSessionRead,
  pageSessions,
  pullMessages,
  sendMessage
} from '../api/consult'
import { CONSULT_ROLE_LABEL } from '../utils/constants'
import { avatarLetter, formatRelative } from '../utils/format'
import { subscribeLive } from '../utils/live'
import { toast, toastError } from '../utils/toast'
const route = useRoute()
const router = useRouter()

const sessions = ref([])
const sessionsLoading = ref(false)
const activeId = ref(null)
const messages = ref([])
const messagesLoading = ref(false)
const historyLoading = ref(false)
const hasMore = ref(false)
const sending = ref(false)
const draft = ref('')
const scrollBox = ref(null)

/** SSE 连接状态：'open' 表示实时，其它一律靠轮询兜底 */
const sseState = ref('idle')
let unsubscribeLive = null
let pollTimer = null

const activeSession = computed(() => sessions.value.find((s) => s.id === activeId.value) ?? null)

const liveBadge = computed(() => {
  if (sseState.value === 'open') {
    return { label: '实时', tone: 'tag--ok', hint: '已连接实时通道，新消息会立即出现' }
  }
  if (sseState.value === 'idle') {
    return { label: '轮询', tone: 'tag--muted', hint: '每 5 秒自动拉取一次新消息' }
  }
  // error / closed：实时通道不可用，明确告诉用户现在是轮询，而不是装作实时
  return { label: '轮询', tone: 'tag--warn', hint: '实时通道不可用，已自动降级为 5 秒轮询' }
})

/** 最后一条真实消息的 id，作为增量拉取的游标 */
const lastMsgId = computed(() => {
  for (let i = messages.value.length - 1; i >= 0; i -= 1) {
    const m = messages.value[i]
    if (m.id) return m.id
  }
  return 0
})

/**
 * 会话列表最多拉 50 个：一页就够日常使用，
 * 再多的历史会话应该靠搜索/归档解决，而不是一次全渲染出来。
 */
async function loadSessions() {
  sessionsLoading.value = true
  try {
    const data = await pageSessions({ pageNum: 1, pageSize: 50 })
    sessions.value = data?.records ?? []
  } catch (e) {
    sessions.value = []
    toastError(e, '会话列表加载失败')
  } finally {
    sessionsLoading.value = false
  }
}

/**
 * 打开会话。
 *
 * 首次加载用 history（返回**最近** N 条，SQL 内部是 DESC 取完再反转），
 * 不能用 pull(afterId=0) —— 那是 `id > 0 ORDER BY id ASC LIMIT n`，
 * 拿到的是整个会话最古老的 n 条，长会话会直接"跳"到第一页看不到最新消息。
 * 这是这套接口最容易用错的地方，后端注释里也是这么规定的。
 */
async function selectSession(sessionId) {
  if (activeId.value === sessionId) return
  activeId.value = sessionId
  messages.value = []
  hasMore.value = false
  messagesLoading.value = true

  // 地址栏同步一下，刷新后还能回到同一个会话
  if (String(route.query.sessionId || '') !== String(sessionId)) {
    router.replace({ path: '/consult', query: { sessionId } })
  }

  try {
    const list = await historyMessages({ sessionId, size: 30 })
    messages.value = list ?? []
    hasMore.value = messages.value.length >= 30
    await markReadSafe(sessionId)
    await nextTick()
    scrollToBottom()
    // 已读之后本地把未读清掉，不等下一次刷新列表
    const target = sessions.value.find((s) => s.id === sessionId)
    if (target) target.myUnread = 0
  } catch (e) {
    toastError(e, '聊天记录加载失败')
  } finally {
    messagesLoading.value = false
  }
}

async function loadMoreHistory() {
  if (!activeId.value || historyLoading.value) return
  const firstId = messages.value.find((m) => m.id)?.id
  if (!firstId) return
  historyLoading.value = true
  try {
    const list = await historyMessages({ sessionId: activeId.value, beforeId: firstId, size: 30 })
    if (!list?.length) {
      hasMore.value = false
      return
    }
    // 保留当前滚动位置：往上插入历史后如果直接跳到底部会很突兀
    const box = scrollBox.value
    const prevHeight = box ? box.scrollHeight : 0
    messages.value = [...list, ...messages.value]
    hasMore.value = list.length >= 30
    await nextTick()
    if (box) box.scrollTop = box.scrollHeight - prevHeight
  } catch (e) {
    toastError(e, '加载更早消息失败')
  } finally {
    historyLoading.value = false
  }
}

async function markReadSafe(sessionId) {
  try {
    await markSessionRead(sessionId)
  } catch {
    // 标记已读失败不影响聊天，下次进入会再试
  }
}

/**
 * 消息上显示的发送人昵称。
 *
 * 优先级：服务端下发的 fromNickname → 本地兜底。
 * 兜底是为了覆盖「刚点发送、本地乐观插入的那条消息」：
 * 那一刻服务端还没回包，消息对象里没有 fromNickname，
 * 如果直接渲染成空白，气泡上方会闪一下空行，看着像渲染坏了。
 */
function senderName(m) {
  if (m && m.fromNickname) return m.fromNickname
  if (m && m.fromMe) return '我'
  const peer = activeSession.value
  if (peer && peer.peerNickname) return peer.peerNickname
  return m && m.fromUserId ? `用户${m.fromUserId}` : '对方'
}

function appendMessage(msg) {
  if (!msg) return
  // SSE 与轮询可能同时把同一条消息给你：按 id 去重，否则会出现两条一样的
  if (msg.id && messages.value.some((m) => m.id === msg.id)) return
  messages.value.push(msg)
  const stick = isNearBottom()
  nextTick(() => {
    if (stick) scrollToBottom()
  })
}

function isNearBottom() {
  const box = scrollBox.value
  if (!box) return true
  return box.scrollHeight - box.scrollTop - box.clientHeight < 80
}

function scrollToBottom() {
  const box = scrollBox.value
  if (box) box.scrollTop = box.scrollHeight
}

/**
 * 发送消息。
 *
 * 乐观追加一条 pending 消息让输入立刻有反馈，
 * 服务端返回后用真实消息替换（带 id / 真实时间 / riskFlag）。
 * clientMsgId 必须传：网络超时重发时后端靠它去重，
 * 否则用户会看到两条一模一样的话。
 */
async function onSend() {
  const content = draft.value.trim()
  if (!content || !activeId.value || sending.value) return

  const clientMsgId = `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`
  const localId = `local-${clientMsgId}`
  const temp = {
    localId,
    id: null,
    sessionId: activeId.value,
    content,
    fromMe: true,
    pending: true,
    createTime: null,
    isRead: 0,
    riskFlag: 0
  }
  messages.value.push(temp)
  draft.value = ''
  sending.value = true
  nextTick(scrollToBottom)

  try {
    const saved = await sendMessage({
      sessionId: activeId.value,
      content,
      contentType: 1,
      clientMsgId
    })
    const index = messages.value.findIndex((m) => m.localId === localId)
    if (index > -1) {
      messages.value[index] = { ...saved, fromMe: true, pending: false }
    }
    // 服务端脱敏过：内容变了就提示一下，用户才知道自己发的号被打了码
    if (saved?.riskFlag === 1 && saved.content !== content) {
      toast.info('消息中的联系方式已被自动脱敏')
    }
    loadSessions()
    nextTick(scrollToBottom)
  } catch (e) {
    // 发送失败：把消息标红撤回输入框，避免用户以为发出去了
    messages.value = messages.value.filter((m) => m.localId !== localId)
    draft.value = content
    toastError(e, '发送失败')
  } finally {
    sending.value = false
  }
}

/** 增量拉取：SSE 与轮询共用，靠 id 去重所以重复调用是安全的 */
async function pullNew() {
  if (!activeId.value) return
  try {
    const list = await pullMessages({ sessionId: activeId.value, afterId: lastMsgId.value, size: 50 })
    if (list?.length) {
      list.forEach(appendMessage)
      await markReadSafe(activeId.value)
      const target = sessions.value.find((s) => s.id === activeId.value)
      if (target) target.myUnread = 0
    }
  } catch {
    // 拉取失败静默：下一次轮询会再试
  }
}

function openFromQuery() {
  const id = Number(route.query.sessionId)
  if (id) selectSession(id)
}

onMounted(async () => {
  await loadSessions()
  openFromQuery()

  // 实时通道：只负责"更快看到"，可靠性由上面的 pull 兜底
  unsubscribeLive = subscribeLive({
    onMessage: (msg) => {
      if (msg?.sessionId === activeId.value) {
        appendMessage({ ...msg, fromMe: Boolean(msg.fromMe) })
        markReadSafe(activeId.value)
      }
      loadSessions()
    },
    onState: (state) => {
      sseState.value = state
    }
  })

  // 轮询兜底：无论 SSE 在不在都开着，5 秒一次。
  // 只在 SSE 没连上时才有实际请求（pullNew 内部按游标拉，空数据几乎零成本）。
  pollTimer = setInterval(() => {
    if (sseState.value !== 'open') {
      pullNew()
      loadSessions()
    }
  }, 5000)
})

onBeforeUnmount(() => {
  if (unsubscribeLive) unsubscribeLive()
  if (pollTimer) clearInterval(pollTimer)
})
</script>

<style scoped>
.consult {
  display: grid;
  grid-template-columns: 300px 1fr;
  gap: 0;
  padding: 0;
  overflow: hidden;
  min-height: calc(100vh - 130px);
}

@media (max-width: 860px) {
  .consult {
    grid-template-columns: 1fr;
  }
}

/* ===== 左栏 ===== */
.consult__list {
  border-right: 1px solid var(--line);
  display: flex;
  flex-direction: column;
  min-height: 0;
  background: #fbfcfe;
}

.consult__list-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 12px 14px;
  border-bottom: 1px solid var(--line);
  flex-wrap: wrap;
}

.session-list {
  list-style: none;
  margin: 0;
  padding: 6px;
  overflow-y: auto;
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.session {
  display: flex;
  gap: 10px;
  padding: 9px 10px;
  border-radius: 0;
  cursor: pointer;
  transition: background 0.12s;
}

.session:hover {
  background: #eef2fa;
}

.session--active {
  background: var(--brand-soft);
}

.session__avatar {
  width: 36px;
  height: 36px;
  border-radius: 0;
  object-fit: cover;
  background: var(--brand-soft);
  flex: 0 0 36px;
}

.session__avatar--text {
  display: grid;
  place-items: center;
  color: var(--brand-dark);
  font-weight: 700;
  font-size: 13px;
}

.session__body {
  min-width: 0;
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.session__row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  min-width: 0;
}

.session__name {
  font-size: 13.5px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.session__time {
  font-size: 11px;
  color: var(--ink-mute);
  flex: 0 0 auto;
}

.session__preview {
  font-size: 12px;
  color: var(--ink-mute);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  flex: 1;
}

.session__skill {
  font-size: 11px;
  color: var(--ink-mute);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.session__badge {
  flex: 0 0 auto;
  min-width: 17px;
  height: 17px;
  padding: 0 5px;
  border-radius: 0;
  background: var(--danger);
  color: #fff;
  font-size: 10.5px;
  font-weight: 600;
  display: grid;
  place-items: center;
}

/* ===== 右栏 ===== */
.consult__chat {
  display: flex;
  flex-direction: column;
  min-height: 0;
  min-width: 0;
}

.consult__placeholder {
  flex: 1;
  display: grid;
  place-items: center;
  text-align: center;
  padding: 40px;
  color: var(--ink-soft);
}

.consult__chat-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 11px 16px;
  border-bottom: 1px solid var(--line);
  flex-wrap: wrap;
}

.consult__messages {
  flex: 1;
  overflow-y: auto;
  padding: 14px 16px;
  display: flex;
  flex-direction: column;
  gap: 10px;
  background: #fafbfd;
  min-height: 320px;
  max-height: calc(100vh - 330px);
}

.consult__more {
  text-align: center;
  padding-bottom: 4px;
}

.msg {
  display: flex;
  flex-direction: column;
  gap: 2px;
  max-width: 74%;
}

.msg--mine {
  align-self: flex-end;
  align-items: flex-end;
}

.msg--peer {
  align-self: flex-start;
  align-items: flex-start;
}

.msg__bubble {
  padding: 9px 13px;
  /*
   * 聊天气泡刻意做成圆角，是全站唯一破例的地方。
   * 其它页面统一用直角（--radius: 0px），是为了去掉「卡片式 AI 风」；
   * 但对话气泡如果也是直角，会读起来像一列表格数据而不是"有人在说话"。
   * 对话气泡的圆角是通行约定，这里保留，并且只在此处保留。
   * 再配合下面「自己/对方各收一个角」，让气泡有从某一侧发出的方向感。
   */
  border-radius: 14px;
  font-size: 13.5px;
  line-height: 1.6;
  background: #fff;
  border: 1px solid var(--line);
  word-break: break-word;
  white-space: pre-wrap;
}

/* 发送人昵称：位于气泡上方，颜色比正文淡，不抢内容 */
.msg__sender {
  margin-bottom: 3px;
  font-size: 11.5px;
  color: var(--ink-mute);
  line-height: 1.3;
}

.msg--mine .msg__bubble {
  background: var(--brand);
  color: #fff;
  border-color: transparent;
  /* 右下角收小，做出"从我这侧发出"的方向感 */
  border-bottom-right-radius: 4px;
}

.msg--peer .msg__bubble {
  border-bottom-left-radius: 4px;
}

.msg__bubble--pending {
  opacity: 0.65;
}

.msg__meta {
  display: block;
  margin-top: 3px;
  font-size: 10.5px;
  opacity: 0.72;
}

.msg__risk {
  font-size: 10.5px;
  color: var(--warn);
}

.consult__composer {
  border-top: 1px solid var(--line);
  padding: 10px 14px 12px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  background: #fff;
}
</style>
