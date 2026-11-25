<template>
  <div class="shell">
    <aside class="sidebar">
      <div class="brand">
        <span class="brand__mark">SH</span>
        <div class="brand__text">
          <strong>skill-helper</strong>
          <small>技能交易平台</small>
        </div>
      </div>

      <nav class="nav">
        <RouterLink
          v-for="item in visibleNav"
          :key="item.key"
          :to="item.to"
          class="nav__item"
          :class="{ 'nav__item--active': isActive(item) }"
        >
          <span class="nav__icon">{{ item.icon }}</span>
          <span>{{ item.title }}</span>
          <span v-if="badgeOf(item.key)" class="nav__badge">
            {{ badgeOf(item.key) > 99 ? '99+' : badgeOf(item.key) }}
          </span>
        </RouterLink>
      </nav>
    </aside>

    <div class="main">
      <header class="topbar">
        <div class="topbar__left">
          <h1 class="topbar__title">{{ pageTitle }}</h1>
          <span v-if="auth.isCustomer" class="tag tag--info">客户</span>
          <span v-if="auth.isProvider" class="tag tag--info">卖家</span>
          <span v-if="auth.isAdmin" class="tag tag--danger">管理员</span>
        </div>
        <div class="topbar__right">
          <!--
            头像下拉菜单：修改密码 / 退出登录 都收在这里。

            为什么不再放侧边栏底部：菜单项涨到十几项之后，侧边栏固定 100vh 放不下，
            「退出登录」会被挤到可视区域外面，看起来像按钮消失了。
            收到头像菜单里既不会随菜单变长而跑掉，也是后台系统更常见的交互。
          -->
          <div ref="userMenuRef" class="usermenu">
            <button
              class="userchip"
              type="button"
              :aria-expanded="menuOpen ? 'true' : 'false'"
              aria-haspopup="menu"
              @click="menuOpen = !menuOpen"
            >
              <img
                v-if="auth.user?.avatar"
                :src="auth.user.avatar"
                class="userchip__avatar"
                alt="avatar"
              />
              <span v-else class="userchip__avatar userchip__avatar--text">
                {{ avatarLetter(auth.user?.username) }}
              </span>
              <span class="userchip__meta">
                <b>{{ auth.displayName }}</b>
                <small>{{ roleSummary }}</small>
              </span>
              <span class="usermenu__caret" :class="{ 'usermenu__caret--open': menuOpen }">▾</span>
            </button>

            <transition name="usermenu-fade">
              <div v-if="menuOpen" class="usermenu__panel" role="menu">
                <div class="usermenu__who">
                  <b>{{ auth.displayName }}</b>
                  <small>{{ roleSummary }}</small>
                </div>
                <RouterLink to="/dashboard" class="usermenu__item" @click="menuOpen = false">
                  <span class="usermenu__icon">🏠</span>工作台
                </RouterLink>
                <button class="usermenu__item" type="button" @click="openProfileModal">
                  <span class="usermenu__icon">👤</span>编辑资料
                </button>
                <button class="usermenu__item" type="button" @click="openPwdModal">
                  <span class="usermenu__icon">🔑</span>修改密码
                </button>
                <div class="usermenu__sep"></div>
                <button
                  class="usermenu__item usermenu__item--danger"
                  type="button"
                  @click="onLogout"
                >
                  <span class="usermenu__icon">↩</span>退出登录
                </button>
              </div>
            </transition>
          </div>
        </div>
      </header>

      <main class="content">
        <RouterView />
      </main>
    </div>

    <!-- 编辑资料 -->
    <AppModal v-model="profileVisible" title="编辑资料" width="460px">
      <p class="field__hint" style="margin-top: 0">
        账号（{{ auth.user?.username }}）是登录凭据，不在此处修改。
        手机号与邮箱<strong>至少保留一个</strong>，否则将无法找回密码。
      </p>
      <div class="field">
        <label class="field__label">昵称</label>
        <input v-model.trim="profileForm.nickname" class="input" maxlength="50" placeholder="评价、咨询里展示的名字" />
      </div>
      <div class="field">
        <label class="field__label">真实姓名</label>
        <input v-model.trim="profileForm.realName" class="input" maxlength="30" placeholder="选填" />
      </div>
      <div class="field">
        <label class="field__label">手机号</label>
        <input v-model.trim="profileForm.phone" class="input" maxlength="11" placeholder="11 位手机号" />
      </div>
      <div class="field">
        <label class="field__label">邮箱</label>
        <input v-model.trim="profileForm.email" class="input" type="email" maxlength="100" placeholder="name@example.com" />
      </div>
      <template #footer>
        <button class="btn btn--ghost" type="button" @click="profileVisible = false">取消</button>
        <button class="btn" type="button" :disabled="profileSaving" @click="submitProfile">
          {{ profileSaving ? '保存中…' : '保存' }}
        </button>
      </template>
    </AppModal>

    <!-- 修改密码 -->
    <AppModal v-model="pwdVisible" title="修改密码" width="420px">
      <div class="field">
        <label class="field__label">原密码 <span class="req">*</span></label>
        <input
          v-model="pwdForm.oldPassword"
          class="input"
          type="password"
          autocomplete="current-password"
          placeholder="请输入当前密码"
        />
      </div>
      <div class="field">
        <label class="field__label">新密码 <span class="req">*</span></label>
        <input
          v-model="pwdForm.newPassword"
          class="input"
          type="password"
          autocomplete="new-password"
          placeholder="6~32 位"
        />
      </div>
      <div class="field">
        <label class="field__label">确认新密码 <span class="req">*</span></label>
        <input
          v-model="pwdForm.confirmPassword"
          class="input"
          type="password"
          autocomplete="new-password"
          placeholder="再输入一次"
          @keyup.enter="submitPassword"
        />
      </div>
      <p class="field__hint">密码修改成功后需要重新登录。</p>
      <template #footer>
        <button class="btn btn--ghost" type="button" @click="pwdVisible = false">取消</button>
        <button class="btn" type="button" :disabled="pwdSaving" @click="submitPassword">
          {{ pwdSaving ? '提交中…' : '确认修改' }}
        </button>
      </template>
    </AppModal>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { RouterLink, RouterView, useRoute, useRouter } from 'vue-router'
