<template>
  <div class="stack">
    <section class="card">
      <div class="card__head">
        <div>
          <h2 class="card__title">{{ isSellerTab ? '我卖出的' : '我的订单' }}</h2>
          <p class="card__desc">
            <template v-if="isSellerTab">
              对应 GET /order/seller/page。按子单（{{ '{orderNo}-S{n}' }}）聚合：
              一个子单 = 你在某张订单里的那一份，履约状态见 FulfillStatusEnum。
              买家收货地址已模糊化，只保留区县与约 1km 精度的点位。
            </template>
            <template v-else>
              对应 GET /order/page。父单状态（OrderStatusEnum）只表示「钱」：
              WAIT_PAY 待支付 / PAYING 支付中 / PAID 已支付 / PAY_FAIL 支付失败 / CLOSED 已关闭 / FINISHED 交易完成。
              交付进度看子单的履约状态。
            </template>
          </p>
        </div>
        <div class="row">
          <button class="btn btn--ghost btn--sm" :disabled="loading" @click="load">
            {{ loading ? '刷新中…' : '刷新' }}
          </button>
        </div>
      </div>

      <div class="row" style="margin-bottom: 14px; gap: 10px; flex-wrap: wrap">
        <div class="row" style="gap: 0">
          <button
            class="btn btn--sm"
            :class="!isSellerTab ? '' : 'btn--ghost'"
            @click="switchTab(false)"
          >
            我买的
          </button>
          <button
            class="btn btn--sm"
            :class="isSellerTab ? '' : 'btn--ghost'"
            style="margin-left: 6px"
            @click="switchTab(true)"
          >
            我卖出的
          </button>
        </div>

        <select v-if="!isSellerTab" v-model="query.status" class="select input--inline" @change="search">
          <option value="">全部状态</option>
          <option v-for="opt in ORDER_STATUS_OPTIONS" :key="opt.value" :value="opt.value">
            {{ opt.label }}
          </option>
        </select>
        <select v-else v-model="query.fulfillStatus" class="select input--inline" @change="search">
          <option value="">全部履约状态</option>
          <option v-for="opt in FULFILL_STATUS_OPTIONS" :key="opt.value" :value="opt.value">
            {{ opt.label }}
          </option>
        </select>
      </div>

      <div v-if="loading" class="loading">加载中…</div>

      <!-- ================= 买家视角 ================= -->
      <template v-else-if="!isSellerTab">
        <div v-if="!rows.length" class="empty">
          还没有订单。去<RouterLink to="/market">技能市场</RouterLink>挑一个技能下单吧。
        </div>
        <div v-else class="stack" style="gap: 12px">
          <article v-for="row in rows" :key="row.orderNo" class="order-card">
            <header class="order-card__head">
              <div class="row" style="gap: 10px; flex-wrap: wrap">
                <code class="order-card__no">{{ row.orderNo }}</code>
                <span class="tag" :class="`tag--${orderStatusMeta(row.orderStatus).tone}`">
                  {{ row.statusDesc || orderStatusMeta(row.orderStatus).label }}
                </span>
                <span v-if="row.sellerCount > 1" class="tag tag--info">{{ row.sellerCount }} 个服务商</span>
                <span v-if="row.sellerDistanceM != null" class="tag tag--muted">
                  最近 {{ formatDistance(row.sellerDistanceM) }}
                </span>
              </div>
              <span class="cell-mute" style="font-size: 12px">下单 {{ formatDateTime(row.createTime) }}</span>
            </header>

            <!-- 按卖家分组展示：每个子单可以独立确认完成 -->
            <div class="suborder-list">
              <div v-for="sub in row.subOrders" :key="sub.subOrderNo" class="suborder">
                <div class="suborder__head">
                  <code class="suborder__no">{{ sub.subOrderNo }}</code>
                  <span class="tag" :class="`tag--${fulfillStatusMeta(sub.fulfillStatus).tone}`">
                    {{ sub.fulfillStatusDesc || fulfillStatusMeta(sub.fulfillStatus).label }}
                  </span>
                  <span class="cell-mute" style="font-size: 12px">
                    服务商 #{{ sub.sellerUserId }}
                    <template v-if="sub.distanceM != null"> · 相距 {{ formatDistance(sub.distanceM) }}</template>
                  </span>
                  <button
                    v-if="canFinishSub(row, sub)"
                    class="btn btn--sm btn--ok"
                    style="margin-left: auto"
                    :disabled="finishingNo === sub.subOrderNo"
                    @click="confirmFinishSub(sub)"
                  >
                    {{ finishingNo === sub.subOrderNo ? '提交中…' : '确认这个小单完成' }}
                  </button>
                  <!--
                    已完成的子单才能评价：后端 /comment/submit 会去订单服务校验
                    fulfill_status = FINISHED，前端这里只是提前把入口露出来。
                    已评价过的（按 orderNo+sellerUserId 判重）不再显示按钮。
                  -->
                  <button
                    v-else-if="canComment(row, sub)"
                    class="btn btn--sm"
                    style="margin-left: auto"
                    @click="openComment(row, sub)"
                  >
                    评价
                  </button>
                  <span
                    v-else-if="sub.fulfillStatus === 'FINISHED' && isEvaluated(row, sub)"
                    class="tag tag--ok"
                    style="margin-left: auto"
                  >
                    已评价
                  </span>
                </div>

                <div class="order-card__items">
                  <div v-for="item in sub.items" :key="item.skillId" class="order-item">
                    <span class="order-item__title">{{ item.skillTitle }}</span>
                    <span class="cell-mute">{{ formatPrice(item.skillPrice) }} × {{ item.num }}</span>
                    <span class="cell-strong">{{ formatPrice(item.subtotal) }}</span>
                  </div>
                </div>

                <div v-if="sub.sellerAddress" class="addr-line">
                  <span class="cell-mute">服务地址</span>
                  {{ sub.sellerAddress.addressText || '—' }}
                  <span v-if="sub.sellerAddress.contactPhone" class="cell-mute">
                    · {{ sub.sellerAddress.contactPhone }}
                  </span>
                </div>
              </div>
            </div>

            <footer class="order-card__foot">
              <div class="cell-mute" style="font-size: 12.5px">
                实付 <b style="color: var(--danger); font-size: 15px">{{ formatPrice(row.payAmount) }}</b>
                <span v-if="row.payTime"> · 支付于 {{ formatDateTime(row.payTime) }}</span>
                <span v-if="row.finishTime"> · 完成于 {{ formatDateTime(row.finishTime) }}</span>
                <template v-if="row.buyerAddress">
                  · 收货 {{ row.buyerAddress.addressText || '—' }}
                </template>
              </div>
              <div class="row" style="gap: 8px">
                <button class="btn--link" @click="openDetail(row)">详情</button>
                <template v-if="row.payable">
                  <!-- 模拟支付是主路径：任务书约定支付为模拟实现，且不依赖外部沙箱可用性 -->
                  <button
                    class="btn btn--sm"
                    :disabled="mockingNo === row.orderNo"
                    @click="payMock(row)"
                  >
                    {{ mockingNo === row.orderNo ? '支付中…' : '模拟支付' }}
                  </button>
                  <!-- 支付宝沙箱只在配置完整时才出现，避免点了才报错 -->
                  <template v-if="alipayReady">
                    <button
                      class="btn btn--sm btn--ghost"
                      :disabled="payingNo === row.orderNo"
                      @click="payAlipay(row)"
                    >
                      {{ payingNo === row.orderNo ? '跳转中…' : '支付宝沙箱支付' }}
                    </button>
                    <button
                      class="btn--link"
                      :disabled="queryingNo === row.orderNo"
                      @click="queryResult(row)"
                    >
                      {{ queryingNo === row.orderNo ? '查询中…' : '查询支付结果' }}
                    </button>
                  </template>
                </template>
                <button
                  v-else-if="row.finishable"
                  class="btn btn--sm btn--ok"
                  :disabled="finishingNo === row.orderNo"
                  @click="confirmFinish(row)"
                >
                  {{ finishingNo === row.orderNo ? '提交中…' : '全部确认完成' }}
                </button>
              </div>
            </footer>
          </article>
        </div>
      </template>

      <!-- ================= 卖家视角 ================= -->
      <template v-else>
        <div v-if="!soldRows.length" class="empty">还没有卖出的子单。</div>
        <div v-else class="stack" style="gap: 12px">
          <article v-for="sub in soldRows" :key="sub.subOrderNo" class="order-card">
            <header class="order-card__head">
              <div class="row" style="gap: 10px; flex-wrap: wrap">
                <code class="order-card__no">{{ sub.subOrderNo }}</code>
                <span class="tag" :class="`tag--${fulfillStatusMeta(sub.fulfillStatus).tone}`">
                  {{ sub.fulfillStatusDesc || fulfillStatusMeta(sub.fulfillStatus).label }}
                </span>
                <span class="tag" :class="`tag--${orderStatusMeta(sub.orderStatus).tone}`">
                  {{ sub.orderStatusDesc || orderStatusMeta(sub.orderStatus).label }}
                </span>
                <span v-if="sub.distanceM != null" class="tag tag--muted">
                  相距 {{ formatDistance(sub.distanceM) }}
                </span>
              </div>
              <span class="cell-mute" style="font-size: 12px">
                订单 {{ sub.orderNo }} · {{ formatDateTime(sub.createTime) }}
              </span>
            </header>

            <div class="order-card__items">
              <div v-for="item in sub.items" :key="item.skillId" class="order-item">
                <span class="order-item__title">{{ item.skillTitle }}</span>
                <span class="cell-mute">{{ formatPrice(item.skillPrice) }} × {{ item.num }}</span>
                <span class="cell-strong">{{ formatPrice(item.subtotal) }}</span>
              </div>
            </div>

            <div v-if="sub.buyerAddress" class="addr-line">
              <span class="cell-mute">买家地址</span>
              {{ sub.buyerAddress.addressText || '—' }}
              <span class="cell-mute">
                · {{ sub.buyerAddress.contactName }}
                <template v-if="sub.buyerAddress.contactPhone"> / {{ sub.buyerAddress.contactPhone }}</template>
              </span>
              <span v-if="sub.buyerAddress.masked" class="tag tag--muted" style="margin-left: 6px">
                已模糊
              </span>
            </div>

            <footer class="order-card__foot">
              <div class="cell-mute" style="font-size: 12.5px">
                本单金额
                <b style="color: var(--danger); font-size: 15px">{{ formatPrice(sub.subtotal) }}</b>
                （{{ sub.itemCount }} 项）
              </div>
              <div class="row" style="gap: 8px">
                <button class="btn--link" @click="openDetailByNo(sub.orderNo)">查看订单</button>
              </div>
            </footer>
          </article>
        </div>
      </template>

      <PaginationBar :page-num="pageNum" :page-size="pageSize" :total="total" @change="onPageChange" />
    </section>

    <AppModal v-model="detailVisible" :title="`订单详情 ${detail?.orderNo ?? ''}`" width="680px">
      <div v-if="detailLoading" class="loading">加载中…</div>
      <template v-else-if="detail">
        <div class="grid grid--2" style="gap: 0 18px">
          <dl class="kv">
            <dt>订单号</dt>
            <dd>{{ detail.orderNo }}</dd>
            <dt>支付状态</dt>
            <dd>
              <span class="tag" :class="`tag--${orderStatusMeta(detail.orderStatus).tone}`">
                {{ detail.statusDesc }}
              </span>
            </dd>
            <dt>服务商数</dt>
            <dd>{{ detail.sellerCount }}</dd>
          </dl>
          <dl class="kv">
            <dt>订单金额</dt>
            <dd>{{ formatPrice(detail.totalAmount) }}</dd>
            <dt>实付金额</dt>
            <dd class="cell-strong">{{ formatPrice(detail.payAmount) }}</dd>
            <dt>距离</dt>
            <dd>{{ detail.sellerDistanceM != null ? formatDistance(detail.sellerDistanceM) : '暂不可用' }}</dd>
            <dt>创建时间</dt>
            <dd>{{ formatDateTime(detail.createTime) }}</dd>
            <dt>备注</dt>
            <dd>{{ detail.remark || '-' }}</dd>
          </dl>
        </div>

        <div v-if="detail.buyerAddress" class="addr-block">
          <div class="addr-block__title">收货地址（下单时快照）</div>
          <div>{{ detail.buyerAddress.contactName }} {{ detail.buyerAddress.contactPhone }}</div>
          <div class="cell-mute">{{ detail.buyerAddress.addressText || '—' }}</div>
          <div v-if="detail.buyerAddress.lng != null" class="cell-mute" style="font-size: 12px">
            坐标 {{ detail.buyerAddress.lng }}, {{ detail.buyerAddress.lat }}
            <span v-if="detail.buyerAddress.masked" class="tag tag--muted" style="margin-left: 6px">已模糊</span>
          </div>
        </div>

        <h3 class="card__title" style="margin: 16px 0 8px">子单与明细</h3>
        <div v-for="sub in detail.subOrders" :key="sub.subOrderNo" class="detail-sub">
          <div class="row" style="gap: 8px; margin-bottom: 6px; flex-wrap: wrap">
            <code class="order-card__no">{{ sub.subOrderNo }}</code>
            <span class="tag" :class="`tag--${fulfillStatusMeta(sub.fulfillStatus).tone}`">
              {{ sub.fulfillStatusDesc }}
            </span>
            <span class="cell-mute" style="font-size: 12px">
              服务商 #{{ sub.sellerUserId }} · 小计 {{ formatPrice(sub.subtotal) }}
            </span>
            <button
              v-if="canFinishSub(detail, sub)"
              class="btn btn--sm btn--ok"
              style="margin-left: auto"
              :disabled="finishingNo === sub.subOrderNo"
              @click="confirmFinishSub(sub, true)"
            >
              {{ finishingNo === sub.subOrderNo ? '提交中…' : '确认完成' }}
            </button>
          </div>
          <div class="table-wrap">
            <table class="data">
              <thead>
                <tr>
                  <th>技能</th>
                  <th style="width: 110px">单价</th>
                  <th style="width: 70px">份数</th>
                  <th style="width: 110px">小计</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in sub.items" :key="item.skillId">
                  <td>{{ item.skillTitle }}</td>
                  <td>{{ formatPrice(item.skillPrice) }}</td>
                  <td>{{ item.num }}</td>
                  <td class="cell-strong">{{ formatPrice(item.subtotal) }}</td>
                </tr>
              </tbody>
            </table>
          </div>
          <div v-if="sub.sellerAddress" class="addr-line">
            <span class="cell-mute">服务地址</span>
            {{ sub.sellerAddress.addressText || '—' }}
            <span v-if="sub.distanceM != null" class="cell-mute"> · {{ formatDistance(sub.distanceM) }}</span>
          </div>
        </div>

        <h3 class="card__title" style="margin: 16px 0 8px">状态流水</h3>
        <div v-if="!detail.logs?.length" class="empty" style="padding: 12px">暂无流水</div>
        <ul v-else class="timeline">
          <li v-for="(log, index) in detail.logs" :key="index">
            <span class="timeline__time">{{ formatDateTime(log.createTime) }}</span>
            <span class="timeline__desc">
              {{ log.operateDesc }}
              <span class="cell-mute">
                （{{ log.beforeStatusDesc || '—' }} → {{ log.afterStatusDesc || '—' }}）
              </span>
            </span>
          </li>
        </ul>
      </template>
      <template #footer>
        <button class="btn btn--ghost" @click="detailVisible = false">关闭</button>
      </template>
    </AppModal>

    <!-- ==================== 评价弹窗 ==================== -->
    <AppModal v-model="commentVisible" title="评价本次服务" width="540px">
      <div v-if="commentTarget" class="stack" style="gap: 12px">
        <dl class="kv">
          <dt>订单号</dt>
          <dd>{{ commentTarget.orderNo }}</dd>
          <dt>服务商</dt>
          <dd>#{{ commentTarget.sub.sellerUserId }}</dd>
          <dt>技能</dt>
          <dd>
            {{ commentTarget.sub.items?.map((i) => i.skillTitle).join('、') || '—' }}
          </dd>
        </dl>

        <div class="field" style="margin-bottom: 0">
          <label class="field__label">评分<span class="req">*</span></label>
          <div class="row" style="gap: 10px">
            <StarRating v-model="commentScore" />
            <span class="cell-mute">{{ SCORE_TEXT[commentScore] || '请打分' }}</span>
          </div>
        </div>

        <div class="field" style="margin-bottom: 0">
          <label class="field__label">评价内容</label>
          <textarea
            v-model="commentContent"
            class="textarea"
            maxlength="2000"
            placeholder="说说交付质量、沟通与时效（可留空，仅打分）"
            style="min-height: 86px"
          ></textarea>
        </div>

        <label class="checkbox">
          <input v-model="commentAnonymous" type="checkbox" />
          <span>
            匿名评价
            <span class="cell-mute" style="font-size: 11.5px">
              （匿名后不展示你的昵称与头像；平台仍会留痕，用于违规核查）
            </span>
          </span>
        </label>

        <div class="alert alert--info">
          一个订单里每个服务商只能评价一次。评价会立刻计入该技能与该服务商的综合评分，
          提交后不可修改。
        </div>
      </div>

      <template #footer>
        <button class="btn btn--ghost" @click="commentVisible = false">取消</button>
        <button class="btn" :disabled="submittingComment || !commentScore" @click="submitCommentForm">
          {{ submittingComment ? '提交中…' : '提交评价' }}
        </button>
      </template>
    </AppModal>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { RouterLink } from 'vue-router'
