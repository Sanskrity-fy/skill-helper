import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '../store/auth'
import { PERM } from '../utils/constants'

import MainLayout from '../layouts/MainLayout.vue'
import LoginView from '../views/LoginView.vue'
import RegisterView from '../views/RegisterView.vue'
import DashboardView from '../views/DashboardView.vue'
import MarketView from '../views/MarketView.vue'
import OrdersView from '../views/OrdersView.vue'
import PayResultView from '../views/PayResultView.vue'
import SkillsView from '../views/SkillsView.vue'
import SkillAuditView from '../views/SkillAuditView.vue'
import CategoriesView from '../views/CategoriesView.vue'
import AddressView from '../views/AddressView.vue'
import RolesView from '../views/RolesView.vue'
import UsersView from '../views/UsersView.vue'
import DebugView from '../views/DebugView.vue'
import ForbiddenView from '../views/ForbiddenView.vue'
import NotFoundView from '../views/NotFoundView.vue'

const routes = [
  { path: '/login', name: 'login', component: LoginView, meta: { public: true, layout: 'blank' } },
  {
    path: '/register',
    name: 'register',
    component: RegisterView,
    meta: { public: true, layout: 'blank' }
  },
  {
    path: '/',
    component: MainLayout,
    children: [
      { path: '', redirect: '/dashboard' },
      {
        path: 'dashboard',
        name: 'dashboard',
        component: DashboardView,
        meta: { title: '工作台', icon: '🏠' }
      },
      {
        path: 'market',
        name: 'market',
        component: MarketView,
        // 客户浏览下单用；管理员也开一个口子方便自查商品
        meta: { title: '技能市场', icon: '🛍️', roles: ['customer', 'admin'], need: '客户或管理员角色' }
      },
      {
        path: 'orders',
        name: 'orders',
        component: OrdersView,
        // 只要求登录：买家看自己的订单，卖家也能在这里看到卖给自己的单（后端按身份过滤）
        meta: { title: '我的订单', icon: '🧾' }
      },
      {
        path: 'pay-result',
        name: 'pay-result',
        component: PayResultView,
        // 支付宝 return_url 会带 out_trade_no 跳回这里；同浏览器所以登录态还在
        meta: { title: '支付结果', icon: '💳' }
      },
      {
        path: 'address',
        name: 'address',
        component: AddressView,
        // 只需要登录：地址是用户自己的私有数据，后端不要求权限码。
        // 标题由页面按角色动态决定（收货地址 / 送货地址 / 地址），这里给个中性值。
        meta: { title: '地址', icon: '📦' }
      },
      {
        path: 'skills',
        name: 'skills',
        component: SkillsView,
        // 技能接口除了 skill:publish 权限，Service 层还硬校验 provider 角色
        meta: { title: '技能管理', icon: '🧰', roles: ['provider'], need: '卖家(provider) 角色' }
      },
      {
        path: 'skill-audit',
        name: 'skill-audit',
        component: SkillAuditView,
        meta: { title: '技能审核', icon: '🔍', permission: PERM.SKILL_AUDIT, need: PERM.SKILL_AUDIT }
      },
      {
        path: 'categories',
        name: 'categories',
        component: CategoriesView,
        meta: {
          title: '类目管理',
          icon: '🗂️',
          permission: PERM.CATEGORY_MANAGE,
          need: PERM.CATEGORY_MANAGE
        }
      },
      {
        path: 'roles',
        name: 'roles',
        component: RolesView,
        meta: { title: '角色与权限', icon: '🔑', permission: PERM.ROLE_MANAGE, need: PERM.ROLE_MANAGE }
      },
      {
        path: 'users',
        name: 'users',
        component: UsersView,
        meta: { title: '用户管理', icon: '👥', permission: PERM.USER_MANAGE, need: PERM.USER_MANAGE }
      },
      {
        path: 'debug',
        name: 'debug',
        component: DebugView,
        meta: { title: '接口自检', icon: '🧪' }
      },
      { path: 'forbidden', name: 'forbidden', component: ForbiddenView, meta: { title: '无访问权限' } },
      { path: ':pathMatch(.*)*', name: 'not-found', component: NotFoundView, meta: { title: '页面不存在' } }
    ]
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior: () => ({ top: 0 })
})

router.beforeEach((to) => {
  const auth = useAuthStore()

  if (to.meta.public) {
    // 已登录用户不该再看到登录/注册页
    if (auth.isLogin && (to.path === '/login' || to.path === '/register')) {
      return { path: '/dashboard' }
    }
    return true
  }

  if (!auth.isLogin) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }

  if (to.meta.permission && !auth.has(to.meta.permission)) {
    return { path: '/forbidden', query: { need: to.meta.need || to.meta.permission } }
  }

  if (to.meta.roles && !to.meta.roles.some((r) => auth.roles.includes(r))) {
    return { path: '/forbidden', query: { need: to.meta.need || to.meta.roles.join('/') } }
  }

  return true
})

router.afterEach((to) => {
  document.title = to.meta.title ? `${to.meta.title} · skill-helper` : 'skill-helper 技能交易平台'
})

export default router
