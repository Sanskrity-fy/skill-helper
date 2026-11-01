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

      <div class="sidebar__foot">
        <p class="sidebar__hint">
        </p>
        <button class="btn btn--ghost btn--block" @click="logout">退出登录</button>
      </div>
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
          <RouterLink to="/dashboard" class="userchip">
            <img v-if="auth.user?.avatar" :src="auth.user.avatar" class="userchip__avatar" alt="avatar" />
            <span v-else class="userchip__avatar userchip__avatar--text">
              {{ avatarLetter(auth.user?.username) }}
            </span>
            <span class="userchip__meta">
              <b>{{ auth.displayName }}</b>
              <small>{{ roleSummary }}</small>
            </span>
          </RouterLink>
        </div>
      </header>

      <main class="content">
        <RouterView />
      </main>
    </div>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { RouterLink, RouterView, useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '../store/auth'
import { PERM, roleCodeLabel } from '../utils/constants'
import { resolveAddressEntries, resolveAddressMode } from '../utils/addressEntry'
import { avatarLetter } from '../utils/format'
import { getMessageUnreadCount } from '../api/message'
import { getConsultUnreadTotal } from '../api/consult'
import { subscribeLive } from '../utils/live'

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
})

onBeforeUnmount(() => {
  if (unsubscribeLive) unsubscribeLive()
  if (pollTimer) clearInterval(pollTimer)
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

function logout() {
  auth.logout()
  router.replace('/login')
}
</script>

<style scoped>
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
