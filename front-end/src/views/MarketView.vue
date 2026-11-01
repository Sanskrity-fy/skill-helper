<template>
  <div class="stack">
    <section class="card">
      <div class="card__head">
        <div>
          <h2 class="card__title">技能市场</h2>
          <p class="card__desc">
            对应 GET /service/skill/market/page：只展示<b>已上架</b>且<b>类目启用</b>的技能，
            每张卡带类目、价格、交付周期、销量、评分，以及卖家昵称与<b>已脱敏</b>的手机号
          </p>
        </div>
        <div class="row">
          <button class="btn btn--ghost btn--sm" :disabled="loading" @click="load">
            {{ loading ? '刷新中…' : '刷新' }}
          </button>
        </div>
      </div>

      <div class="row" style="margin-bottom: 16px">
        <select v-model="query.categoryId" class="select input--inline">
          <option value="">全部类目</option>
          <option v-for="cat in categories" :key="cat.id" :value="String(cat.id)">
            {{ cat.categoryName }}
          </option>
        </select>
        <select v-model="query.sort" class="select input--inline">
          <option value="">默认排序（最新）</option>
          <option value="priceAsc">价格从低到高</option>
          <option value="priceDesc">价格从高到低</option>
          <option value="salesDesc">销量优先</option>
          <option value="ratingDesc">评分优先</option>
        </select>
        <input
          v-model.trim="query.keyword"
          class="input input--inline"
          placeholder="搜索标题或服务描述"
          style="min-width: 220px"
          @keyup.enter="search"
        />
        <button class="btn btn--ghost" @click="search">查询</button>
        <button class="btn btn--link" @click="reset">重置</button>
      </div>

      <div v-if="loading" class="loading">加载中…</div>
      <div v-else-if="!rows.length" class="empty">没有符合条件的技能（可能都还没审核上架）</div>
      <div v-else class="market-grid">
        <article v-for="row in rows" :key="row.id" class="skill-card">
          <div class="skill-card__cover">
            <img v-if="row.coverImg" :src="row.coverImg" :alt="row.skillTitle" />
            <span v-else class="skill-card__cover-empty">无封面</span>
          </div>

          <div class="skill-card__body">
            <div class="row" style="justify-content: space-between; gap: 8px">
              <h3 class="skill-card__title">{{ row.skillTitle }}</h3>
              <span class="skill-card__price">{{ formatPrice(row.price) }}</span>
            </div>

            <div class="row" style="gap: 6px; margin: 6px 0">
              <span class="tag tag--info">{{ row.categoryName || '未分类' }}</span>
              <span v-if="row.deliverCycle" class="tag tag--ok">{{ row.deliverCycle }} 天交付</span>
              <span class="tag tag--muted">已售 {{ row.salesCount ?? 0 }}</span>
            </div>

            <!-- 评分是排序依据之一，卡片上必须能看到，否则用户没法判断排序有没有生效 -->
            <div class="row" style="gap: 6px">
              <StarRating :model-value="row.ratingAvg" read-only show-value />
              <span class="cell-mute" style="font-size: 12px">
                {{ row.ratingCount ? `（${row.ratingCount} 条评价）` : '暂无评价' }}
              </span>
            </div>

            <p class="skill-card__desc">{{ row.skillDesc || '暂无技能描述' }}</p>

            <dl class="skill-card__meta">
              <dt>卖家</dt>
              <dd>{{ row.sellerNickname || `用户${row.sellerUserId}` }}</dd>
              <dt>联系</dt>
              <dd>
                {{ row.sellerPhone || '卖家未填写' }}
                <span class="tag tag--muted" style="font-size: 10.5px; margin-left: 4px">已脱敏</span>
              </dd>
              <dt>服务地址</dt>
              <dd>{{ row.sellerAddress || '卖家未设置默认地址' }}</dd>
            </dl>
          </div>

          <footer class="skill-card__foot">
            <span class="cell-mute" style="font-size: 12px">
              更新于 {{ formatDateTime(row.updateTime) }}
            </span>
            <div class="row" style="gap: 6px">
              <RouterLink :to="`/skill/${row.id}`" class="btn btn--ghost btn--sm">详情</RouterLink>
              <button class="btn btn--sm" @click="openBuy(row)">购买</button>
            </div>
          </footer>
        </article>
      </div>

      <PaginationBar
        :page-num="pageNum"
        :page-size="pageSize"
        :total="total"
        :size-options="[12, 24, 48]"
        @change="onPageChange"
      />
    </section>

    <!-- 下单弹窗：选份数 -> 生成订单 -> 去支付 -->
    <AppModal v-model="buyVisible" :title="buyStep === 'confirm' ? '确认下单' : '订单已创建'" width="520px">
      <template v-if="buyStep === 'confirm'">
        <div v-if="currentSkill" class="stack" style="gap: 10px">
          <div class="row" style="justify-content: space-between">
            <b>{{ currentSkill.skillTitle }}</b>
            <span class="skill-card__price">{{ formatPrice(currentSkill.price) }}</span>
          </div>
          <div class="cell-mute" style="font-size: 12.5px">
            类目：{{ currentSkill.categoryName || '未分类' }} · 卖家 {{ currentSkill.sellerPhone || '未填写手机号' }}
          </div>

          <div class="field" style="margin-bottom: 0">
            <label class="field__label">购买份数</label>
            <div class="row">
              <button class="btn btn--ghost btn--sm" :disabled="num <= 1" @click="num -= 1">−</button>
              <input v-model.number="num" class="input" style="width: 90px; text-align: center" inputmode="numeric" />
              <button class="btn btn--ghost btn--sm" :disabled="num >= 99" @click="num += 1">＋</button>
              <span class="cell-mute">1 ~ 99 份</span>
            </div>
          </div>

          <div class="field" style="margin-bottom: 0">
            <label class="field__label">买家备注</label>
            <textarea v-model.trim="remark" class="textarea" maxlength="500" placeholder="可选，如交付时间要求" style="min-height: 64px"></textarea>
          </div>

          <!--
            下单必须选收货地址：后端 /order/create 需要 addressId。
            只传 id、不传地址文本 —— 服务端会按 (当前登录用户, addressId) 取权威数据做快照。
          -->
          <div class="field" style="margin-bottom: 0">
            <label class="field__label">收货地址 <span class="cell-mute">（必选）</span></label>
            <select
              v-if="addresses.length"
              v-model="addressId"
              class="select input--inline"
              style="width: 100%"
            >
              <option v-for="a in addresses" :key="a.id" :value="a.id">
                {{ a.isDefault === 1 ? '【默认】' : '' }}{{ a.contactName }} {{ a.contactPhone }} ·
                {{ addressText(a) }}
              </option>
            </select>
            <div v-else class="alert alert--warn" style="margin-top: 6px">
              你还没有收货地址，请先到
              <RouterLink to="/address">地址页</RouterLink>
              新增一条再下单。
            </div>
            <div
              v-if="addresses.length"
              class="cell-mute"
              style="font-size: 12px; margin-top: 4px"
            >
              订单会保存该地址的快照，之后改地址簿不影响历史订单。
            </div>
          </div>

          <div class="alert alert--info">
            合计：<b>{{ formatPrice(subtotal) }}</b>
            （金额由服务端按技能当前价格计算，前端显示仅供参考，
            <code>t_order_item</code> 会保存下单时的价格快照）
          </div>
        </div>
      </template>

      <template v-else>
        <div class="stack" style="gap: 10px">
          <div class="alert alert--ok">
            订单已创建：<code>{{ createdOrderNo }}</code><br />
            状态为「待支付」，现在可以跳转支付宝沙箱付款。
          </div>
          <p class="card__desc" style="margin: 0">
            支付完成后可由支付宝通知异步改状态；本地开发收不到异步通知时，
            从支付宝跳回来的页面会主动向支付宝查询一次结果。
          </p>
        </div>
      </template>

      <template #footer>
        <template v-if="buyStep === 'confirm'">
          <button class="btn btn--ghost" @click="buyVisible = false">取消</button>
          <button
            class="btn"
            :disabled="submitting || !addressId"
            @click="submitOrder"
          >
            {{ submitting ? '提交中…' : '确认下单' }}
          </button>
        </template>
        <template v-else>
          <button class="btn btn--ghost" @click="goOrders">稍后支付</button>
          <button class="btn" :disabled="paying" @click="payNow">
            {{ paying ? '跳转中…' : '去支付宝支付' }}
          </button>
        </template>
      </template>
    </AppModal>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import AppModal from '../components/AppModal.vue'
