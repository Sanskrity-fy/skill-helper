import { http } from './request'

/**
 * 类目接口。服务内路径带 /service 前缀（网关 Path=/service/** 且不剥前缀）。
 */

/** 启用中的类目列表（不加权限，登录/未登录都能读；发布技能选类目用） */
export const listEnabledCategories = () => http.get('/service/category/list')

/** 类目分页（需要 skill:category:manage） */
export const pageCategories = (params) => http.get('/service/category/page', params)

/** 类目详情（需要 skill:category:manage） */
export const getCategory = (id) => http.get(`/service/category/${id}`)

/** 新增类目：body = { categoryName, parentId, sort, status } */
export const addCategory = (data) => http.post('/service/category/add', data)

/** 修改类目：body = { id, categoryName, parentId, sort, status }（部分更新） */
export const updateCategory = (data) => http.put('/service/category/update', data)

export const deleteCategory = (id) => http.del(`/service/category/${id}`)

/** 恢复已删除类目（PUT：这个接口会改数据，不是 GET） */
export const recoverCategory = (id) => http.put(`/service/category/recover/${id}`)