import AppModal from '../components/AppModal.vue'
import { useAuthStore } from '../store/auth'
import { PERM, roleCodeLabel } from '../utils/constants'
import { resolveAddressEntries, resolveAddressMode } from '../utils/addressEntry'
import { avatarLetter } from '../utils/format'
import { getMessageUnreadCount } from '../api/message'
import { getConsultUnreadTotal } from '../api/consult'
import { changePassword, getMe, updateProfile } from '../api/user'
import { subscribeLive } from '../utils/live'
import { toast, toastError } from '../utils/toast'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

/**
 * 未读数。
 *
 * 两个数字分开存，但都渲染在导航上：
 *   - messageUnread：站内消息（由 skill-user 落库），走 /user/message/unread/count；
 *   - consultUnread：咨询消息（由 skill-service 落库），走 /service/consult/unread/total。
 * 故意不合并成一个数：两者跳转目标不同（消息跳订单/技能，咨询跳会话），
 * 合并了就没法在点击时决定跳哪。
 *
 * 实时性靠两条腿：
 *   1. SSE（utils/live.js）—— 连上后 consultUnread 会被立刻推送更新；
 *   2. 定时轮询 —— 无论 SSE 通不通都开着，保证"最坏情况也能在 20 秒内看到红点"。
 * 只有第 2 条时也能用，这正是这套设计敢让 SSE 随时挂掉的原因。
 */
const messageUnread = ref(0)
const consultUnread = ref(0)
let pollTimer = null
let unsubscribeLive = null

async function refreshUnread() {
  if (!auth.isLogin) return
  const [msg, consult] = await Promise.all([
    getMessageUnreadCount().catch(() => null),
    getConsultUnreadTotal().catch(() => null)
  ])
  if (msg !== null) messageUnread.value = Number(msg) || 0
  if (consult !== null) consultUnread.value = Number(consult) || 0
}

/** 导航红点：目前只有咨询和消息两个入口需要角标 */
function badgeOf(key) {
  if (key === 'consult') return consultUnread.value
  if (key === 'messages') return messageUnread.value
  return 0
}

