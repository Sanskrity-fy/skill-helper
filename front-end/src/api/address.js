import { http } from './request'

/**
 * 收货地址（登录即可，不需要权限码）。
 * 归属一律由后端从 token 里取，前端不传 userId —— 传了也会被忽略。
 */

/** 我的地址列表：默认地址排第一，其余按更新时间倒序 */
export const listAddresses = () => http.get('/user/address/list')

/** 我的某条地址 */
export const getAddress = (id) => http.get(`/user/address/${id}`)

/** 新增：body = { contactName, contactPhone, province, city, district, detailAddress, isDefault? } */
export const addAddress = (data) => http.post('/user/address/add', data)

/** 修改（部分更新）：body = { id, ... } */
export const updateAddress = (data) => http.put('/user/address/update', data)

/** 逻辑删除 */
export const deleteAddress = (id) => http.del(`/user/address/${id}`)

/** 设为默认（同一账号其它地址的默认标记会被清掉） */
export const setDefaultAddress = (id) => http.put(`/user/address/${id}/default`)