import PaginationBar from '../components/PaginationBar.vue'
import StarRating from '../components/StarRating.vue'
import { listEnabledCategories } from '../api/category'
import { pageMarketSkills } from '../api/skill'
import { createOrder } from '../api/order'
import { listAddresses } from '../api/address'
import { createPay, openAlipayCashier } from '../api/pay'
import { formatDateTime, formatPrice } from '../utils/format'
import { toast, toastError } from '../utils/toast'

const router = useRouter()

const rows = ref([])
const categories = ref([])
const loading = ref(false)
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(12)
const query = reactive({ categoryId: '', keyword: '', sort: '' })

const buyVisible = ref(false)
const buyStep = ref('confirm')
const currentSkill = ref(null)
const num = ref(1)
const remark = ref('')
const submitting = ref(false)
const paying = ref(false)
const createdOrderNo = ref('')

/** 我的收货地址（下单必选一条；默认地址排第一，所以直接选第一项） */
const addresses = ref([])
const addressId = ref('')

function addressText(a) {
  if (!a) return ''
  return [a.province, a.city, a.district, a.detailAddress].filter(Boolean).join(' ')
}

async function loadAddresses() {
  try {
    addresses.value = (await listAddresses()) ?? []
    // 有地址就默认选第一条（后端保证默认地址排最前）
    if (!addressId.value && addresses.value.length) {
      addressId.value = addresses.value[0].id
    }
  } catch (e) {
    addresses.value = []
    toastError(e, '收货地址加载失败')
  }
}