import AppModal from '../components/AppModal.vue'
import PaginationBar from '../components/PaginationBar.vue'
import StarRating from '../components/StarRating.vue'
import { finishOrder, finishSubOrder, getOrder, pageOrders, pageSoldSubOrders } from '../api/order'
import { createPay, getAlipayReady, mockPay, openAlipayCashier, queryPay } from '../api/pay'
import { pageMyComments, submitComment } from '../api/comment'
import {
  FULFILL_FINISHABLE_STATUSES,
  FULFILL_STATUS_OPTIONS,
  ORDER_STATUS_OPTIONS,
  formatDistance,
  fulfillStatusMeta,
  orderStatusMeta
} from '../utils/constants'
import { formatDateTime, formatPrice } from '../utils/format'
import { toast, toastError } from '../utils/toast'

/** 评分对应的文案，纯粹为了引导用户理解 1~5 分的差别 */
const SCORE_TEXT = {
  1: '非常不满意',
  2: '不太满意',
  3: '一般',
  4: '满意',
  5: '非常满意'
}

/** 父单是否可确认完成：优先用后端给的 finishable，兜底按本地枚举判断 */
function isFinishable(order) {
  if (typeof order?.finishable === 'boolean') return order.finishable
  return order?.orderStatus === 'PAID'
}