/* ==================================================================
 * 头像下拉菜单 + 修改密码
 * ================================================================== */
const userMenuRef = ref(null)
const menuOpen = ref(false)

const pwdVisible = ref(false)
const pwdSaving = ref(false)
const pwdForm = ref({ oldPassword: '', newPassword: '', confirmPassword: '' })

/* -------- 编辑资料 -------- */
const profileVisible = ref(false)
const profileSaving = ref(false)
const profileForm = ref({ nickname: '', realName: '', phone: '', email: '' })
/** 打开弹窗时记下的原值，用来算「只提交改动过的字段」 */
let profileOrigin = { nickname: '', realName: '', phone: '', email: '' }

async function openProfileModal() {
  menuOpen.value = false
  profileVisible.value = true
  try {
    // 用 /user/me 拉最新值，而不是用 store 里的缓存：
    // 缓存里的 user 只有 username/phone/avatar，没有 nickname / realName。
    const me = await getMe()
    profileOrigin = {
      nickname: me?.nickname || '',
      realName: me?.realName || '',
      phone: me?.phone || '',
      email: me?.email || ''
    }
    profileForm.value = { ...profileOrigin }
  } catch (e) {
    toastError(e, '读取个人资料失败')
  }
}

async function submitProfile() {
  const f = profileForm.value

  if (f.phone && !/^1[3-9]\d{9}$/.test(f.phone)) return toast.warn('手机号格式不正确')
  if (f.email && !/^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/.test(f.email)) {
    return toast.warn('邮箱格式不正确')
  }
  if (!f.phone && !f.email) return toast.warn('手机号和邮箱至少保留一个')

  /*
   * 只提交「有变化」的字段。
   *
   * 后端对 phone/email 的语义是：不传 = 不改，传 "" = 清空。
   * 如果无脑提交全部字段，那么用户只改了昵称，也会把 phone/email 一起提交一遍 ——
   * 一旦其中某个值恰好和别人的重复，就会报一个跟本次修改毫无关系的「已被注册」。
   */
  const payload = {}
  ;['nickname', 'realName', 'phone', 'email'].forEach((key) => {
    if (f[key] !== profileOrigin[key]) payload[key] = f[key]
  })
  if (!Object.keys(payload).length) {
    profileVisible.value = false
    return toast.warn('没有需要保存的修改')
  }

  profileSaving.value = true
  try {
    await updateProfile(payload)
    profileVisible.value = false
    toast.success('资料已更新')
    await auth.refreshProfile()
  } catch (e) {
    toastError(e, '保存失败')
  } finally {
    profileSaving.value = false
  }
}

function openPwdModal() {
  menuOpen.value = false
  pwdForm.value = { oldPassword: '', newPassword: '', confirmPassword: '' }
  pwdVisible.value = true
}

/**
 * 点空白处 / 按 ESC 关闭下拉。
 *
 * 用 document 级监听而不是给面板加 blur：面板里有 RouterLink（不是可聚焦控件），
 * 靠 blur 关不掉；而且点菜单项时 blur 会先触发、把菜单关掉，导致点击落空。
 */
function onDocumentClick(e) {
  if (!menuOpen.value) return
  if (userMenuRef.value && !userMenuRef.value.contains(e.target)) {
    menuOpen.value = false
  }
}

function onDocumentKeydown(e) {
  if (e.key === 'Escape' && menuOpen.value) {
    menuOpen.value = false
  }
}

async function submitPassword() {
  const { oldPassword, newPassword, confirmPassword } = pwdForm.value

  // 前端校验只为「少一次往返」，真正的规则在后端 ChangePasswordDto 与 Service 里
  if (!oldPassword) return toast.warn('请输入原密码')
  if (!newPassword || newPassword.length < 6) return toast.warn('新密码至少 6 位')
  if (newPassword.length > 32) return toast.warn('新密码最多 32 位')
  if (newPassword !== confirmPassword) return toast.warn('两次输入的新密码不一致')
  if (newPassword === oldPassword) return toast.warn('新密码不能与原密码相同')

  pwdSaving.value = true
  try {
    await changePassword({ oldPassword, newPassword })
    pwdVisible.value = false
    // 改完立刻退出：JWT 是无状态的，旧 token 在过期前依然有效，
    // 不让用户重新登录会给人「旧密码还有用」的错觉，也留着一个没被回收的凭据。
    toast.success('密码已修改，请用新密码重新登录')
    onLogout()
  } catch (e) {
    toastError(e, '修改密码失败')
  } finally {
    pwdSaving.value = false
  }
}

