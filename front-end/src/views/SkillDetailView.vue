<template>
  <div class="stack">
    <div class="row" style="gap: 8px">
      <button class="btn btn--ghost btn--sm" @click="goBack">← 返回</button>
      <RouterLink to="/market" class="btn--link">技能市场</RouterLink>
    </div>

    <div v-if="loading" class="loading">加载中…</div>
    <div v-else-if="!skill" class="empty">技能不存在或已下架</div>

    <template v-else>
      <!-- ==================== 头部：封面 + 核心信息 ==================== -->
      <section class="card">
        <div class="detail-hero">
          <div class="detail-hero__cover">
            <img v-if="skill.coverImg" :src="skill.coverImg" :alt="skill.skillTitle" />
            <span v-else class="detail-hero__cover-empty">无封面</span>
          </div>

          <div class="detail-hero__info">
            <div class="row" style="gap: 8px; flex-wrap: wrap">
              <span class="tag tag--info">{{ skill.categoryName || '未分类' }}</span>
              <span class="tag">技能 ID {{ skill.id }}</span>
              <span v-if="skill.deliverCycle" class="tag tag--ok">{{ skill.deliverCycle }} 天交付</span>
            </div>

            <h2 class="detail-hero__title">{{ skill.skillTitle }}</h2>

            <div class="row" style="gap: 16px; flex-wrap: wrap">
              <span class="detail-hero__price">{{ formatPrice(skill.price) }}</span>
              <span class="detail-hero__stat">
                已售 <b>{{ skill.salesCount ?? 0 }}</b> 笔
              </span>
              <span class="detail-hero__stat">
                <StarRating :model-value="skill.ratingAvg" read-only show-value />
                <template v-if="skill.ratingCount">（{{ skill.ratingCount }} 条）</template>
                <template v-else>暂无评价</template>
              </span>
              <span class="detail-hero__stat">收藏 <b>{{ skill.favoriteCount ?? 0 }}</b></span>
            </div>

            <div class="row" style="gap: 10px; margin-top: 4px">
              <button class="btn" @click="openBuy">立即下单</button>
              <button class="btn btn--ghost" :disabled="consulting" @click="startConsult">
                {{ consulting ? '打开中…' : '💬 咨询服务商' }}
              </button>
              <button
                class="btn btn--ghost btn--fav"
                :class="{ 'btn--fav-on': favorited }"
                :disabled="favoriting"
                @click="onToggleFavorite"
              >
                {{ favorited ? '♥ 已收藏' : '♡ 收藏' }}
              </button>
            </div>

            <p class="cell-mute" style="font-size: 12px; margin: 0">
              手机号已脱敏：{{ skill.sellerPhoneMasked || '服务商未填写' }} ·
              请通过站内咨询联系，平台不提供站外交易
            </p>
          </div>
        </div>
      </section>

      <!-- ==================== 交付信息 ==================== -->
      <section class="card">
        <div class="card__head">
          <div>
            <h2 class="card__title">服务说明</h2>
            <p class="card__desc">对应 GET /service/skill/market/{id} 返回的交付三要素</p>
          </div>
        </div>

        <div class="grid grid--2" style="gap: 14px 22px">
          <dl class="kv">
            <dt>交付内容</dt>
            <dd>
              <ul v-if="deliverLines.length" class="deliver-list">
                <li v-for="(line, i) in deliverLines" :key="i">{{ line }}</li>
              </ul>
              <span v-else class="cell-mute">服务商未填写</span>
            </dd>
            <dt>交付标准</dt>
            <dd>{{ skill.deliverStandard || '服务商未填写' }}</dd>
            <dt>交付周期</dt>
            <dd>{{ skill.deliverCycle ? `${skill.deliverCycle} 天` : '服务商未填写' }}</dd>
          </dl>

          <dl class="kv">
            <dt>服务描述</dt>
            <dd style="white-space: pre-wrap">{{ skill.skillDesc || '服务商未填写' }}</dd>
          </dl>
        </div>
      </section>

      <!-- ==================== 服务商 ==================== -->
      <section class="card">
        <div class="card__head">
          <div>
            <h2 class="card__title">服务商</h2>
            <p class="card__desc">
              联系方式脱敏展示，避免站外交易；点右侧可查看 TA 的全部在售技能
            </p>
          </div>
          <RouterLink :to="`/seller/${skill.sellerUserId}`" class="btn btn--ghost btn--sm">
            查看服务商主页（{{ skill.sellerSkillCount ?? 0 }} 个在售技能）
          </RouterLink>
        </div>

        <div class="seller-row">
          <img v-if="skill.sellerAvatar" :src="skill.sellerAvatar" class="seller-row__avatar" alt="avatar" />
          <span v-else class="seller-row__avatar seller-row__avatar--text">
            {{ avatarLetter(skill.sellerNickname) }}
          </span>
          <div class="seller-row__meta">
            <b>{{ skill.sellerNickname || `用户${skill.sellerUserId}` }}</b>
            <small>
              综合评分 {{ skill.sellerRatingAvg != null ? formatScore(skill.sellerRatingAvg) : '暂无' }}
              <template v-if="skill.sellerFinishRate != null">
                · 完成率 {{ Number(skill.sellerFinishRate).toFixed(1) }}%
              </template>
              · 手机 {{ skill.sellerPhoneMasked || '未填写' }}
            </small>
          </div>
        </div>
      </section>

      <!-- ==================== 评价 ==================== -->
      <section class="card">
        <div class="card__head">
          <div>
            <h2 class="card__title">用户评价</h2>
            <p class="card__desc">
              只统计「正常展示」的评价；被平台屏蔽的评价不计入评分
            </p>
          </div>
          <div class="row" style="gap: 6px">
            <button
              class="btn btn--sm"
              :class="scoreFilter === '' ? '' : 'btn--ghost'"
              @click="setScoreFilter('')"
            >
              全部
            </button>
            <button
              v-for="n in [5, 4, 3, 2, 1]"
              :key="n"
              class="btn btn--sm"
              :class="scoreFilter === n ? '' : 'btn--ghost'"
              @click="setScoreFilter(n)"
            >
              {{ n }} 星
            </button>
          </div>
        </div>

        <!-- 评分分布：数据来自 /skill/{id}/stat -->
        <div class="stat-panel">
          <div class="stat-panel__left">
            <div class="stat-panel__score">{{ formatScore(stat.avgScore) }}</div>
            <StarRating :model-value="stat.avgScore" read-only />
            <div class="cell-mute" style="font-size: 12px">
              {{ stat.totalCount ?? 0 }} 条评价 ·
              好评率 {{ stat.positiveRate != null ? Number(stat.positiveRate).toFixed(1) : '0.0' }}%
            </div>
          </div>
          <div class="stat-panel__bars">
            <div v-for="(count, index) in distribution" :key="index" class="bar">
              <span class="bar__label">{{ index + 1 }} 星</span>
              <span class="bar__track">
                <span class="bar__fill" :style="{ width: barWidth(count) }"></span>
              </span>
              <span class="bar__count">{{ count }}</span>
            </div>
          </div>
        </div>

        <div v-if="commentsLoading" class="loading">加载中…</div>
        <div v-else-if="!comments.length" class="empty">
          {{ scoreFilter ? '这个星级还没有评价' : '还没有评价，成为第一个评价的人吧' }}
        </div>
        <div v-else class="comment-list">
          <article v-for="c in comments" :key="c.id" class="comment">
            <img v-if="c.fromUserAvatar" :src="c.fromUserAvatar" class="comment__avatar" alt="avatar" />
            <span v-else class="comment__avatar comment__avatar--text">
              {{ avatarLetter(c.fromUserNickname) }}
            </span>
            <div class="comment__body">
              <div class="row" style="gap: 8px; flex-wrap: wrap">
                <b>{{ c.fromUserNickname }}</b>
                <span v-if="c.isAnonymous === 1" class="tag tag--muted">匿名</span>
                <StarRating :model-value="c.score" read-only />
                <span class="cell-mute" style="font-size: 12px">{{ formatDateTime(c.createTime) }}</span>
              </div>
              <p class="comment__text">{{ c.commentContent || '该用户没有填写评价内容' }}</p>
              <div v-if="c.skillTitle" class="cell-mute" style="font-size: 12px">
                技能：{{ c.skillTitle }}
              </div>
              <div v-if="c.replyContent" class="comment__reply">
                <b>服务商回复：</b>{{ c.replyContent }}
              </div>
            </div>
          </article>
        </div>

        <PaginationBar
          :page-num="commentPage"
          :page-size="commentPageSize"
          :total="commentTotal"
          :size-options="[10, 20]"
          @change="onCommentPage"
        />
      </section>

      <!-- ==================== 下单弹窗 ==================== -->
      <AppModal v-model="buyVisible" title="确认下单" width="520px">
        <div class="stack" style="gap: 12px">
          <div class="row" style="justify-content: space-between">
            <b>{{ skill.skillTitle }}</b>
            <span style="color: var(--danger); font-weight: 700">{{ formatPrice(skill.price) }}</span>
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
            <textarea
              v-model.trim="remark"
              class="textarea"
              maxlength="500"
              placeholder="可选，如交付时间要求"
              style="min-height: 60px"
            ></textarea>
          </div>

          <!-- 只传 addressId：服务端按 (当前用户, addressId) 取权威地址做快照 -->
          <div class="field" style="margin-bottom: 0">
            <label class="field__label">收货地址 <span class="req">*</span></label>
            <select v-if="addresses.length" v-model="addressId" class="select">
              <option v-for="a in addresses" :key="a.id" :value="a.id">
                {{ a.isDefault === 1 ? '【默认】' : '' }}{{ a.contactName }} {{ a.contactPhone }} ·
                {{ addressText(a) }}
              </option>
            </select>
            <div v-else class="alert alert--warn" style="margin-top: 6px">
              你还没有收货地址，请先到 <RouterLink to="/address">地址页</RouterLink> 新增一条再下单。
            </div>
          </div>

          <div class="alert alert--info">
            合计 <b>{{ formatPrice(subtotal) }}</b>
            —— 金额由服务端按技能当前价格计算，前端显示仅供参考
          </div>
        </div>

        <template #footer>
          <button class="btn btn--ghost" @click="buyVisible = false">取消</button>
          <button class="btn" :disabled="submitting || !addressId" @click="submitOrder">
            {{ submitting ? '提交中…' : '确认下单' }}
          </button>
        </template>
      </AppModal>
    </template>
  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import AppModal from '../components/AppModal.vue'
