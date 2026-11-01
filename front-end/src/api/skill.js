import { http } from './request'
import { createOrder } from './order'
import { addFavorite, removeFavorite } from './favorite'

/**
 * 技能相关接口。
 *
 * 卖家侧：整类要求 skill:publish 权限，且 Service 层还会显式校验 provider 角色，
 * 所以客户角色访问这些接口一定 403 —— 前端菜单也随之只对 provider 显示。
 *
 * 管理端审核侧：/audit、/audit/page、/audit/trail 上是 skill:audit（方法级注解覆盖类级），
 * 管理员不需要是卖家也能审核。
 *
 * 客户端市场：不要求权限码，但要求登录（后端 currentUserId() 拿不到身份就抛 1006）。
 */

/* ==================== 卖家侧 ==================== */

/** 我的技能分页：?pageNum&pageSize&categoryId&status&keyword */
export const pageSkills = (params) => http.get('/service/skill/page', params)

export const getSkill = (id) => http.get(`/service/skill/${id}`)

/**
 * 发布技能。
 * body = { categoryId, skillTitle, skillDesc, deliverContent, deliverStandard,
 *          deliverCycle, price, coverImg }
 * status 由后端固定为 0（待审核），前端传了也会被忽略。
 */
export const addSkill = (data) => http.post('/service/skill/add', data)

/**
 * 修改技能（部分更新）。
 * body = { id, categoryId?, skillTitle?, skillDesc?, deliverContent?,
 *          deliverStandard?, deliverCycle?, price?, coverImg?, status? }
 *
 * status 受状态机限制，卖家只能做三种迁移：
 *   1 上架   -> 2 已下架
 *   2 已下架 -> 0 重新提交审核
 *   3 驳回   -> 0 改完重提（同时会清空 rejectReason）
 * 直接传 1 会被后端拒绝：上架只能由管理端 skill:audit 产生。
 */
export const updateSkill = (data) => http.put('/service/skill/update', data)

export const deleteSkill = (id) => http.del(`/service/skill/${id}`)

/** 恢复自己已删除的技能（PUT：这个接口会改数据，不是 GET） */
export const recoverSkill = (id) => http.put(`/service/skill/recover/${id}`)

/** 上传封面（先传图拿 url，再填到 add/update 的 coverImg） */
export const uploadCover = (file) => http.upload('/service/skill/uploadCover', file)

/* ==================== 管理端：审核（skill:audit） ==================== */

/**
 * 待审核/全部技能分页（跨用户）。
 * params: { pageNum, pageSize, categoryId?, status?, keyword? }
 * status 可传 0/1/2/3 —— 需求要求「可按状态查询已上架、已下架、驳回的记录」。
 */
export const pageAuditSkills = (params) => http.get('/service/skill/audit/page', params)

/**
 * 审核技能。
 * body = { id, status, rejectReason? }
 *   status = 1  通过（上架）
 *   status = 3  驳回      —— rejectReason 必填
 *   status = 2  强制下架  —— rejectReason 必填
 *
 * 通过时后端会把 reject_reason 清空，避免出现「已上架却还挂着上次驳回理由」。
 */
export const auditSkill = (data) => http.put('/service/skill/audit', data)

/**
 * 某个技能的审核流水（时间正序），用于「审核过程可追溯」。
 *
 * 只看 t_skill_info.status 只能知道「现在怎样」，
 * 一旦技能被驳回后又改好重提、再次通过，中间那次驳回就彻底消失了 ——
 * 流水表就是为了把这条链路留住。
 */
export const getAuditTrail = (skillId) => http.get(`/service/skill/audit/trail/${skillId}`)

/* ==================== 客户端：技能市场 ==================== */

/**
 * 技能市场分页（客户浏览，只返回上架且类目启用的技能）：
 * ?pageNum&pageSize&categoryId&keyword&sort
 * sort: priceAsc / priceDesc / salesDesc / ratingDesc / 不传=最新在前
 *
 * 关键词同时匹配标题与服务描述。
 * 每行带卖家昵称、**已脱敏**的手机号与默认地址（脱敏在服务端做，出网前就是掩码）。
 */
export const pageMarketSkills = (params) => http.get('/service/skill/market/page', params)

/**
 * 技能详情（客户视角）。
 * 返回交付三要素、成交笔数、评分、服务商信息（手机号已脱敏）、
 * 当前用户是否已收藏、服务商在售技能数与完成率。
 */
export const getMarketDetail = (id) => http.get(`/service/skill/market/${id}`)

/** 服务商主页：TA 的全部在售技能（口径与市场列表完全一致） */
export const pageSellerSkills = (sellerUserId, params) =>
  http.get(`/service/skill/market/seller/${sellerUserId}`, params)

/* ==================== 复合动作 ==================== */

/**
 * 一键下单（技能详情页/市场页共用）。
 *
 * 单独抽出来是因为「下单」在页面上只是一个按钮，但它同时会：
 * 1. 调 /order/create 拿订单号（价格/卖家/地址全部由服务端查证，前端不传金额）；
 * 2. 失败时抛出 ApiError 给调用方 toast。
 *
 * 地址只传 addressId —— 让客户端传地址文本等于让客户端自己写订单证据。
 */
export async function placeOrder({ skillId, num, addressId, remark }) {
  return createOrder({
    items: [{ skillId, num }],
    addressId,
    remark: remark || null
  })
}

/**
 * 切换收藏状态（详情页爱心）。
 *
 * 后端 add / remove 都是幂等的，所以这里不需要「先查再改」，
 * 直接按目标状态调用即可；返回值为切换后的真实状态。
 */
export async function toggleFavorite(skillId, nextFavorited) {
  if (nextFavorited) {
    await addFavorite(skillId)
  } else {
    await removeFavorite(skillId)
  }
  return nextFavorited
}