/** 某个子单当前能不能确认完成 */
function canFinishSub(order, sub) {
  if (!isFinishable(order)) return false
  return FULFILL_FINISHABLE_STATUSES.includes(sub?.fulfillStatus)
}

const isSellerTab = ref(false)

const rows = ref([])
const soldRows = ref([])
const loading = ref(false)
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const query = reactive({ status: '', fulfillStatus: '' })

const payingNo = ref('')
const mockingNo = ref('')
const queryingNo = ref('')
/** 支付宝沙箱是否可用：false 时只显示「模拟支付」 */
const alipayReady = ref(false)
const finishingNo = ref('')

const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref(null)

/* ---------------- 评价 ---------------- */
const commentVisible = ref(false)
const commentTarget = ref(null)
const commentScore = ref(5)
const commentContent = ref('')
const commentAnonymous = ref(false)
const submittingComment = ref(false)

/**
 * 已评价的子单集合，key = orderNo + '|' + sellerUserId。
 *
 * 为什么不给每条子单额外调一个接口：/comment/my 一次就能把我写过的评价都拿回来，
 * 十几条的量级完全够用，而且能同时覆盖「刚提交完要立刻变已评价」这个场景。
 * 判重键必须带 sellerUserId —— 一单多卖家时每个服务商各能评一次。
 */
