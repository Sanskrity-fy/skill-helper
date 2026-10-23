<template>
  <div class="stack">
    <section class="card">
      <div class="card__head">
        <div>
          <h2 class="card__title">我的订单</h2>
          <p class="card__desc">
            对应 GET /order/page。状态取值对齐后端 OrderStatusEnum：
            1 待支付 / 2 支付中 / 3 已支付 / 4 支付失败 / 5 交易完成
          </p>
        </div>
        <div class="row">
          <button class="btn btn--ghost btn--sm" :disabled="loading" @click="load">
            {{ loading ? '刷新中…' : '刷新' }}
          </button>
        </div>
      </div>

      <div class="row" style="margin-bottom: 14px">
        <select v-model="query.status" class="select input--inline" @change="search">
          <option value="">全部状态</option>
          <option v-for="opt in ORDER_STATUS_OPTIONS" :key="opt.value" :value="String(opt.value)">
            {{ opt.label }}
          </option>
        </select>
      </div>

      <div v-if="loading" class="loading">加载中…</div>
      <div v-else-if="!rows.length" class="empty">
        还没有订单。去<RouterLink to="/market">技能市场</RouterLink>挑一个技能下单吧。
      </div>
      <div v-else class="stack" style="gap: 12px">
        <article v-for="row in rows" :key="row.orderNo" class="order-card">
          <header class="order-card__head">
            <div class="row" style="gap: 10px">
              <code class="order-card__no">{{ row.orderNo }}</code>
              <span class="tag" :class="`tag--${orderStatusMeta(row.orderStatus).tone}`">
                {{ orderStatusMeta(row.orderStatus).label }}
              </span>
            </div>
            <span class="cell-mute" style="font-size: 12px">下单 {{ formatDateTime(row.createTime) }}</span>
          </header>

          <div class="order-card__items">
            <div v-for="item in row.items" :key="item.skillId" class="order-item">
              <span class="order-item__title">{{ item.skillTitle }}</span>
              <span class="cell-mute">{{ formatPrice(item.skillPrice) }} × {{ item.num }}</span>
              <span class="cell-strong">{{ formatPrice(item.subtotal) }}</span>
            </div>
          </div>

          <footer class="order-card__foot">
            <div class="cell-mute" style="font-size: 12.5px">
              实付 <b style="color: var(--danger); font-size: 15px">{{ formatPrice(row.payAmount) }}</b>
              <span v-if="row.payTime"> · 支付于 {{ formatDateTime(row.payTime) }}</span>
              <span v-if="row.finishTime"> · 完成于 {{ formatDateTime(row.finishTime) }}</span>
            </div>
            <div class="row" style="gap: 8px">
              <button class="btn--link" @click="openDetail(row)">详情</button>
              <template v-if="ORDER_PAYABLE_STATUSES.includes(row.orderStatus)">
                <button class="btn btn--sm" :disabled="payingNo === row.orderNo" @click="pay(row)">
                  {{ payingNo === row.orderNo ? '跳转中…' : '去支付' }}
                </button>
                <button class="btn--link" :disabled="queryingNo === row.orderNo" @click="queryResult(row)">
                  {{ queryingNo === row.orderNo ? '查询中…' : '查询支付结果' }}
                </button>
              </template>
              <button
                v-else-if="row.orderStatus === 3"
                class="btn btn--sm btn--ok"
                :disabled="finishingNo === row.orderNo"
                @click="confirmFinish(row)"
              >
                {{ finishingNo === row.orderNo ? '提交中…' : '确认完成' }}
              </button>
            </div>
          </footer>
        </article>
      </div>

      <PaginationBar :page-num="pageNum" :page-size="pageSize" :total="total" @change="onPageChange" />
    </section>

    <AppModal v-model="detailVisible" :title="`订单详情 ${detail?.orderNo ?? ''}`" width="640px">
      <div v-if="detailLoading" class="loading">加载中…</div>
      <template v-else-if="detail">
        <div class="grid grid--2" style="gap: 0 18px">
          <dl class="kv">
            <dt>订单号</dt>
            <dd>{{ detail.orderNo }}</dd>
            <dt>状态</dt>
            <dd>
              <span class="tag" :class="`tag--${orderStatusMeta(detail.orderStatus).tone}`">
                {{ detail.statusDesc }}
              </span>
            </dd>
            <dt>买家 ID</dt>
            <dd>{{ detail.buyerUserId }}</dd>
            <dt>卖家 ID</dt>
            <dd>{{ detail.sellerUserId }}</dd>
          </dl>
          <dl class="kv">
            <dt>订单金额</dt>
            <dd>{{ formatPrice(detail.totalAmount) }}</dd>
            <dt>实付金额</dt>
            <dd class="cell-strong">{{ formatPrice(detail.payAmount) }}</dd>
            <dt>创建时间</dt>
            <dd>{{ formatDateTime(detail.createTime) }}</dd>
            <dt>备注</dt>
            <dd>{{ detail.remark || '-' }}</dd>
          </dl>
        </div>

        <h3 class="card__title" style="margin: 16px 0 8px">明细</h3>
        <div class="table-wrap">
          <table class="data">
            <thead>
              <tr>
                <th>技能</th>
                <th style="width: 120px">单价</th>
                <th style="width: 80px">份数</th>
                <th style="width: 120px">小计</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in detail.items" :key="item.skillId">
                <td>{{ item.skillTitle }}</td>
                <td>{{ formatPrice(item.skillPrice) }}</td>
                <td>{{ item.num }}</td>
                <td class="cell-strong">{{ formatPrice(item.subtotal) }}</td>
              </tr>
            </tbody>
          </table>
        </div>

        <h3 class="card__title" style="margin: 16px 0 8px">状态流水</h3>
        <div v-if="!detail.logs?.length" class="empty" style="padding: 12px">暂无流水</div>
        <ul v-else class="timeline">
          <li v-for="(log, index) in detail.logs" :key="index">
            <span class="timeline__time">{{ formatDateTime(log.createTime) }}</span>
            <span class="timeline__desc">
              {{ log.operateDesc }}
              <span class="cell-mute">
                （{{ log.beforeStatus == null ? '—' : statusLabel(log.beforeStatus) }}
                → {{ statusLabel(log.afterStatus) }}）
              </span>
            </span>
          </li>
        </ul>
      </template>
      <template #footer>
        <button class="btn btn--ghost" @click="detailVisible = false">关闭</button>
      </template>
    </AppModal>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { RouterLink } from 'vue-router'
