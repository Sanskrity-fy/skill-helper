import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '../store/auth'
import { PERM } from '../utils/constants'

import MainLayout from '../layouts/MainLayout.vue'
import LoginView from '../views/LoginView.vue'
import RegisterView from '../views/RegisterView.vue'
import DashboardView from '../views/DashboardView.vue'
import MarketView from '../views/MarketView.vue'
import SkillDetailView from '../views/SkillDetailView.vue'
import SellerHomeView from '../views/SellerHomeView.vue'
import FavoritesView from '../views/FavoritesView.vue'
import CommentsView from '../views/CommentsView.vue'
import CommentManageView from '../views/CommentManageView.vue'
/*
 * 数据看板**故意不做静态 import**，改用路由里的 () => import(...) 懒加载。
 *
 * 原因：这个页面引入了 echarts，构建产物约 850 kB（gzip 后 288 kB），
 * 而全站其它页面一共才 200 kB 左右。如果静态 import，客户和卖家打开登录页
 * 就要把整个 echarts 下载下来 —— 他们永远看不到这个页面（命中不了 stat:view）。
 * 改成懒加载后，echarts 被单独切成一个 chunk，只有管理员第一次进 /stats 时才拉取。
 *
 * 这是全站唯一的懒加载路由，不是风格不统一，是权衡后的特例：
 * 其它页面都是几 KB 的普通页面，为它们拆 chunk 反而增加请求数。
 */
import ConsultView from '../views/ConsultView.vue'
import MessagesView from '../views/MessagesView.vue'
import OrdersView from '../views/OrdersView.vue'
import PayResultView from '../views/PayResultView.vue'
import SkillsView from '../views/SkillsView.vue'
import SkillAuditView from '../views/SkillAuditView.vue'
import CategoriesView from '../views/CategoriesView.vue'
import AddressView from '../views/AddressView.vue'
import RolesView from '../views/RolesView.vue'
import UsersView from '../views/UsersView.vue'
import NoticeManageView from '../views/NoticeManageView.vue'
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
        meta: { title: '工作台' }
      },
      {
        path: 'market',
        name: 'market',
        component: MarketView,
        // 客户浏览下单用；管理员也开一个口子方便自查商品
        meta: { title: '技能市场', roles: ['customer', 'admin'], need: '客户或管理员角色' }
      },
      {
        path: 'orders',
        name: 'orders',
        component: OrdersView,
        // 只要求登录：买家看自己的订单，卖家也能在这里看到卖给自己的单（后端按身份过滤）
        meta: { title: '我的订单' }
      },
      {
        // 技能详情：技能市场与服务商主页都会跳到这里。
        // 不需要额外角色：市场要求登录，详情页口径一致（后端 currentUserId() 兜住）。
        path: 'skill/:id',
        name: 'skill-detail',
        component: SkillDetailView,
        meta: { title: '技能详情' }
      },
      {
        // 服务商主页：TA 的全部在售技能 + 收到的评价（需求「进入服务商主页」）
        path: 'seller/:sellerUserId',
        name: 'seller-home',
        component: SellerHomeView,
        meta: { title: '服务商主页' }
      },
      {
        path: 'favorites',
        name: 'favorites',
        component: FavoritesView,
        meta: { title: '我的收藏' }
      },
      {
        // 评价：客户看「我写的」，服务商看「我收到的」并可回复
        path: 'comments',
        name: 'comments',
        component: CommentsView,
        meta: { title: '评价' }
      },
      {
        path: 'consult',
        name: 'consult',
        component: ConsultView,
        // 客户和服务商都要用；会话参与者校验在后端（buyer/seller 比对）
        meta: { title: '站内咨询' }
      },
      {
        path: 'messages',
        name: 'messages',
        component: MessagesView,
        meta: { title: '消息中心' }
      },
      {
        // 管理端评价管理：屏蔽/恢复（comment:manage，与 skill:audit 分开授）
        path: 'comment-manage',
        name: 'comment-manage',
        component: CommentManageView,
        meta: {
          title: '评价管理',
          permission: PERM.COMMENT_MANAGE,
          need: PERM.COMMENT_MANAGE
        }
      },
      {
        // 运营数据看板：只有拿到 stat:view 的人（默认只有 admin）能进。
        // meta.permission 只负责让路由守卫把人挡在门外，
        // 真正拦数据的是后端 @RequiresPermission("stat:view")。
        path: 'stats',
        name: 'stats',
        // 懒加载：见文件顶部 import 处关于「为什么只有这一个页面拆包」的说明
        component: () => import('../views/StatsView.vue'),
        meta: {
          title: '数据看板',
          permission: PERM.STAT_VIEW,
          need: PERM.STAT_VIEW
        }
      },
      {
        path: 'pay-result',
        name: 'pay-result',
        component: PayResultView,
        // 支付宝 return_url 会带 out_trade_no 跳回这里；同浏览器所以登录态还在
        meta: { title: '支付结果' }
      },
      {
        path: 'address',
        name: 'address',
        component: AddressView,
        // 只需要登录：地址是用户自己的私有数据，后端不要求权限码。
        // 标题由页面按角色动态决定（收货地址 / 送货地址 / 地址），这里给个中性值。
        meta: { title: '地址' }
      },
      {
        path: 'skills',
        name: 'skills',
        component: SkillsView,
        // 技能接口除了 skill:publish 权限，Service 层还硬校验 provider 角色
        meta: { title: '技能管理', roles: ['provider'], need: '卖家(provider) 角色' }
      },
      {
        path: 'skill-audit',
        name: 'skill-audit',
        component: SkillAuditView,
        meta: { title: '技能审核', permission: PERM.SKILL_AUDIT, need: PERM.SKILL_AUDIT }
      },
      {
        path: 'categories',
        name: 'categories',
        component: CategoriesView,
        meta: {
          title: '类目管理',
          permission: PERM.CATEGORY_MANAGE,
          need: PERM.CATEGORY_MANAGE
        }
      },
      {
        path: 'roles',
        name: 'roles',
        component: RolesView,
        meta: { title: '角色与权限', permission: PERM.ROLE_MANAGE, need: PERM.ROLE_MANAGE }
      },
      {
        path: 'users',
        name: 'users',
        component: UsersView,
        meta: { title: '用户管理', permission: PERM.USER_MANAGE, need: PERM.USER_MANAGE }
      },
      {
        path: 'notices',
        name: 'notices',
        component: NoticeManageView,
        meta: { title: '公告管理', permission: PERM.NOTICE_MANAGE, need: PERM.NOTICE_MANAGE }
      },
      {
        /*
         * AI 知识库管理。
         *
         * 这里同样用懒加载（和 /stats 一个理由）：这一页虽然没引 echarts，
         * 但它只有管理员能进，静态 import 会让客户/卖家白白下载一份自己永远看不到的代码。
         */
        path: 'ai-knowledge',
        name: 'ai-knowledge',
        component: () => import('../views/AiKnowledgeView.vue'),
        meta: { title: 'AI 知识库', permission: PERM.AI_MANAGE, need: PERM.AI_MANAGE }
      },
      {
        path: 'debug',
        name: 'debug',
        component: DebugView,
        meta: { title: '接口自检' }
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
