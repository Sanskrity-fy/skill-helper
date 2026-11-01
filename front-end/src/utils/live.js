import { BASE_URL, TOKEN_KEY, getToken } from '../api/request'

/**
 * 全局唯一的 SSE 连接管理器。
 *
 * 抽取成独立模块（而不是塞进某个 Pinia store）的原因：
 * 导航栏红点、咨询会话页、消息中心三处都需要同一条连接。
 * 每处各开一个 EventSource 会变成 3 条长连接（浏览器对同域并发连接数有限制，
 * HTTP/1.1 下同一域名通常只允许 6 个），这是典型的资源浪费。
 *
 * 【这一层永远不承担"消息不丢"的责任】
 * 消息的可靠性由「后端先落库 + 客户端按 lastMsgId 拉增量」保证。
 * SSE 断了、token 过期了、代理把连接掐了 —— 调用方一律用轮询兜底，
 * 功能只是慢几秒，不会缺消息。所以这里的所有失败都只降级、不抛异常。
 *
 * 【状态语义】
 *   'idle'   还没建连接（未登录或没人订阅）
 *   'open'   连接正常
 *   'error'  出过错、正在退避重连 —— 调用方应该启动轮询兜底
 *   'closed' 已被调用方关闭
 */

const subscribers = new Set()

let source = null
let retryTimer = null
let retryDelay = 1000
let state = 'idle'
/** 已经退避到上限还失败：不再重连，完全交给轮询 */
let gaveUp = false
const MAX_DELAY = 30000
const MAX_ATTEMPTS = 6
let attempts = 0

function setState(next) {
  if (state === next) return
  state = next
  subscribers.forEach((sub) => {
    try {
      sub.onState?.(next)
    } catch {
      /* 单个订阅者的异常不能影响其它订阅者 */
    }
  })
}

function emit(kind, payload) {
  subscribers.forEach((sub) => {
    try {
      sub[kind]?.(payload)
    } catch {
      /* 同上 */
    }
  })
}

function clearRetry() {
  if (retryTimer) {
    clearTimeout(retryTimer)
    retryTimer = null
  }
}

function closeSource() {
  if (source) {
    source.close()
    source = null
  }
}

function scheduleReconnect() {
  clearRetry()
  if (gaveUp) {
    setState('error')
    return
  }
  if (!getToken() || subscribers.size === 0) {
    setState('idle')
    return
  }

  attempts += 1
  if (attempts > MAX_ATTEMPTS) {
    // 反复失败就别再重连了：继续重连只会在控制台和网关日志里刷屏，
    // 而调用方的轮询兜底本来就能把功能撑住
    gaveUp = true
    setState('error')
    return
  }

  const delay = retryDelay
  retryDelay = Math.min(retryDelay * 2, MAX_DELAY)
  setState('error')
  retryTimer = setTimeout(ensureSource, delay)
}

function ensureSource() {
  if (source || subscribers.size === 0 || gaveUp) return
  const token = getToken()
  if (!token) {
    setState('idle')
    return
  }

  try {
    // EventSource 不能自定义请求头，token 只能走 query（网关对这条路径开了白名单）
    source = new EventSource(`${BASE_URL}/service/consult/sse?token=${encodeURIComponent(token)}`)
  } catch (e) {
    // 环境不支持 EventSource（极老的浏览器 / 被 CSP 拦）—— 直接交给轮询
    gaveUp = true
    setState('error')
    return
  }

  source.onopen = () => {
    attempts = 0
    retryDelay = 1000
    setState('open')
  }

  source.addEventListener('unread', (event) => {
    const total = Number(event.data)
    emit('onUnread', Number.isNaN(total) ? 0 : total)
  })

  source.addEventListener('message', (event) => {
    let payload
    try {
      payload = JSON.parse(event.data)
    } catch {
      return
    }
    emit('onMessage', payload)
  })

  source.onerror = () => {
    // 浏览器的 EventSource 会自己重连网络类错误（readyState 仍是 CONNECTING），
    // 但 401、网关 404 这类是"服务端明确拒绝"，readyState 会变成 CLOSED，
    // 此时必须由我们重建连接，否则永远不会恢复。
    if (source && source.readyState === EventSource.CLOSED) {
      closeSource()
      scheduleReconnect()
    } else {
      // 正在自动重连：只把状态告诉调用方，让它先启动轮询兜底
      setState('error')
    }
  }
}

/**
 * 订阅实时事件，返回取消订阅函数。
 *
 * @param {object} handlers
 * @param {(msg:object)=>void} [handlers.onMessage] 收到新咨询消息
 * @param {(total:number)=>void} [handlers.onUnread] 咨询未读总数变化
 * @param {(state:string)=>void} [handlers.onState]  连接状态变化
 * @returns {() => void}
 */
export function subscribeLive(handlers = {}) {
  subscribers.add(handlers)
  gaveUp = false
  attempts = 0
  retryDelay = 1000
  ensureSource()

  return () => {
    subscribers.delete(handlers)
    if (subscribers.size === 0) {
      clearRetry()
      closeSource()
      setState('idle')
    }
  }
}

/** 当前连接状态（页面用来显示「实时已降级为轮询」） */
export function liveState() {
  return state
}

/**
 * 登出 / 令牌失效时主动断开。
 *
 * 不主动断开的话，旧的 EventSource 会带着过期 token 一直重连，
 * 网关日志里会持续出现 401 —— 而且重新登录后新连接可能还是没建起来。
 */
export function resetLive() {
  clearRetry()
  closeSource()
  attempts = 0
  retryDelay = 1000
  gaveUp = false
  setState(subscribers.size ? 'idle' : 'idle')
}

// token 被清掉（登出、401）时自动断开，避免拿空 token 无限重连
window.addEventListener('sh:unauthorized', resetLive)
window.addEventListener('storage', (event) => {
  if (event.key === TOKEN_KEY && !event.newValue) resetLive()
})