import AppModal from '../components/AppModal.vue'
import PaginationBar from '../components/PaginationBar.vue'
import { finishOrder, getOrder, pageOrders } from '../api/order'
import { createPay, openAlipayCashier, queryPay } from '../api/pay'
import { ORDER_PAYABLE_STATUSES, ORDER_STATUS_OPTIONS, orderStatusMeta } from '../utils/constants'
import { formatDateTime, formatPrice } from '../utils/format'
import { toast, toastError } from '../utils/toast'

const rows = ref([])
const loading = ref(false)
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const query = reactive({ status: '' })

const payingNo = ref('')
const queryingNo = ref('')
const finishingNo = ref('')

const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref(null)

function statusLabel(code) {
  return orderStatusMeta(code).label
}

async function load() {
  loading.value = true
  try {
    const data = await pageOrders({
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      status: query.status || undefined
    })
    rows.value = data?.records ?? []
    total.value = Number(data?.total ?? 0)
  } catch (e) {
    rows.value = []
    total.value = 0
    toastError(e, '订单列表加载失败')
  } finally {
    loading.value = false
  }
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

async function pay(row) {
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
  if (!window.confirm(`确认订单「${row.orderNo}」已完成？确认后订单状态变为「交易完成」，不可撤销。`)) {
    return
  }
  finishingNo.value = row.orderNo
  try {
    await finishOrder(row.orderNo)
    toast.success('已确认完成')
    load()
  } catch (e) {
    toastError(e, '确认完成失败')
  } finally {
    finishingNo.value = ''
  }
}

async function openDetail(row) {
  detailVisible.value = true
  detailLoading.value = true
  detail.value = null
  try {
    detail.value = await getOrder(row.orderNo)
  } catch (e) {
    toastError(e, '订单详情加载失败')
    detailVisible.value = false
  } finally {
    detailLoading.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.order-card {
  border: 1px solid var(--line);
  border-radius: 12px;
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
  padding: 10px 0 4px;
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