import PaginationBar from '../components/PaginationBar.vue'
import StarRating from '../components/StarRating.vue'
import { getMarketDetail, placeOrder, toggleFavorite } from '../api/skill'
import { getSkillCommentStat, pageSkillComments } from '../api/comment'
import { openSession } from '../api/consult'
import { addressText, loadMyAddresses, validateNum } from '../utils/orderAssist'
import { avatarLetter, formatDateTime, formatPrice, formatScore } from '../utils/format'
import { toast, toastError } from '../utils/toast'

const route = useRoute()
const router = useRouter()

const skillId = computed(() => Number(route.params.id))

const loading = ref(true)
const skill = ref(null)
const favorited = ref(false)
const favoriting = ref(false)
const consulting = ref(false)

/* ---------------- 评价 ---------------- */
const stat = ref({ avgScore: 0, totalCount: 0, scoreDistribution: [0, 0, 0, 0, 0], positiveRate: 0 })
const comments = ref([])
const commentsLoading = ref(false)
const commentTotal = ref(0)
const commentPage = ref(1)
const commentPageSize = ref(10)
const scoreFilter = ref('')

/**
 * 五星分布数组。
 *
 * 后端返回的 scoreDistribution 是「index 0 = 1 星」的定长 5 元数组，
 * 这里再兜一次长度，避免某次接口变更导致 v-for 画歪。
 */