onMounted(() => {
  refreshUnread()
  unsubscribeLive = subscribeLive({
    // SSE 推来的未读总数就是「咨询未读」，直接用，省一次请求
    onUnread: (total) => {
      consultUnread.value = Number(total) || 0
    },
    onMessage: () => {
      // 收到新消息时顺便刷新一次两个红点（对方也可能同时发来站内消息）
      refreshUnread()
    }
  })
  pollTimer = setInterval(refreshUnread, 20000)

  document.addEventListener('click', onDocumentClick)
  document.addEventListener('keydown', onDocumentKeydown)
})

onBeforeUnmount(() => {
  if (unsubscribeLive) unsubscribeLive()
  if (pollTimer) clearInterval(pollTimer)
  document.removeEventListener('click', onDocumentClick)
  document.removeEventListener('keydown', onDocumentKeydown)
})

/**
 * 菜单是「按角色算出来的」，不是写死的数组：
 * 地址入口的叫法随角色变化（客户=收货地址 / 卖家=送货地址 / 其它=地址），
 * 同时是客户和卖家的人会拿到两个入口（同一页面，query.mode 不同）。
 */
const navItems = computed(() => {
  const items = [
    { key: 'dashboard', title: '工作台', icon: '🏠', to: { path: '/dashboard' } }
  ]

  resolveAddressEntries(auth.roles).forEach((entry) => {
    items.push({
      key: `address-${entry.mode}`,
      title: entry.title,
      icon: entry.icon,
      mode: entry.mode,
      to: { path: '/address', query: { mode: entry.mode } }
    })
  })

  items.push(
    { key: 'skills', title: '技能管理', icon: '🧰', roles: ['provider'], to: { path: '/skills' } },
    {
      key: 'market',
      title: '技能市场',
      icon: '🛍️',
      roles: ['customer', 'admin'],
      to: { path: '/market' }
    },
    { key: 'favorites', title: '我的收藏', icon: '♥', to: { path: '/favorites' } },
    { key: 'orders', title: '我的订单', icon: '🧾', to: { path: '/orders' } },
    { key: 'comments', title: '评价', icon: '⭐', to: { path: '/comments' } },
    { key: 'consult', title: '站内咨询', icon: '💬', to: { path: '/consult' } },
    { key: 'messages', title: '消息中心', icon: '🔔', to: { path: '/messages' } },
    {
      // 运营数据看板放在管理端菜单的第一位：它是最常用的入口
      key: 'stats',
      title: '数据看板',
      icon: '📊',
      permission: PERM.STAT_VIEW,
      to: { path: '/stats' }
    },
    {
      key: 'skill-audit',
      title: '技能审核',
      icon: '🔍',
      permission: PERM.SKILL_AUDIT,
      to: { path: '/skill-audit' }
    },
    {
      key: 'comment-manage',
      title: '评价管理',
      icon: '🚩',
      permission: PERM.COMMENT_MANAGE,
      to: { path: '/comment-manage' }
    },
    {
      key: 'categories',
      title: '类目管理',
      icon: '🗂️',
      permission: PERM.CATEGORY_MANAGE,
      to: { path: '/categories' }
    },
    {
      key: 'roles',
      title: '角色与权限',
      icon: '🔑',
      permission: PERM.ROLE_MANAGE,
      to: { path: '/roles' }
    },
    {
      key: 'users',
      title: '用户管理',
      icon: '👥',
      permission: PERM.USER_MANAGE,
      to: { path: '/users' }
    },
    { key: 'debug', title: '接口自检', icon: '🧪', to: { path: '/debug' } }
  )
  return items
})

