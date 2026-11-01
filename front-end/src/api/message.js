import { http } from './request'

/**
 * 站内消息。
 *
 * 消息统一由 skill-user 落库（t_message 在 user_db），所以这套接口走 /user 前缀，
 * 网关早就配好了路由 —— 不用为了消息再改一次网关。
 *
 * 导航红点总数 = 这里的未读数 + 咨询未读数（/service/consult/unread/total）。
 * 故意不合并成一个数：两者跳转目标不同（消息跳订单/技能，咨询跳会话）。
 */

/** 我的消息分页：?msgType&onlyUnread&pageNum&pageSize */
export const pageMessages = (params) => http.get('/user/message/page', params)

/** 未读总数 */
export const getMessageUnreadCount = () => http.get('/user/message/unread/count')

/** 单条标记已读（幂等：已读的再标一次静默成功） */
export const markMessageRead = (id) => http.patch(`/user/message/${id}/read`)

/** 全部标记已读 */
export const markAllMessagesRead = () => http.put('/user/message/read-all')

/** 删除单条（逻辑删除） */
export const deleteMessage = (id) => http.del(`/user/message/${id}`)
