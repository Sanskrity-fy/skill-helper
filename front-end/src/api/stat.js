import { http } from './request'

/**
 * 运营数据看板接口（skill-user 提供，路径挂在 /user/stat 下）。
 *
 * 为什么不是 /stat 前缀：网关只转发 /user /role /permission /service /order /pay /rag，
 * 新增 /stat 前缀要同时改网关路由、CORS 和鉴权白名单；而 /user/** 已经配好，
 * 统计的落库方本来就是 skill-user，挂在 /user 下语义也自洽。
 *
 * 权限（后端 @RequiresPermission 强制，前端只用来做菜单/按钮显隐）：
 *   stat:view   看板查询
 *   stat:manage 手动重算统计
 */
function toQuery(params) {
  const search = new URLSearchParams()
  Object.entries(params || {}).forEach(([k, v]) => {
    if (v !== undefined && v !== null && v !== '') search.append(k, v)
  })
  const text = search.toString()
  return text ? `?${text}` : ''
}

/** 看板大数字：三个域各自最新一天的累计值 + 当日新增 + 采集状态 */
export const getStatOverview = () => http.get('/user/stat/overview')

/**
 * 趋势数据。
 *
 * @param {object} params
 * @param {'USER'|'ORDER'|'SKILL'} params.source 统计来源
 * @param {'ALL'|'CATEGORY'} params.dimType      维度：全站 / 按类目
 * @param {number} [params.dimId]                查某个类目时传 category_id
 * @param {string} params.begin                  yyyy-MM-dd（含）
 * @param {string} params.end                    yyyy-MM-dd（含）
 */
export const getStatTrend = (params) => http.get('/user/stat/trend', params)

/**
 * 手动补采一段区间（最多 92 天，后端校验）。
 *
 * 注意后端 /user/stat/collect 用的是 @RequestParam 接参，
 * 所以参数必须拼在 query 上，不能放 body —— 放 body 会是 400。
 *
 * 超时单独放宽到 180s：一天要跑「用户域本地聚合 + 两次跨服务 Feign + 若干次 upsert」，
 * 补 90 天时连默认的 20s 都不够，会被前端自己的 AbortController 掐断。
 */
export const collectStat = (params) =>
  http.post(`/user/stat/collect${toQuery(params)}`, undefined, { timeout: 180000 })