/**
 * 菜单显隐：这里只是「不给看」，真正的拦截在后端注解上。
 * 之所以还过滤一遍，是因为点进去必然 403，留着只会让人以为系统坏了。
 */
const visibleNav = computed(() =>
  navItems.value.filter((item) => {
    if (item.permission && !auth.has(item.permission)) return false
    if (item.roles && !item.roles.some((r) => auth.roles.includes(r))) return false
    return true
  })
)

/**
 * 高亮判定改成手写：地址的两个入口 path 相同、只有 query.mode 不同，
 * RouterLink 的 active-class 只看 path，会把两个入口同时点亮。
 */
function isActive(item) {
  if (item.to.path !== route.path) return false
  if (!item.mode) return true
  // 直接访问 /address（没带 mode）时，按「第一个可用入口」算高亮，避免闪烁
  const currentMode = route.query.mode || resolveAddressMode(auth.roles).mode
  return currentMode === item.mode
}

/** 顶栏标题：地址页跟着 mode 走，其余用路由 meta */
const pageTitle = computed(() => {
  if (route.path === '/address') {
    return resolveAddressMode(auth.roles, route.query.mode).title
  }
  return route.meta.title || '工作台'
})

/** 顶栏副标题：直接用角色码拼，身份只有 roles 一个来源（userType 已删除） */
const roleSummary = computed(() => {
  if (!auth.roles.length) return '未分配角色'
  return auth.roles.map(roleCodeLabel).join(' / ')
})

function onLogout() {
  menuOpen.value = false
  auth.logout()
  router.replace('/login')
}
</script>

<style scoped>
/* ===== 头像下拉菜单 ===== */
.usermenu {
  position: relative;
}

/* 触发按钮沿用 .userchip 的全局外观，这里只把 <button> 的默认样式清掉 */
.usermenu .userchip {
  border: 0;
  background: transparent;
  color: inherit;
  font-family: inherit;
  cursor: pointer;
}

.usermenu__caret {
  font-size: 10px;
  color: var(--ink-mute);
  transition: transform 0.15s;
}

.usermenu__caret--open {
  transform: rotate(180deg);
}

.usermenu__panel {
  position: absolute;
  top: calc(100% + 8px);
  right: 0;
  min-width: 190px;
  padding: 6px;
  background: var(--panel);
  border: 1px solid var(--line);
  border-radius: 11px;
  box-shadow: var(--shadow-md);
  z-index: 60;
}

/* 面板顶部重复一次身份，避免「点开的到底是谁」这种含糊 */
.usermenu__who {
  display: flex;
  flex-direction: column;
  padding: 7px 10px 9px;
  border-bottom: 1px solid var(--line);
  margin-bottom: 5px;
  line-height: 1.3;
}

.usermenu__who small {
  color: var(--ink-mute);
  font-size: 11px;
}

.usermenu__item {
  display: flex;
  align-items: center;
  gap: 9px;
  width: 100%;
  padding: 8px 10px;
  border: 0;
  border-radius: 8px;
  background: transparent;
  color: var(--ink);
  font-family: inherit;
  font-size: 13.5px;
  text-align: left;
  cursor: pointer;
  text-decoration: none;
}

.usermenu__item:hover {
  background: var(--bg);
  text-decoration: none;
}

.usermenu__item--danger {
  color: var(--danger);
}

.usermenu__item--danger:hover {
  background: var(--danger-soft);
}

.usermenu__icon {
  width: 16px;
  text-align: center;
}

.usermenu__sep {
  height: 1px;
  margin: 5px 6px;
  background: var(--line);
}

.usermenu-fade-enter-active,
.usermenu-fade-leave-active {
  transition: opacity 0.12s ease, transform 0.12s ease;
}

.usermenu-fade-enter-from,
.usermenu-fade-leave-to {
  opacity: 0;
  transform: translateY(-4px);
}

/* 导航角标：只让红点占位，不改变菜单项高度 */
.nav__badge {
  margin-left: auto;
  min-width: 18px;
  height: 18px;
  padding: 0 5px;
  border-radius: 999px;
  background: var(--danger);
  color: #fff;
  font-size: 10.5px;
  font-weight: 600;
  display: grid;
  place-items: center;
}
</style>
