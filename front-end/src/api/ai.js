/**
 * AI 智能问答 / 知识库管理接口。
 *
 * 这里有两个「不走统一封装」的地方，都是被 SSE 逼出来的，不是随意破坏约定：
 *   1. {@link streamAiChat} 用原生 fetch + ReadableStream，不用 utils/request.js。
 *      原因：request.js 会 await res.text() 把响应体一次读完，
 *      而流式回答需要逐块读取；它还会把响应当 JSON 解析，SSE 是纯文本帧。
 *   2. 因此 401 / 错误信封的处理要在本文件里重复一小段。
 *      这是刻意的重复——把它塞进 request.js 会让那个文件为唯一一个流式接口长出分支。
 *
 * 其余管理端接口都是普通 JSON，照常用 http 封装。
 */
import { ApiError, BASE_URL, TOKEN_KEY, getToken, http } from './request'

/* ==================================================================
 * 对话
 * ================================================================== */

/** 面板欢迎信息（欢迎语 / 推荐问题 / 模型是否就绪） */
export function getGreeting(roleCode) {
  return http.get('/rag/chat/greeting', roleCode ? { roleCode } : undefined)
}

/** 我的会话列表 */
export function getSessions() {
  return http.get('/rag/chat/sessions')
}

/** 某会话的历史消息 */
export function getMessages(sessionId) {
  return http.get(`/rag/chat/sessions/${encodeURIComponent(sessionId)}/messages`)
}

/** 删除会话 */
export function deleteSession(sessionId) {
  return http.del(`/rag/chat/sessions/${encodeURIComponent(sessionId)}`)
}

/**
 * 发起提问，按 SSE 逐条回调。
 *
 * 为什么会话 id 可能是 undefined：
 * 第一次提问时前端还没有会话，服务端会新建一个并在第一个事件里返回（type=session），
 * 前端拿到后存下来，第二轮起就复用同一个会话，多轮上下文才连得上。
 *
 * @param {object}   params
 * @param {string}   [params.sessionId] 会话 id，可为空
 * @param {string}   params.question    提问内容
 * @param {string}   [params.roleCode]  当前视角（customer / provider / admin）
 * @param {Function} params.onEvent     每收到一个事件回调一次，参数是 { type, data }
 * @param {AbortSignal} [params.signal] 用于「停止生成」
 * @returns {Promise<void>} 流结束时 resolve
 */
export async function streamAiChat({ sessionId, question, roleCode, onEvent, signal }) {
  const headers = {
    'Content-Type': 'application/json',
    /**
     * 注意这里是「首选 SSE，同时也可接受 JSON」，而不是只写 text/event-stream。
     *
     * 原因：建流之前的前置校验失败（知识库为空 / 模型未配置 / 参数不合法）时，
     * 服务端返回的是 application/json 的 Result 信封。如果请求头只声明接受
     * text/event-stream，Spring 的内容协商会拒绝写 JSON，异常处理器自身抛
     * HttpMediaTypeNotAcceptableException，最终浏览器收到 HTTP 500 + 空响应体，
     * 「知识库为空」这种真正有用的信息被彻底吞掉，只剩一句「非预期响应」。
     * 带上 application/json 之后这类错误就能正常读出来并展示给用户。
     */
    Accept: 'text/event-stream, application/json'
  }
  const token = getToken()
  if (token) headers.Authorization = `Bearer ${token}`

  let res
  try {
    res = await fetch(`${BASE_URL}/rag/chat/stream`, {
      method: 'POST',
      headers,
      body: JSON.stringify({
        sessionId: sessionId || undefined,
        question,
        roleCode: roleCode || undefined
      }),
      signal
    })
  } catch (e) {
    if (e.name === 'AbortError') throw e
    throw new ApiError(
      -2,
      '无法连接后端网关，请确认 skill-gateway 已启动在 8080 端口。',
      0,
      e
    )
  }

  if (res.status === 401) {
    localStorage.removeItem(TOKEN_KEY)
    window.dispatchEvent(new CustomEvent('sh:unauthorized'))
    throw new ApiError(401, '登录已过期，请重新登录', 401, null)
  }

  // 前置校验失败（模型未配置 / 知识库为空 / 参数不合法）时，
  // 服务端在建立流之前就返回了标准 Result 信封，按普通 JSON 处理
  const contentType = res.headers.get('content-type') || ''
  if (!contentType.includes('text/event-stream')) {
    let parsed = null
    try {
      parsed = await res.json()
    } catch {
      throw new ApiError(-3, `服务端返回了非预期响应（HTTP ${res.status}）`, res.status, null)
    }
    throw new ApiError(parsed?.code ?? res.status, parsed?.msg || '请求失败', res.status, parsed)
  }

  const reader = res.body.getReader()
  const decoder = new TextDecoder('utf-8')
  let buffer = ''

  try {
    for (;;) {
      const { done, value } = await reader.read()
      if (done) break
      buffer += decoder.decode(value, { stream: true })

      // SSE 以空行分帧。这里按 \n\n 切，剩余不完整的一段留到下一轮
      let index
      while ((index = buffer.indexOf('\n\n')) >= 0) {
        const frame = buffer.slice(0, index)
        buffer = buffer.slice(index + 2)
        const line = frame.split('\n').find((l) => l.startsWith('data:'))
        if (!line) continue
        const payload = line.slice(5).trim()
        if (!payload) continue
        try {
          onEvent(JSON.parse(payload))
        } catch {
          // 单帧坏了不影响整段回答，跳过即可
        }
      }
    }
  } finally {
    // 主动停止时也要把 reader 释放掉，否则连接会挂到服务端超时
    try {
      reader.releaseLock()
    } catch {
      /* ignore */
    }
  }
}

/* ==================================================================
 * 管理端（需要 ai:manage 权限）
 * ================================================================== */

export function getAiStatus() {
  return http.get('/rag/admin/status')
}

export function getDocs() {
  return http.get('/rag/admin/docs')
}

export function getChunks(docId) {
  return http.get(`/rag/admin/docs/${docId}/chunks`)
}

/** 重建全部知识库；force=true 忽略内容哈希全量重算 */
export function reingest(force = false) {
  return http.post(`/rag/admin/ingest${force ? '?force=true' : ''}`)
}

/** 重建单份文档 */
export function reingestOne(docCode) {
  return http.post(`/rag/admin/ingest/${encodeURIComponent(docCode)}`)
}

export function getPrompts() {
  return http.get('/rag/admin/prompts')
}

export function updatePrompt(payload) {
  return http.put('/rag/admin/prompts', payload)
}

export function getWords() {
  return http.get('/rag/admin/words')
}

export function saveWord(payload) {
  return http.post('/rag/admin/words', payload)
}

export function deleteWord(id) {
  return http.del(`/rag/admin/words/${id}`)
}