const subtotal = computed(() => {
  const price = Number(currentSkill.value?.price ?? 0)
  const count = Number(num.value) || 0
  return (price * count).toFixed(2)
})

async function loadCategories() {
  try {
    categories.value = (await listEnabledCategories()) ?? []
  } catch (e) {
    toastError(e, '类目列表加载失败')
  }
}

async function load() {
  loading.value = true
  try {
    const data = await pageMarketSkills({
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      categoryId: query.categoryId || undefined,
      keyword: query.keyword || undefined,
      sort: query.sort || undefined
    })
    rows.value = data?.records ?? []
    total.value = Number(data?.total ?? 0)
  } catch (e) {
    rows.value = []
    total.value = 0
    toastError(e, '技能市场加载失败')
  } finally {
    loading.value = false
  }
}

function search() {
  pageNum.value = 1
  load()
}

function reset() {
  query.categoryId = ''
  query.keyword = ''
  query.sort = ''
  search()
}

function onPageChange(page, size) {
  pageNum.value = page
  if (size) pageSize.value = size
  load()
}

function openBuy(skill) {
  currentSkill.value = skill
  num.value = 1
  remark.value = ''
  buyStep.value = 'confirm'
  createdOrderNo.value = ''
  buyVisible.value = true
  // 每次打开都刷新一次地址：用户可能刚在地址页新增/换了默认地址
  loadAddresses()
}

async function submitOrder() {
  const count = Number(num.value)
  if (!Number.isInteger(count) || count < 1 || count > 99) {
    toast.warn('购买份数必须是 1~99 的整数')
    return
  }
  if (!addressId.value) {
    toast.warn('请先选择收货地址')
    return
  }
  submitting.value = true
  try {
    const orderNo = await createOrder({
      items: [{ skillId: currentSkill.value.id, num: count }],
      addressId: addressId.value,
      remark: remark.value || null
    })
    createdOrderNo.value = orderNo
    buyStep.value = 'created'
    toast.success('订单已创建')
  } catch (e) {
    toastError(e, '下单失败')
  } finally {
    submitting.value = false
  }
}

async function payNow() {
  paying.value = true
  try {
    const payVo = await createPay(createdOrderNo.value)
    const ok = openAlipayCashier(payVo)
    if (!ok) {
      toast.error('未能打开支付宝收银台，请到「我的订单」里重试')
      return
    }
    buyVisible.value = false
    // 收银台一般是新窗口，这里顺手给个提示；支付结果页/订单页都能兜住
    toast.info('已打开支付宝收银台，支付完成后请回到「我的订单」确认状态')
  } catch (e) {
    toastError(e, '发起支付失败')
  } finally {
    paying.value = false
  }
}

function goOrders() {
  buyVisible.value = false
  router.push('/orders')
}

onMounted(() => {
  loadCategories()
  loadAddresses()
  load()
})
</script>

<style scoped>
.market-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(288px, 1fr));
  gap: 16px;
}

.skill-card {
  border: 1px solid var(--line);
  border-radius: 14px;
  background: #fff;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  transition: box-shadow 0.15s, border-color 0.15s;
}

.skill-card:hover {
  box-shadow: var(--shadow-md);
  border-color: #cfdaf6;
}

.skill-card__cover {
  height: 150px;
  background: linear-gradient(135deg, #eef3ff, #f7f9ff);
  display: grid;
  place-items: center;
  overflow: hidden;
}

.skill-card__cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.skill-card__cover-empty {
  color: var(--ink-mute);
  font-size: 12px;
}

.skill-card__body {
  padding: 12px 14px 6px;
  flex: 1;
}

.skill-card__title {
  font-size: 14.5px;
  line-height: 1.4;
  margin: 0;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.skill-card__price {
  color: var(--danger);
  font-weight: 700;
  font-size: 15px;
  white-space: nowrap;
}

.skill-card__desc {
  margin: 6px 0 8px;
  font-size: 12.5px;
  color: var(--ink-soft);
  line-height: 1.6;
  display: -webkit-box;
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.skill-card__meta {
  margin: 0;
  display: grid;
  grid-template-columns: 64px 1fr;
  gap: 2px 8px;
  font-size: 12px;
}

.skill-card__meta dt {
  color: var(--ink-mute);
}

.skill-card__meta dd {
  margin: 0;
  color: var(--ink);
  word-break: break-all;
}

.skill-card__foot {
  padding: 10px 14px;
  border-top: 1px dashed var(--line);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
</style>
