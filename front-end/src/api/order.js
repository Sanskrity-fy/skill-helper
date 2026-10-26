import { http } from './request'

/**
 * 订单。价格/卖家/地址一律由服务端查快照得出，前端不传金额、不传地址文本。
 *
 * 一单可以包含多个卖家的技能：服务端按卖家把明细拆成子单（subOrderNo = {orderNo}-S{n}），
 * 所以详情返回的 subOrders 才是渲染单位，items 只是平铺的兼容字段。
 */

/**
 * 下单：body = { items: [{ skillId, num }], addressId, remark? }，返回订单号
 *
 * addressId 必填 —— 只传 id，不传地址文本：
 * 服务端会按 (当前登录用户, addressId) 取权威数据做快照，
 * 让客户端提交地址文本等于让客户端自己写订单证据。
 */
export const createOrder = (data) => http.post('/order/create', data)

/** 我的订单分页（买家）：?pageNum&pageSize&status —— status 传枚举名，如 PAID */
export const pageOrders = (params) => http.get('/order/page', params)

/**
 * 我卖出的子单分页（卖家）：?pageNum&pageSize&fulfillStatus
 * 按子单聚合，一行 = 一个卖家在一张订单里的那一份。
 */
export const pageSoldSubOrders = (params) => http.get('/order/seller/page', params)

/** 订单详情：带子单、地址快照与状态流水（买家或该单任一卖家可看） */
export const getOrder = (orderNo) => http.get(`/order/${orderNo}`)

/** 买家确认完成（整单）：仅「已支付」可用，全部子单完成后父单变「交易完成」 */
export const finishOrder = (orderNo) => http.put(`/order/${orderNo}/finish`)

/** 买家确认完成（单个子单）：多卖家场景下按卖家逐个结单 */
export const finishSubOrder = (subOrderNo) => http.put(`/order/sub/${subOrderNo}/finish`)
