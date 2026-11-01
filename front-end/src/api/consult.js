import { BASE_URL, getToken, http } from './request'

/**
 * 站内咨询。
 *
 * 【实时通道与消息可靠性是分开的两件事】
 * - 实时：/service/consult/sse（见 utils/live.js），只是「让对方更快看到」；
 * - 可靠：消息先落库，客户端连上/重连后一律用 pull(afterId) 补齐。
 *
 * 所以 SSE 整条链路坏掉时，把这里的轮询间隔调成 3~5 秒，功能一点不少，
 * 只是慢几秒 —— 这也是为什么先做 HTTP 再加 SSE，而不是一上来就 WebSocket。
 */

/** 打开（或创建）会话；一对用户只会有一个会话，重复调用返回同一个 id */
export const openSession = (data) => http.post('/service/consult/open', data)

/** 发送消息。clientMsgId 强烈建议传：网络重发不会产生两条一样的消息 */
export const sendMessage = (data) => http.post('/service/consult/send', data)

/** 我的会话列表（带对方昵称头像、最后一条消息、我的未读数、我的角色） */
export const pageSessions = (params) => http.get('/service/consult/session/page', params)

/**
 * 拉增量：id 大于 afterId 的消息（时间正序）。
 *
 * 两个场景共用：首次进入会话（afterId=0）、SSE 断线重连后补齐。
 */
export const pullMessages = (params) => http.get('/service/consult/pull', params)

/**
 * 往上翻历史：id 小于 beforeId 的最近 N 条（时间正序）。
 * beforeId 不传等价于「最新的一页」。
 *
 * 用游标而不是 offset：新消息进来会让 offset 翻页出现重复。
 */
export const historyMessages = (params) => http.get('/service/consult/history', params)

/** 标记会话已读（同时清消息表未读 + 会话表未读计数，缺一都会导致红点/状态不一致） */
export const markSessionRead = (sessionId) => http.post(`/service/consult/read/${sessionId}`)

/** 我的咨询未读总数（导航红点的一部分） */
export const getConsultUnreadTotal = () => http.get('/service/consult/unread/total')

/**
 * 构造 SSE 地址。
 *
 * 【token 必须放 query】
 * 浏览器的 EventSource 构造函数**不支持自定义请求头**，没法带 Authorization。
 * 所以网关对 /service/consult/sse 这一条路径开启了「query 取 token」的兜底
 * （见 AuthGlobalFilter 的 auth.query-token-paths）。
 *
 * 注意 BASE_URL 在开发环境是 '/api'，Vite 的 dev proxy 会把前缀剥掉再转给网关，
 * 所以这里拼出来的相对地址在开发/生产两种模式下都能用。
 */
export function buildSseUrl() {
  const token = getToken()
  return `${BASE_URL}/service/consult/sse?token=${encodeURIComponent(token)}`
}
