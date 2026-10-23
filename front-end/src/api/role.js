import { http } from './request'

/* ===== 全部需要 role:manage 权限 ===== */

/** 角色分页：返回 PageVo<TRoleVo> { records, total, pageNum, pageSize } */
export const pageRoles = (pageNum, pageSize) => http.get('/role/page', { pageNum, pageSize })

export const getRole = (id) => http.get(`/role/${id}`)

/** 新增角色：body = { roleName, roleCode, description } */
export const addRole = (data) => http.post('/role/add', data)

/** 修改角色：body = { id, roleName, roleCode, description }（后端为全字段覆盖） */
export const updateRole = (data) => http.put('/role/update', data)

export const deleteRole = (id) => http.del(`/role/${id}`)

/** 恢复已删除角色（PUT：这个接口会改数据，不是 GET） */
export const recoverRole = (id) => http.put(`/role/recover/${id}`)

/** 角色已绑定的权限 id 列表 */
export const getRolePermissions = (roleId) => http.get(`/role/${roleId}/permissions`)

/** 覆盖式绑定角色权限：body = [permId] */
export const bindRolePermissions = (roleId, permIds) => http.put(`/role/${roleId}/permissions`, permIds)

/* ===== 权限字典：需要 role:manage ===== */

/** 全部权限列表（给角色勾选权限用） */
export const listPermissions = () => http.get('/permission/list')