const distribution = computed(() => {
  const raw = stat.value?.scoreDistribution ?? []
  return Array.from({ length: 5 }, (_, i) => Number(raw[i] ?? 0))
})

function barWidth(count) {
  const max = Math.max(1, ...distribution.value)
  return `${Math.round((Number(count) / max) * 100)}%`
}

/* ---------------- 下单 ---------------- */
const buyVisible = ref(false)
const num = ref(1)
const remark = ref('')
const submitting = ref(false)
const addresses = ref([])
const addressId = ref('')

const subtotal = computed(() => {
  const price = Number(skill.value?.price ?? 0)
  return (price * (Number(num.value) || 0)).toFixed(2)
})

/** 交付内容按换行拆成清单（后端存的是换行分隔的字符串） */
const deliverLines = computed(() => {
  const raw = skill.value?.deliverContent
  if (!raw) return []
  return String(raw)
    .split(/\r?\n/)
    .map((s) => s.trim())
    .filter(Boolean)
})

async function loadDetail() {
  loading.value = true
  try {
    skill.value = await getMarketDetail(skillId.value)
    favorited.value = Boolean(skill.value?.favorited)
  } catch (e) {
    skill.value = null
    toastError(e, '技能详情加载失败')
  } finally {
    loading.value = false
  }
}

