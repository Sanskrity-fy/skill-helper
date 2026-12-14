import { http } from './request'

/**
 * 注册（网关白名单，无需 token）：
 * body = RegisterDto { password, phone, email, phoneCode, emailCode }
 * 账号由系统随机分配（类似 QQ 号），页面不填也不回显；
 * 不接受 roleId：自助注册统一落成客户，卖家身份由管理端分配。
 * 注册成功后后端会在同一事务里写 t_user + t_user_role。
 */
export const register = (data) => http.post('/user/register', data)

/**
 * 可选角色（网关白名单，无需 token）：
 * 返回 TRoleVo[]，只含 customer / provider —— 管理员角色由管理端分配。
 * 注册页已不再让用户选身份，这里现在是管理端「新增用户」角色下拉的降级数据。
 */
export const listRegisterRoles = () => http.get('/user/roles/options')

/**
 * 密码登录（网关白名单）：账号 + 密码 + 图形验证码。
 * 只认账号（系统分配的数字号）；手机号/邮箱走 loginByCode。
 * 返回 LoginVo { userId, username, phone, avatar, token, roles, roleIds, permissions }
 */
export const login = (data) => http.post('/user/login', data)

/**
 * 验证码登录（网关白名单）：手机号或邮箱 + 验证码，不需要密码。
 * 给记不住系统分配账号的用户用。
 */
export const loginByCode = (data) => http.post('/user/login/code', data)

/**
 * 图形验证码（网关白名单，登录前就要取）。
 * 返回 { captchaId, image(data:image/png;base64,...), expireSeconds }。
 *
 * 一次验证码只能用一次（服务端校验即删），所以登录失败后必须重新拉一张，
 * 否则用户会陷入「明明输对了还是错」的状态。
 */
export const getCaptcha = () => http.get('/user/captcha')

/**
 * 发送手机号 / 邮箱验证码（网关白名单，注册与找回密码共用）。
 * body = { scene: 'register'|'reset'|'login', channel: 'phone'|'email', target, username? }
 *   - scene=reset 时必须带 username：服务端要先确认「这个联系方式属于这个账号」
 *     才允许往它发码，否则本接口就成了给任意邮箱发垃圾验证码的发射器。
 *   - scene=login 只给已注册的手机号/邮箱发码。
 * 返回 = { channel, targetMasked, cooldownSeconds, expireSeconds, notice, debugCode? }
 *   - debugCode 只在本地开发（verify-code.echo-code=true）时才有值，
 *     这是短信通道没有资质时的降级方案：验证码直接显示在页面上供演示。
 */
export const sendVerifyCode = (data) =>
  // 这个接口是同步发邮件的，SMTP 慢的时候会明显超过全局 20 秒默认值，
  // 所以单独放宽到 60 秒：宁可多等，也不要前端先 abort、后端却已经发信成功。
  // 不改全局默认值，其它接口仍然保持 20 秒快速失败。
  http.post('/user/verify-code', data, { timeout: 60000 })

/**
 * 密码找回第一步：账号 + 绑定的手机号/邮箱 + 该联系方式收到的验证码 → 一次性重置凭证。
 * body = { username, contact, verifyCode }
 *
 * 早期版本这里用的是图形验证码；现在换成真实发往手机号/邮箱的验证码，
 * 因为「能收到发往该联系方式的码」才是真正证明身份，图形验证码做不到这一点。
 */
export const forgetVerify = (data) => http.post('/user/password/forget/verify', data)

/** 密码找回第二步：凭重置凭证设置新密码。body = { resetToken, newPassword } */
export const forgetReset = (data) => http.post('/user/password/forget/reset', data)

/** 当前登录用户信息（需登录，不需要额外权限）：返回 TUser（不含 password / 不含已删除的 userType） */
export const getMe = () => http.get('/user/me')

/**
 * 维护个人资料（需登录）：body = { realName, nickname, phone, email }
 * 字段语义：不传（undefined）= 不修改；传 ''（空串）= 清空。
 * 手机号/邮箱会做全局唯一校验，且不能同时为空。
 */
export const updateProfile = (data) => http.put('/user/me', data)

/** 上传头像（需登录）：form-data key=file，返回 url 字符串 */
export const uploadAvatar = (file) => http.upload('/user/uploadAvatar', file)

/**
 * 修改当前登录用户的密码（需登录，不需要额外权限）。
 * body = { oldPassword, newPassword }
 *
 * 身份取自 token，接口不接收 userId —— 客户端连「改谁」都表达不出来。
 * 后端必须校验原密码，防止拿到有效 token 就能把机主锁在门外。
 */
export const changePassword = (data) => http.put('/user/me/password', data)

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
