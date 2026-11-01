/**
 * 网络层：所有接口都返回后端统一的 Result 信封 { code, msg, data }。
 *
 * 约定：
 * - code === 200 视为成功，直接返回 data，业务代码不碰信封；
 * - 其它 code 抛 ApiError，页面只需 catch 后 toast(e.message)；
 * - HTTP 401（网关鉴权失败）会额外广播 sh:unauthorized，由 main.js 统一跳登录页。
 */
export const BASE_URL = import.meta.env.VITE_API_BASE || '/api'
export const TOKEN_KEY = 'sh_token'
export const USER_KEY = 'sh_user'

export class ApiError extends Error {
  constructor(code, message, httpStatus = 0, payload = null) {
    super(message)
    this.name = 'ApiError'
    this.code = code
    this.httpStatus = httpStatus
    this.payload = payload
  }
}

export function getToken() {
  return localStorage.getItem(TOKEN_KEY) || ''
}

export function setToken(token) {
  if (token) localStorage.setItem(TOKEN_KEY, token)
  else localStorage.removeItem(TOKEN_KEY)
}

function buildQuery(params) {
  if (!params) return ''
  const entries = Object.entries(params).filter(
    ([, v]) => v !== undefined && v !== null && v !== ''
  )
  if (!entries.length) return ''
  const search = new URLSearchParams()
  // 数组按后端的 List<Long> body 处理，这里只处理标量
  entries.forEach(([k, v]) => search.append(k, v))
  return `?${search.toString()}`
}

async function doFetch(path, { method = 'GET', body, timeout = 20000 } = {}) {
  const headers = { Accept: 'application/json' }
  const token = getToken()
  if (token) headers.Authorization = `Bearer ${token}`

  let payload
  if (body instanceof FormData) {
    // 交给浏览器自己带 multipart 边界，手写 Content-Type 会解析失败
    payload = body
  } else if (body !== undefined) {
    headers['Content-Type'] = 'application/json'
    payload = JSON.stringify(body)
  }

  const controller = new AbortController()
  const timer = setTimeout(() => controller.abort(), timeout)
  let res
  try {
    res = await fetch(BASE_URL + path, {
      method,
      headers,
      body: payload,
      signal: controller.signal
    })
  } catch (e) {
    if (e.name === 'AbortError') {
      throw new ApiError(-1, `请求超时（${timeout / 1000}s）：${method} ${path}`)
    }
    throw new ApiError(
      -2,
      `无法连接后端网关（${method} ${path}）。请确认 skill-gateway 已启动在 8080 端口。`,
      0,
      e
    )
  } finally {
    clearTimeout(timer)
  }

  const text = await res.text()
  let parsed = null
  if (text) {
    try {
      parsed = JSON.parse(text)
    } catch {
      throw new ApiError(
        -3,
        `响应不是合法 JSON（HTTP ${res.status}）：${text.slice(0, 120)}`,
        res.status
      )
    }
  }

  if (res.status === 401) {
    setToken('')
    localStorage.removeItem(USER_KEY)
    window.dispatchEvent(new CustomEvent('sh:unauthorized'))
    throw new ApiError(401, parsed?.msg || '未登录或登录已过期', 401, parsed)
  }

  // 网关没配路由时返回的是 Spring 默认错误体（无 code 字段），这里单独提示，
  // 比抛一个看不懂的 undefined 更容易定位问题。
  if (!parsed || typeof parsed.code === 'undefined') {
    throw new ApiError(
      res.status || -4,
      `接口返回格式不是 Result 信封（HTTP ${res.status} ${method} ${path}）${
        parsed?.error ? '：' + parsed.error : ''
      }`,
      res.status,
      parsed
    )
  }

  if (parsed.code !== 200) {
    throw new ApiError(parsed.code, parsed.msg || '请求失败', res.status, parsed)
  }
  return parsed.data
}

export function request(path, options) {
  return doFetch(path, options)
}

export const http = {
  get: (path, params, options) => doFetch(path + buildQuery(params), { ...options, method: 'GET' }),
  post: (path, body, options) => doFetch(path, { ...options, method: 'POST', body }),
  put: (path, body, options) => doFetch(path, { ...options, method: 'PUT', body }),
  /**
   * PATCH：局部更新（目前只有「消息标记已读」用它）。
   *
   * 为什么不直接用 PUT：PUT 语义是「整体替换」，而标记已读只改 is_read 一个字段。
   * 后端 TMessageController 也是按 PATCH 暴露的，两边保持一致。
   */
  patch: (path, body, options) => doFetch(path, { ...options, method: 'PATCH', body }),
  del: (path, options) => doFetch(path, { ...options, method: 'DELETE' }),
  upload: (path, file, options) => {
    const fd = new FormData()
    fd.append('file', file)
    return doFetch(path, { method: 'POST', body: fd, timeout: 60000, ...options })
  }
}

/**
 * 探测用：不抛异常，返回结构化结果，供「接口自检」页面展示。
 * 只用于 GET，不会改动后端数据。
 */
export async function probe(path) {
  try {
    const data = await doFetch(path, { method: 'GET', timeout: 15000 })
    const count = Array.isArray(data)
      ? `${data.length} 条`
      : data && typeof data === 'object' && Array.isArray(data.records)
        ? `${data.records.length}/${data.total} 条`
        : '成功'
    return { ok: true, code: 200, msg: count }
  } catch (e) {
    return { ok: false, code: e.code, msg: e.message }
  }
}