async function loadStat() {
  try {
    stat.value = (await getSkillCommentStat(skillId.value)) ?? stat.value
  } catch {
    /* 统计失败不影响评价列表展示，静默降级 */
  }
}

async function loadComments() {
  commentsLoading.value = true
  try {
    const data = await pageSkillComments(skillId.value, {
      pageNum: commentPage.value,
      pageSize: commentPageSize.value,
      score: scoreFilter.value || undefined
    })
    comments.value = data?.records ?? []
    commentTotal.value = Number(data?.total ?? 0)
  } catch (e) {
    comments.value = []
    commentTotal.value = 0
    toastError(e, '评价加载失败')
  } finally {
    commentsLoading.value = false
  }
}

function setScoreFilter(score) {
  scoreFilter.value = score
  commentPage.value = 1
  loadComments()
}

function onCommentPage(page, size) {
  commentPage.value = page
  if (size) commentPageSize.value = size
  loadComments()
}

/**
 * 收藏切换。
 *
 * 先乐观更新 UI 再发请求，失败回滚 —— 收藏是高频轻操作，
 * 等接口返回再变心形会有明显卡顿感。
 * 后端 add/remove 幂等，所以即使请求重发也不会把状态搞反。
 */
async function onToggleFavorite() {
  if (favoriting.value) return
  const next = !favorited.value
  favorited.value = next
  favoriting.value = true
  try {
    await toggleFavorite(skillId.value, next)
    // 收藏数跟着动一下，避免用户看到"已收藏但数字没变"
    if (skill.value) {
      skill.value.favoriteCount = Math.max(
        0,
        Number(skill.value.favoriteCount ?? 0) + (next ? 1 : -1)
      )
    }
    toast.success(next ? '已收藏' : '已取消收藏')
  } catch (e) {
    favorited.value = !next
    toastError(e, '操作失败')
  } finally {
    favoriting.value = false
  }
}

/**
 * 发起咨询。
 *
 * 后端 /consult/open 是幂等的（一对用户只有一个会话），
 * 所以这里不需要判断「有没有聊过」，直接 open 拿会话 id 再跳过去。
 */
async function startConsult() {
  consulting.value = true
  try {
    const session = await openSession({ sellerUserId: skill.value.sellerUserId, skillId: skillId.value })
    router.push({ path: '/consult', query: { sessionId: session.id } })
  } catch (e) {
    toastError(e, '打开咨询失败')
  } finally {
    consulting.value = false
  }
}

async function openBuy() {
  buyVisible.value = true
  num.value = 1
  remark.value = ''
  try {
    const { list, suggestedId } = await loadMyAddresses()
    addresses.value = list
    addressId.value = addressId.value || suggestedId
  } catch (e) {
    addresses.value = []
    toastError(e, '收货地址加载失败')
  }
}

async function submitOrder() {
  const check = validateNum(num.value)
  if (!check.ok) {
    toast.warn(check.msg)
    return
  }
  if (!addressId.value) {
    toast.warn('请先选择收货地址')
    return
  }
  submitting.value = true
  try {
    const orderNo = await placeOrder({
      skillId: skillId.value,
      num: check.num,
      addressId: addressId.value,
      remark: remark.value
    })
    buyVisible.value = false
    toast.success(`订单已创建：${orderNo}，请到「我的订单」完成支付`)
    router.push('/orders')
  } catch (e) {
    toastError(e, '下单失败')
  } finally {
    submitting.value = false
  }
}

function goBack() {
  if (window.history.length > 1) router.back()
  else router.push('/market')
}

/** 同一个组件内切换技能 id（比如从服务商主页点进来另一个技能）要整体重载 */
watch(skillId, (id) => {
  if (!id) return
  commentPage.value = 1
  scoreFilter.value = ''
  addressId.value = ''
  loadDetail()
  loadStat()
  loadComments()
})

