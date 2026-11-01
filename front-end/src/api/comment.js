import { http } from './request'

/**
 * 订单评价。
 *
 * 两条安全边界由后端保证，前端只需照着用：
 *
 * 1. **请求体里没有 skillId / orderNo 之外的凭据**。
 *    skillId 由订单服务按 (orderNo, sellerUserId) 查出后带给评价服务，
 *    前端传什么都会被忽略 —— 否则可以把评价挂到没买过的技能上刷分。
 *
 * 2. **匿名由服务端替换昵称**。
 *    isAnonymous=1 时后端返回的 fromUserNickname 已经是「匿名用户」，
 *    前端不需要、也不应该拿到真名再自己藏起来（那样 F12 一看就穿了）。
 */

/**
 * 提交评价。
 * body = { orderNo, sellerUserId, score, commentContent?, isAnonymous? }
 *
 * 一单多卖家时，同一个订单里每个服务商各评一次：
 * 唯一键是后端库里的 (order_id, seller_user_id)，
 * 所以这里必须传清楚「评的是哪个服务商」。
 */
export const submitComment = (data) => http.post('/service/comment/submit', data)

/** 技能详情页的评价列表（只含展示中的评价）；score 可选，只看某个星级 */
export const pageSkillComments = (skillId, params) =>
  http.get(`/service/comment/skill/${skillId}`, params)

/** 技能评分统计：平均分 + 条数 + 五星分布 + 好评率 */
export const getSkillCommentStat = (skillId) => http.get(`/service/comment/skill/${skillId}/stat`)

/** 某个服务商收到的评价（服务商本人看时，未回复的会带 canReply=true） */
export const pageSellerComments = (sellerUserId, params) =>
  http.get(`/service/comment/seller/${sellerUserId}`, params)

/**
 * 服务商维度统计：综合评分 / 评价条数 / 累计订单 / 完成率 / 累计收益 / 在售技能数。
 *
 * 数据源是 t_seller_stat（由评价提交/屏蔽在同一事务里维护），
 * 所以和技能详情页显示的评分是同一个数 —— 不要在前端拿当前页评价的平均分凑。
 */
export const getSellerStat = (sellerUserId) => http.get(`/service/comment/seller/${sellerUserId}/stat`)

/** 我写过的评价（含被屏蔽的，带屏蔽理由） */
export const pageMyComments = (params) => http.get('/service/comment/my', params)

/** 服务商回复评价（一条只能回一次，当事人校验在后端） */
export const replyComment = (data) => http.post('/service/comment/reply', data)

/* ==================== 管理端（comment:manage） ==================== */

/**
 * 管理端评价列表：能看到所有状态，包括被屏蔽的原文与屏蔽理由。
 * params: { status?, skillId?, sellerUserId?, orderNo?, keyword?, pageNum, pageSize }
 */
export const pageAdminComments = (params) => http.get('/service/comment/admin/page', params)

/**
 * 屏蔽 / 恢复评价。
 *
 * body = { commentId, hidden: true|false, hideReason? }
 * 屏蔽时 hideReason 必填（后端校验）。
 *
 * 【注意：没有「删除评价」的接口，这是刻意的】
 * 需求要求「删除须填写理由并保留原始记录」，所以只提供屏蔽：
 * status 改成 2，原文完整保留在库里，管理员随时能翻出来核查。
 */
export const hideComment = (data) => http.put('/service/comment/admin/hide', data)
