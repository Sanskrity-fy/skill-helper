import { http } from './request'

/**
 * 订单（买家端）。价格/卖家一律由服务端查技能快照得出，前端不传金额。
 */

/** 下单：body = { items: [{ skillId, num }], remark? }，返回订单号 */
export const createOrder = (data) => http.post('/order/create', data)

/** 我的订单分页：?pageNum&pageSize&status（status 见 ORDER_STATUS_MAP） */
export const pageOrders = (params) => http.get('/order/page', params)

/** 订单详情：带明细与状态流水（买家或该单卖家可看） */
export const getOrder = (orderNo) => http.get(`/order/${orderNo}`)

/** 买家确认完成：仅「已支付」可用，成功后变「交易完成」 */
export const finishOrder = (orderNo) => http.put(`/order/${orderNo}/finish`)