const evaluatedKeys = ref(new Set())

function evaluateKey(orderNo, sellerUserId) {
  return `${orderNo}|${sellerUserId}`
}

function isEvaluated(order, sub) {
  return evaluatedKeys.value.has(evaluateKey(order.orderNo, sub.sellerUserId))
}

/** 能评价的前提：子单已完成（后端还会再校验一次，这里只是别让用户白点） */
function canComment(order, sub) {
  if (sub.fulfillStatus !== 'FINISHED') return false
  return !isEvaluated(order, sub)
}

async function loadMyComments() {
  try {
    const data = await pageMyComments({ pageNum: 1, pageSize: 50 })
    const keys = new Set()
    ;(data?.records ?? []).forEach((c) => {
      if (c.orderNo && c.sellerUserId) keys.add(evaluateKey(c.orderNo, c.sellerUserId))
    })
    evaluatedKeys.value = keys
  } catch {
    // 拉不到就当作"都没评价过"：点进去后端会挡住重复提交，不会产生脏数据
  }
}

function openComment(order, sub) {
  commentTarget.value = { orderNo: order.orderNo, sub }
  commentScore.value = 5
  commentContent.value = ''
  commentAnonymous.value = false
  commentVisible.value = true
}

async function submitCommentForm() {
  if (!commentScore.value) {
    toast.warn('请打分')
    return
  }
  submittingComment.value = true
  try {
    await submitComment({
      orderNo: commentTarget.value.orderNo,
      sellerUserId: commentTarget.value.sub.sellerUserId,
      score: commentScore.value,
      commentContent: commentContent.value || null,
      isAnonymous: commentAnonymous.value ? 1 : 0
    })
    toast.success('评价已提交，感谢反馈')
    commentVisible.value = false
    // 立刻刷新已评价集合，按钮变成「已评价」
    await loadMyComments()
  } catch (e) {
    toastError(e, '评价提交失败')
  } finally {
    submittingComment.value = false
  }
}

