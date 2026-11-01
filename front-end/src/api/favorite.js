import { http } from './request'

/**
 * 技能收藏。
 *
 * 后端的设计约束（决定了这里为什么这么写）：
 *
 * 1. 收藏 / 取消都是**幂等**接口，不是 toggle。
 *    toggle 在并发/重试下很危险：网络重试会把「收藏」变成「取消」。
 *    所以前端也严格分开 add / remove，重发多少次结果都一样。
 *
 * 2. 列表页必须用 batchStatus 一次查完，不能对每张卡片调一次 status。
 *    一页 12 个技能 → 12 次请求，这是典型的 N+1。
 */

/** 收藏（幂等） */
export const addFavorite = (skillId) => http.post(`/service/favorite/${skillId}`)

/** 取消收藏（幂等） */
export const removeFavorite = (skillId) => http.del(`/service/favorite/${skillId}`)

/** 单个技能是否已收藏（详情页用） */
export const getFavoriteStatus = (skillId) => http.get(`/service/favorite/status/${skillId}`)

/**
 * 批量查收藏状态：返回「我收藏过的 skillId 数组」（不是 Map）。
 *
 * 路径是 /batch-status 而不是 /status/batch —— 后者会和 /status/{skillId}
 * 撞在同一个前缀上，能路由但很脆（详见后端 TSkillFavoriteController 的注释）。
 */
export const batchFavoriteStatus = (skillIds) =>
  http.get('/service/favorite/batch-status', { skillIds: (skillIds || []).join(',') })

/**
 * 我的收藏分页。
 *
 * 失效的收藏（技能下架/删除）不会消失，而是带 invalid=true + invalidReason 返回，
 * 前端灰显并给出原因 —— 用 INNER JOIN 的话这些项会凭空消失，total 还会对不上。
 */
export const pageFavorites = (params) => http.get('/service/favorite/page', params)
