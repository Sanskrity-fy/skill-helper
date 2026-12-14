import { defineStore } from 'pinia'
import * as userApi from '../api/user'
import { USER_KEY, TOKEN_KEY } from '../api/request'

function readCachedUser() {
  try {
    const raw = localStorage.getItem(USER_KEY)
    return raw ? JSON.parse(raw) : null
  } catch {
    return null
  }
}

/**
 * 登录态。
 *
 * 线上真实的后端结构是：token 里只有 userId/username，roles/permissions 是登录响应
 * 当场查库带回来的，只用于前端做菜单/按钮显隐 —— 服务端鉴权完全不依赖它。
 * 所以这里刻意不做「把 token 解出来自己算权限」这种事，权限码只认后端给的。
 *
 * 身份只剩 roles 一个来源（原来的 userType 已从数据库和实体里删掉）。
 */
export const useAuthStore = defineStore('auth', {
  state: () => ({
    token: localStorage.getItem(TOKEN_KEY) || '',
    user: readCachedUser()
  }),

  getters: {
    isLogin: (s) => Boolean(s.token),
    roles: (s) => s.user?.roles ?? [],
    roleIds: (s) => s.user?.roleIds ?? [],
    permissions: (s) => s.user?.permissions ?? [],
    isAdmin: (s) => (s.user?.roles ?? []).includes('admin'),
    isProvider: (s) => (s.user?.roles ?? []).includes('provider'),
    isCustomer: (s) => (s.user?.roles ?? []).includes('customer'),
    /*
     * 展示名优先用昵称，拿不到才退回账号。
     *
     * 分工：username 是登录凭据（不可改、唯一），nickname 是展示名（可改、允许重名）。
     * 注册时会自动分配默认昵称（后端 NicknameGenerator），所以正常情况下这里
     * 显示的是「靠谱的鲸鱼527」这类名字，而不是一串邮箱/数字账号。
     */
    displayName: (s) => s.user?.nickname || s.user?.username || '未登录'
  },

  actions: {
    /** 权限码判定：前端只用来显隐，真正的拦截在后端 @RequiresPermission */
    has(permission) {
      if (!permission) return true
      return this.permissions.includes(permission)
    },

    hasAny(permissions = []) {
      if (!permissions.length) return true
      return permissions.some((p) => this.permissions.includes(p))
    },

    hasRole(roleCode) {
      return this.roles.includes(roleCode)
    },

    async login(form) {
      const vo = await userApi.login(form)
      this.setSession(vo)
      return vo
    },

    /** 验证码登录（手机号/邮箱 + 验证码），会话处理与密码登录一致 */
    async loginByCode(form) {
      const vo = await userApi.loginByCode(form)
      this.setSession(vo)
      return vo
    },

    setSession(vo) {
      this.token = vo.token || ''
      localStorage.setItem(TOKEN_KEY, this.token)
      this.user = {
        userId: vo.userId,
        username: vo.username,
        // 昵称必须在登录时一起存下来：displayName 优先用它，
        // 否则右上角与聊天气泡只能显示 username（很多人是邮箱/数字前缀）
        nickname: vo.nickname,
        phone: vo.phone,
        avatar: vo.avatar,
        roles: vo.roles ?? [],
        roleIds: vo.roleIds ?? [],
        permissions: vo.permissions ?? []
      }
      this.persist()
    },

    persist() {
      if (this.user) localStorage.setItem(USER_KEY, JSON.stringify(this.user))
      else localStorage.removeItem(USER_KEY)
    },

    /**
     * 用 /user/me 校准本地缓存（例如管理员在后台改了你的角色，重新登录前
     * roles/permissions 仍是旧值，这里至少能把资料部分刷新掉）。
     */
    async refreshProfile() {
      const me = await userApi.getMe()
      if (!me) return null
      this.user = {
        ...(this.user || {}),
        userId: me.id,
        username: me.username,
        phone: me.phone,
        avatar: me.avatar
      }
      this.persist()
      return me
    },

    updateAvatar(url) {
      if (!this.user) return
      this.user.avatar = url
      this.persist()
    },

    logout() {
      this.token = ''
      this.user = null
      localStorage.removeItem(TOKEN_KEY)
      localStorage.removeItem(USER_KEY)
    }
  }
})
