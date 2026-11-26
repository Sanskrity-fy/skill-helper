<template>
  <div class="card" style="max-width: 640px; margin: 30px auto">
    <div style="text-align: center">
      <div style="font-size: 42px">{{ stateIcon }}</div>
      <h2 class="card__title" style="margin-top: 8px">{{ stateTitle }}</h2>
      <p class="card__desc" style="margin-top: 6px">{{ stateDesc }}</p>
    </div>

    <dl class="kv" style="margin-top: 20px">
      <dt>支付流水号</dt>
      <dd><code>{{ outTradeNo || '-' }}</code></dd>
      <dt>支付宝交易号</dt>
      <dd><code>{{ tradeNo || '-' }}</code></dd>
      <dt>支付状态</dt>
      <dd>
        <span v-if="result" class="tag" :class="result.paid ? 'tag--ok' : 'tag--warn'">
          {{ result.payStatusDesc || '未知' }}
        </span>
        <span v-else class="cell-mute">—</span>
      </dd>
      <dt>支付宝状态</dt>
      <dd><code>{{ result?.tradeStatus || '—' }}</code></dd>
      <dt>订单号</dt>
      <dd><code>{{ orderNo || '（点「查看订单」按流水号反查）' }}</code></dd>
    </dl>

    <div v-if="attempt > 0 && !paid" class="alert alert--info" style="margin-top: 14px">
      已自动查询 {{ attempt }} 次，暂未拿到「支付成功」。
      支付宝返回后会先落到本页，如果这时异步通知还没处理完，多等几秒再点一次「再查一次」即可。
    </div>

    <div v-if="paid" class="alert alert--ok" style="margin-top: 14px">
      支付宝已确认收款。订单状态由 skill-pay 投递 MQ、skill-order 异步更新，
      通常 1 秒内完成；如果订单页仍显示「支付中」，稍后刷新即可。
    </div>

    <div class="row" style="justify-content: center; margin-top: 20px">
      <button class="btn btn--ghost" :disabled="checking" @click="check">
        {{ checking ? '查询中…' : '再查一次' }}
      </button>
      <button class="btn" @click="goOrders">查看我的订单</button>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { queryPay } from '../api/pay'
import { toastError } from '../utils/toast'

const route = useRoute()
const router = useRouter()

/** 支付宝同步跳转（return_url）会把交易参数拼在 URL 上 */
const outTradeNo = ref(typeof route.query.out_trade_no === 'string' ? route.query.out_trade_no : '')
const tradeNo = ref(typeof route.query.trade_no === 'string' ? route.query.trade_no : '')
const orderNo = ref(
  typeof route.query.orderNo === 'string'
    ? route.query.orderNo
    : // out_trade_no 的格式是 orderNo_时间戳，后端也存了 order_no，这里只做展示兜底
      (outTradeNo.value || '').split('_')[0] || ''
)

const checking = ref(false)
const result = ref(null)
const attempt = ref(0)
const paid = computed(() => Boolean(result.value?.paid))

const stateIcon = computed(() => {
  if (!outTradeNo.value) return '❓'
  if (paid.value) return '✅'
  return checking.value ? '···' : ''
})

const stateTitle = computed(() => {
  if (!outTradeNo.value) return '没有拿到支付流水号'
  if (paid.value) return '支付成功'
  return checking.value ? '正在向支付宝确认…' : '暂未确认支付成功'
})

const stateDesc = computed(() => {
  if (!outTradeNo.value) {
    return '本页需要支付宝跳转时带上的 out_trade_no 参数；直接访问是拿不到的。'
  }
  if (paid.value) return '已收到支付宝的成功结果，订单状态即将异步更新。'
  return '如果你刚刚完成了付款，可能是异步通知还没到，点「再查一次」主动确认。'
})

async function check() {
  if (!outTradeNo.value) return
  checking.value = true
  attempt.value += 1
  try {
    result.value = await queryPay({ outTradeNo: outTradeNo.value })
    if (result.value?.orderNo) orderNo.value = result.value.orderNo
    if (result.value?.tradeNo) tradeNo.value = result.value.tradeNo
  } catch (e) {
    toastError(e, '查询支付结果失败')
  } finally {
    checking.value = false
  }
}

function goOrders() {
  router.push('/orders')
}

onMounted(async () => {
  if (!outTradeNo.value) return
  // 自动重试几次：从支付宝跳回来时，异步通知可能还在路上
  for (let i = 0; i < 4; i += 1) {
    await check()
    if (paid.value) break
    await new Promise((resolve) => setTimeout(resolve, 1500))
  }
})
</script>