async function load() {
  loading.value = true
  try {
    if (isSellerTab.value) {
      const data = await pageSoldSubOrders({
        pageNum: pageNum.value,
        pageSize: pageSize.value,
        fulfillStatus: query.fulfillStatus || undefined
      })
      soldRows.value = data?.records ?? []
      total.value = Number(data?.total ?? 0)
    } else {
      const data = await pageOrders({
        pageNum: pageNum.value,
        pageSize: pageSize.value,
        status: query.status || undefined
      })
      rows.value = data?.records ?? []
      total.value = Number(data?.total ?? 0)
    }
  } catch (e) {
    rows.value = []
    soldRows.value = []
    total.value = 0
    toastError(e, '订单列表加载失败')
  } finally {
    loading.value = false
  }
}

function switchTab(seller) {
  if (isSellerTab.value === seller) return
  isSellerTab.value = seller
  pageNum.value = 1
  total.value = 0
  load()
}

function search() {
  pageNum.value = 1
  load()
}

function onPageChange(page, size) {
  pageNum.value = page
  if (size) pageSize.value = size
  load()
}

/**
 * 模拟支付。
 *
 * 后端走的是和支付宝同一套状态流转（订单标支付中 -> 写支付流水 -> 投递支付结果），
 * 只是跳过支付宝下单与验签，所以订单状态、流水、日志和真实支付完全一致。
 */
