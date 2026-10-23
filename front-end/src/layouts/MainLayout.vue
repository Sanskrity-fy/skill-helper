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
import { computed } from 'vue'
import { RouterLink, RouterView, useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '../store/auth'
import { PERM, roleCodeLabel } from '../utils/constants'
import { resolveAddressEntries, resolveAddressMode } from '../utils/addressEntry'
import { avatarLetter } from '../utils/format'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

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
    { key: 'orders', title: '我的订单', icon: '🧾', to: { path: '/orders' } },
    {
      key: 'skill-audit',
      title: '技能审核',
      icon: '🔍',
      permission: PERM.SKILL_AUDIT,
      to: { path: '/skill-audit' }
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
