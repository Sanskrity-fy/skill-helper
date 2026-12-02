import { http } from './request'

/**
 * 系统公告接口。
 *
 * 分两组：
 *   用户端 —— 已登录即可调，服务端按「当前用户的角色」过滤可见范围，并带本人已读状态；
 *   管理端 —— 需要 notice:manage 权限。
 */

/* ==================== 用户端 ==================== */

/**
 * 未读且允许弹窗的公告（登录后弹窗用）。
 * 返回空数组表示「没有新公告」，前端就不要弹了 ——
 * 同一条公告只会弹一次，因为弹窗关闭时会调 markRead 记录已读。
 */
export const getUnreadNotices = (limit = 5) => http.get('/user/notice/unread', { limit })

/** 未读数量（右上角「公告」按钮的小红点） */
export const getNoticeUnreadCount = () => http.get('/user/notice/unread/count')

/**
 * 标记已读。
 * @param {number[]|null} ids 传数组=只标记这几条；传 null=当前所有未读全部标记
 *                            （弹窗「我知道了」用的就是后者，不必先查有哪些未读）
 */
export const markNoticesRead = (ids) => http.post('/user/notice/read', ids || undefined)

/** 我的历史公告（已发布、我有权限看的），带日期与已读状态 */
export const pageMyNotices = (params) => http.get('/user/notice/page', params)

/* ==================== 管理端（notice:manage） ==================== */

/** 管理端列表：含草稿与已下线，可按 keyword / status 过滤 */
export const pageAdminNotices = (params) => http.get('/user/notice/admin/page', params)

/** 新增或编辑：status 传 0 存草稿 / 1 立即发布 */
export const saveNotice = (data) => http.post('/user/notice/admin/save', data)

/** 发布（草稿 → 已发布） */
export const publishNotice = (id) => http.put(`/user/notice/admin/${id}/publish`)

/** 下线（已发布 → 已下线）：用户端不再可见，但记录保留 */
export const offlineNotice = (id) => http.put(`/user/notice/admin/${id}/offline`)

/** 逻辑删除 */
export const deleteNotice = (id) => http.del(`/user/notice/admin/${id}`)