async function payMock(row) {
  mockingNo.value = row.orderNo
  try {
    await mockPay(row.orderNo)
    toast.success('支付成功（模拟支付）')
    await load()
  } catch (e) {
    toastError(e, '模拟支付失败')
  } finally {
    mockingNo.value = ''
  }
}

async function payAlipay(row) {
  payingNo.value = row.orderNo
  try {
    const payVo = await createPay(row.orderNo)
    if (!openAlipayCashier(payVo)) {
      toast.error('未能打开支付宝收银台，请稍后重试')
      return
    }
    toast.info('已打开支付宝收银台；支付完成后可回来点「查询支付结果」')
  } catch (e) {
    toastError(e, '发起支付失败')
  } finally {
    payingNo.value = ''
  }
}

async function queryResult(row) {
  queryingNo.value = row.orderNo
  try {
    const result = await queryPay({ orderNo: row.orderNo })
    if (result?.paid) {
      toast.success('支付宝确认已支付，订单状态会由 MQ 异步更新，请稍候刷新')
      // 给消费端一点时间再刷新，通常 1 秒内就更新完了
      setTimeout(load, 800)
    } else {
      toast.warn(`尚未支付成功（支付宝状态：${result?.tradeStatus ?? '未知'}）`)
    }
  } catch (e) {
    toastError(e, '查询支付结果失败')
  } finally {
    queryingNo.value = ''
  }
}

