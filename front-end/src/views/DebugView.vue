<template>
  <div class="stack">
    <section class="card">
      <div class="card__head">
        <div>
          <h2 class="card__title">接口自检</h2>
          <p class="card__desc">
            用当前登录态依次探测后端 GET 接口，把「路由没配 / 权限没授 / 服务没起」这类问题直接暴露出来。
            只会发只读请求，不会改动数据。
          </p>
        </div>
        <div class="row">
          <button class="btn btn--ghost btn--sm" @click="runAll" :disabled="running">
            {{ running ? '探测中…' : '全部探测' }}
          </button>
        </div>
      </div>

      <div class="alert alert--info" style="margin-bottom: 14px">
        接口前缀：<code>{{ baseUrl }}</code>（Vite dev 代理 → skill-gateway 8080）。
        网关注册的路由：<code>/user/**</code>、<code>/role/**</code>、<code>/permission/**</code>、
        <code>/service/**</code>、<code>/order/**</code>、<code>/rag/**</code>。
      </div>

      <div class="table-wrap">
        <table class="data">
          <thead>
            <tr>
              <th style="width: 70px">方法</th>
              <th style="width: 300px">路径</th>
              <th style="width: 200px">需要的权限</th>
              <th>探测结果</th>
              <th style="width: 90px">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="ep in endpoints" :key="ep.path">
              <td><span class="tag">{{ ep.method }}</span></td>
              <td><code>{{ ep.path }}</code></td>
              <td class="cell-mute"><code>{{ ep.need || '仅需登录' }}</code></td>
              <td>
                <span v-if="!results[ep.path]" class="cell-mute">未探测</span>
                <span v-else-if="results[ep.path].ok" class="tag tag--ok">
                  正常 · {{ results[ep.path].msg }}
                </span>
                <span v-else class="tag tag--danger">
                  {{ results[ep.path].code }} · {{ results[ep.path].msg }}
                </span>
              </td>
              <td>
                <button class="btn--link" :disabled="running" @click="runOne(ep)">探测</button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>

    <section class="card">
      <div class="card__head">
        <div>
          <h2 class="card__title">已知的后端问题（前端接入时发现）</h2>
          <p class="card__desc">这些不是前端 bug，是接口/配置层面的待确认项</p>
        </div>
      </div>
      <div class="stack">
        <div v-for="issue in issues" :key="issue.title" class="alert" :class="issue.tone">
          <b>{{ issue.title }}</b><br />
          <span>{{ issue.detail }}</span>
        </div>
      </div>
    </section>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { BASE_URL, probe } from '../api/request'
import { PERM } from '../utils/constants'

const baseUrl = BASE_URL
const running = ref(false)
const results = reactive({})

const endpoints = [
  { method: 'GET', path: '/user/me', need: '' },
  { method: 'GET', path: '/user/roles/options', need: '公开（角色下拉降级数据）' },
  { method: 'GET', path: '/user/address/list', need: '仅需登录（我的收货地址）' },
  { method: 'GET', path: '/user/page?pageNum=1&pageSize=10', need: PERM.USER_MANAGE },
  { method: 'GET', path: '/role/page?pageNum=1&pageSize=10', need: PERM.ROLE_MANAGE },
  { method: 'GET', path: '/permission/list', need: PERM.ROLE_MANAGE },
  { method: 'GET', path: '/service/category/list', need: '' },
  { method: 'GET', path: '/service/category/page?pageNum=1&pageSize=10', need: PERM.CATEGORY_MANAGE },
  { method: 'GET', path: '/service/skill/page?pageNum=1&pageSize=10', need: `${PERM.SKILL_PUBLISH} + provider 角色` },
  { method: 'GET', path: '/service/skill/audit/page?pageNum=1&pageSize=10&status=0', need: PERM.SKILL_AUDIT },
  { method: 'GET', path: '/service/skill/market/page?pageNum=1&pageSize=12', need: '客户/管理员（仅需登录）' },
  { method: 'GET', path: '/order/page?pageNum=1&pageSize=10', need: '仅需登录' }
]

const issues = [
  {
    tone: 'alert--ok',
    title: '已处理：卖家改 status 绕过审核',
    detail:
      '新增 PUT /service/skill/audit（skill:audit）+ GET /service/skill/audit/page（跨用户待审核列表）；' +
      'TSkillInfoServiceImpl#validateSellerStatusTransition 把卖家可达的状态迁移限制为' +
      '「1 上架 → 2 下架」「2 下架 → 0 重新提交审核」，任何路径都不能自行置为 1。'
  },
  {
    tone: 'alert--ok',
    title: '已处理：用户列表不分页',
    detail:
      'GET /user/list 已替换为 GET /user/page（pageNum/pageSize/phone/roleId，单页上限 100），' +
      '返回 PageVo<TUserAdminVo>；前端用户管理页已接入分页条。'
  },
  {
    tone: 'alert--ok',
    title: '已处理：recover 接口用 GET 改数据',
    detail:
      '/role/recover/{id}、/service/category/recover/{id}、/service/skill/recover/{id} 三个接口已从 GET 改成 PUT，前端同步改。'
  },
  {
    tone: 'alert--ok',
    title: '已处理：历史账号没有角色',
    detail:
      'sql/bind_legacy_roles.sql 已执行（可重复运行），testuser01 等历史账号已补绑 provider；' +
      '现在库里三个账号都有角色。'
  },
  {
    tone: 'alert--info',
    title: '交易链路的前置条件',
    detail:
      '① 支付宝沙箱：在 application-dev-secret.yml 的 alipay 节点填 app-id（沙箱 APPID）与 alipay-public-key' +
      '（控制台上传 app-public-key 后显示的「支付宝公钥」），否则支付接口会返回「支付宝沙箱未配置」。' +
      '② 异步通知 notify_url 需要公网可达，本地收不到时靠支付结果页的「主动查询」补偿。' +
      '③ RabbitMQ 未启动时，skill-pay 会降级为直接同步调用 skill-order，状态照样能更新。'
  },
  {
    tone: 'alert--info',
    title: '仍未实现：退款 / AI 客服',
    detail:
      'skill-rag 目前只有实体类没有 Controller，所以没有客服会话页；' +
      '退款（t_refund_record、订单状态里也没有退款态）同样未实现。'
  }
]

async function runOne(ep) {
  results[ep.path] = await probe(ep.path)
}

async function runAll() {
  running.value = true
  try {
    for (const ep of endpoints) {
      // 串行执行，避免后端日志混在一起不好排查
      await runOne(ep)
    }
  } finally {
    running.value = false
  }
}
</script>