onMounted(() => {
  loadDetail()
  loadStat()
  loadComments()
})
</script>

<style scoped>
.detail-hero {
  display: grid;
  grid-template-columns: minmax(220px, 320px) 1fr;
  gap: 20px;
  align-items: start;
}

@media (max-width: 780px) {
  .detail-hero {
    grid-template-columns: 1fr;
  }
}

.detail-hero__cover {
  height: 200px;
  border-radius: 12px;
  background: linear-gradient(135deg, #eef3ff, #f7f9ff);
  display: grid;
  place-items: center;
  overflow: hidden;
  border: 1px solid var(--line);
}

.detail-hero__cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.detail-hero__cover-empty {
  color: var(--ink-mute);
  font-size: 12px;
}

.detail-hero__info {
  display: flex;
  flex-direction: column;
  gap: 10px;
  min-width: 0;
}

.detail-hero__title {
  font-size: 19px;
  line-height: 1.4;
}

.detail-hero__price {
  color: var(--danger);
  font-size: 22px;
  font-weight: 700;
}

.detail-hero__stat {
  font-size: 13px;
  color: var(--ink-soft);
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.btn--fav {
  color: var(--danger);
  border-color: #f6cdcb;
}

.btn--fav-on {
  background: var(--danger-soft);
}

.deliver-list {
  margin: 0;
  padding-left: 18px;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.seller-row {
  display: flex;
  align-items: center;
  gap: 12px;
}

.seller-row__avatar {
  width: 44px;
  height: 44px;
  border-radius: 50%;
  object-fit: cover;
  background: var(--brand-soft);
  flex: 0 0 44px;
}

.seller-row__avatar--text {
  display: grid;
  place-items: center;
  color: var(--brand-dark);
  font-weight: 700;
}

.seller-row__meta {
  display: flex;
  flex-direction: column;
  line-height: 1.5;
}

.seller-row__meta small {
  color: var(--ink-mute);
  font-size: 12px;
}

/* ===== 评分分布 ===== */
.stat-panel {
  display: grid;
  grid-template-columns: 148px 1fr;
  gap: 20px;
  align-items: center;
  padding: 12px 14px;
  border: 1px solid var(--line);
  border-radius: 12px;
  background: #fafbfe;
  margin-bottom: 14px;
}

@media (max-width: 680px) {
  .stat-panel {
    grid-template-columns: 1fr;
  }
}

.stat-panel__left {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
}

.stat-panel__score {
  font-size: 30px;
  font-weight: 700;
  color: var(--warn);
  line-height: 1.1;
}

.stat-panel__bars {
  display: flex;
  flex-direction: column;
  gap: 5px;
}

.bar {
  display: grid;
  grid-template-columns: 40px 1fr 34px;
  gap: 8px;
  align-items: center;
  font-size: 12px;
  color: var(--ink-mute);
}

.bar__track {
  height: 7px;
  border-radius: 999px;
  background: #e9edf5;
  overflow: hidden;
}

.bar__fill {
  display: block;
  height: 100%;
  border-radius: 999px;
  background: #f5a623;
  transition: width 0.25s;
}

.bar__count {
  text-align: right;
}

/* ===== 评价列表 ===== */
.comment-list {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.comment {
  display: flex;
  gap: 10px;
  padding: 12px 0;
  border-bottom: 1px dashed var(--line);
}

.comment:last-child {
  border-bottom: none;
}

.comment__avatar {
  width: 34px;
  height: 34px;
  border-radius: 50%;
  object-fit: cover;
  background: var(--brand-soft);
  flex: 0 0 34px;
}

.comment__avatar--text {
  display: grid;
  place-items: center;
  color: var(--brand-dark);
  font-weight: 700;
  font-size: 13px;
}

.comment__body {
  min-width: 0;
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.comment__text {
  margin: 0;
  font-size: 13.5px;
  line-height: 1.65;
  white-space: pre-wrap;
  word-break: break-word;
}

.comment__reply {
  margin-top: 4px;
  padding: 8px 10px;
  border-radius: 8px;
  background: var(--brand-soft);
  font-size: 12.5px;
  line-height: 1.6;
  color: var(--brand-dark);
}
</style>