async function confirmFinish(row) {
  if (!window.confirm(`确认订单「${row.orderNo}」全部完成？所有子单会一起结单，不可撤销。`)) {
    return
  }
  finishingNo.value = row.orderNo
  try {
    await finishOrder(row.orderNo)
    toast.success('已确认全部完成')
    await refreshAfterFinish()
  } catch (e) {
    toastError(e, '确认完成失败')
  } finally {
    finishingNo.value = ''
  }
}

async function confirmFinishSub(sub, fromDetail = false) {
  if (!window.confirm(`确认子单「${sub.subOrderNo}」已完成？不可撤销。`)) {
    return
  }
  finishingNo.value = sub.subOrderNo
  try {
    await finishSubOrder(sub.subOrderNo)
    toast.success('已确认该子单完成')
    await refreshAfterFinish({ fromDetail, orderNo: sub.orderNo })
  } catch (e) {
    toastError(e, '确认完成失败')
  } finally {
    finishingNo.value = ''
  }
}

/** 确认完成之后：列表要刷新，详情弹窗如果开着也要重新拉一次（父单可能刚流转到 FINISHED） */
async function refreshAfterFinish({ fromDetail = false, orderNo } = {}) {
  if (fromDetail && orderNo) {
    try {
      detail.value = await getOrder(orderNo)
    } catch {
      /* 详情刷新失败不影响列表 */
    }
  }
  await load()
}

async function openDetail(row) {
  await openDetailByNo(row.orderNo)
}

async function openDetailByNo(orderNo) {
  detailVisible.value = true
  detailLoading.value = true
  detail.value = null
  try {
    detail.value = await getOrder(orderNo)
  } catch (e) {
    toastError(e, '订单详情加载失败')
    detailVisible.value = false
  } finally {
    detailLoading.value = false
  }
}

onMounted(() => {
  load()
  loadMyComments()
  // 探测支付宝沙箱是否可用；失败就当作不可用（只保留模拟支付入口）
  getAlipayReady()
    .then((ready) => {
      alipayReady.value = Boolean(ready)
    })
    .catch(() => {
      alipayReady.value = false
    })
})
</script>

<style scoped>
.order-card {
  border: 1px solid var(--line);
  border-radius: 0;
  background: #fff;
  padding: 12px 16px;
}

.order-card__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
  padding-bottom: 10px;
  border-bottom: 1px dashed var(--line);
}

.order-card__no {
  font-size: 13px;
  color: var(--ink-soft);
}

.order-card__items {
  padding: 8px 0 4px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.order-item {
  display: grid;
  grid-template-columns: 1fr 140px 110px;
  gap: 10px;
  font-size: 13px;
  align-items: center;
}

.order-item__title {
  font-weight: 550;
}

.order-card__foot {
  border-top: 1px dashed var(--line);
  padding-top: 10px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
}

.suborder-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 10px 0 4px;
}

.suborder {
  border: 1px dashed var(--line);
  border-radius: 0;
  padding: 8px 12px;
  background: #fcfcfd;
}

.suborder__head {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.suborder__no {
  font-size: 12.5px;
  color: var(--ink-soft);
}

.addr-line {
  font-size: 12.5px;
  color: var(--ink-soft);
  padding-top: 6px;
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
  align-items: baseline;
}

.addr-block {
  margin-top: 14px;
  padding: 10px 12px;
  border: 1px solid var(--line);
  border-radius: 0;
  background: #fafbfc;
  font-size: 13px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.addr-block__title {
  font-weight: 600;
  font-size: 13px;
  margin-bottom: 2px;
}

.detail-sub {
  border: 1px solid var(--line);
  border-radius: 0;
  padding: 10px 12px;
  margin-bottom: 10px;
}

.timeline {
  margin: 0;
  padding: 0 0 0 4px;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 8px;
  font-size: 13px;
}

.timeline li {
  display: flex;
  gap: 10px;
  align-items: baseline;
}

.timeline__time {
  color: var(--ink-mute);
  font-size: 12px;
  white-space: nowrap;
  min-width: 132px;
}
</style>
