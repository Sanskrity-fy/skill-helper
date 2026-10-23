import { http } from './request'

/**
 * 注册（网关白名单，无需 token）：
 * body = RegisterDto { username, password, phone, roleId }
 * 注册成功后后端会在同一事务里写 t_user + t_user_role。
 */
export const register = (data) => http.post('/user/register', data)

/**
 * 注册页可选角色（网关白名单，无需 token）：
 * 返回 TRoleVo[]，只含 customer / provider —— 管理员角色由管理端分配。
 */
export const listRegisterRoles = () => http.get('/user/roles/options')

/** 登录（网关白名单）：返回 LoginVo { userId, username, phone, avatar, token, roles, roleIds, permissions } */
export const login = (data) => http.post('/user/login', data)

/** 当前登录用户信息（需登录，不需要额外权限）：返回 TUser（不含 password / 不含已删除的 userType） */
export const getMe = () => http.get('/user/me')

/** 上传头像（需登录）：form-data key=file，返回 url 字符串 */
export const uploadAvatar = (file) => http.upload('/user/uploadAvatar', file)

/* ===== 以下均为管理端接口，需要 user:manage ===== */

/**
 * 用户分页（管理端，需要 user:manage）：?pageNum&pageSize&phone&roleId
 * 返回 PageVo<TUserAdminVo>：records / total / pageNum / pageSize，records 里带 roles、roleIds。
 *
 * 注意：原来的 GET /user/list（返回整个 List）已去掉，统一改为分页。
 */
export const pageUsers = (params) => http.get('/user/page', params)

export const getUser = (id) => http.get(`/user/${id}`)

/** 新增用户：body = RegisterDto（管理端可绑任意角色，含管理员） */
export const addUser = (data) => http.post('/user', data)

/** 修改用户：body = TUser（password 会被后端忽略） */
export const updateUser = (data) => http.put('/user', data)

export const deleteUser = (id) => http.del(`/user/${id}`)

/** 查用户已绑定的角色 id 列表 */
export const getUserRoles = (userId) => http.get(`/user/${userId}/roles`)

/** 覆盖式绑定用户角色：body = [roleId] */
export const bindUserRoles = (userId, roleIds) => http.put(`/user/${userId}/roles`, roleIds)
