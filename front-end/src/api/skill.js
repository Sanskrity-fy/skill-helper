import { http } from './request'

/**
 * 技能接口。
 *
 * 卖家侧：整类要求 skill:publish 权限，且 Service 层还会显式校验 provider 角色，
 * 所以客户角色访问这些接口一定 403 —— 前端菜单也随之只对 provider 显示。
 *
 * 管理端审核侧：/audit 与 /audit/page 上是 skill:audit（方法级注解覆盖类级），
 * 管理员不需要是卖家也能审核。
 */

/** 我的技能分页：?pageNum&pageSize&categoryId&status&keyword */
export const pageSkills = (params) => http.get('/service/skill/page', params)

export const getSkill = (id) => http.get(`/service/skill/${id}`)

/** 发布技能：body = { categoryId, skillTitle, skillDesc, price, coverImg }，status 由后端固定 0 */
export const addSkill = (data) => http.post('/service/skill/add', data)

/**
 * 修改技能：body = { id, categoryId, skillTitle, skillDesc, price, coverImg, status }（部分更新）
 *
 * status 受状态机限制：卖家只能「1 上架 → 2 下架」「2 下架 → 0 重新提交审核」，
 * 直接传 1 会被后端拒绝（上架必须由管理端审核）。
 */
export const updateSkill = (data) => http.put('/service/skill/update', data)

export const deleteSkill = (id) => http.del(`/service/skill/${id}`)

/** 恢复自己已删除的技能（PUT：这个接口会改数据，不是 GET） */
export const recoverSkill = (id) => http.put(`/service/skill/recover/${id}`)

/** 上传封面（先传图拿 url，再填到 add/update 的 coverImg） */
export const uploadCover = (file) => http.upload('/service/skill/uploadCover', file)

/* ==================== 管理端：审核（skill:audit） ==================== */

/** 待审核/全部技能分页（跨用户）：?pageNum&pageSize&categoryId&status&keyword */
export const pageAuditSkills = (params) => http.get('/service/skill/audit/page', params)

/** 审核技能：body = { id, status }，status 1 通过(上架) / 2 驳回(下架) */
export const auditSkill = (data) => http.put('/service/skill/audit', data)

/* ==================== 客户端：技能市场 ==================== */

/**
 * 技能市场分页（客户浏览，只返回已上架技能，需要登录）：
 * ?pageNum&pageSize&categoryId&keyword&sort
 * sort: priceAsc 价格升序 / priceDesc 价格降序 / 不传=最新在前
 *
 * 每行带卖家手机号与默认地址（skill-service 内部 Feign 调 skill-user 补的）。
 */
export const pageMarketSkills = (params) => http.get('/service/skill/market/page', params)
