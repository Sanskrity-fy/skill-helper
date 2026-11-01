<template>
  <div class="stack">
    <div class="row" style="gap: 8px">
      <button class="btn btn--ghost btn--sm" @click="goBack">← 返回</button>
      <RouterLink to="/market" class="btn--link">技能市场</RouterLink>
    </div>

    <!-- 服务商概况：数据来自 /service/comment/seller/{id}/stat + 技能列表 -->
    <section class="card">
      <div class="card__head">
        <div class="row" style="gap: 12px">
          <img v-if="avatar" :src="avatar" class="avatar" alt="avatar" />
          <span v-else class="avatar avatar--text">{{ avatarLetter(nickname) }}</span>
          <div>
            <h2 class="card__title">{{ nickname || `服务商 #${sellerUserId}` }}</h2>
            <p class="card__desc">
              在售技能 {{ stat.onSaleSkillCount ?? 0 }} 个 · 收到评价 {{ stat.ratingCount ?? 0 }} 条
              · 综合评分 {{ stat.ratingCount ? formatScore(stat.ratingAvg) : '暂无' }}
              <template v-if="stat.finishRate != null">
                · 完成率 {{ Number(stat.finishRate).toFixed(1) }}%
              </template>
            </p>
          </div>
        </div>
        <button class="btn btn--ghost btn--sm" :disabled="loading" @click="reloadAll">
          {{ loading ? '刷新中…' : '刷新' }}
        </button>
      </div>

      <div class="alert alert--info">
        口径与技能市场完全一致（上架 + 类目启用）；评分取自 t_seller_stat，
        与技能详情页看到的是同一个数。服务商联系方式一律脱敏，沟通请走站内咨询。
      </div>
    </section>

    <!-- 在售技能 -->
    <section class="card">
      <div class="card__head">
        <div>
          <h2 class="card__title">TA 的全部在售技能</h2>
          <p class="card__desc">对应 GET /service/skill/market/seller/{sellerUserId}</p>
        </div>
      </div>

      <div v-if="loading" class="loading">加载中…</div>
      <div v-else-if="!skills.length" class="empty">该服务商暂无在售技能</div>
      <div v-else class="market-grid">
        <article v-for="row in skills" :key="row.id" class="skill-card">
          <div class="skill-card__cover">
            <img v-if="row.coverImg" :src="row.coverImg" :alt="row.skillTitle" />
            <span v-else class="skill-card__cover-empty">无封面</span>
          </div>
          <div class="skill-card__body">
            <div class="row" style="justify-content: space-between; gap: 8px">
              <h3 class="skill-card__title">{{ row.skillTitle }}</h3>
              <span style="color: var(--danger); font-weight: 700">{{ formatPrice(row.price) }}</span>
            </div>
            <div class="row" style="gap: 6px; margin: 6px 0">
              <span class="tag tag--info">{{ row.categoryName || '未分类' }}</span>
              <span v-if="row.deliverCycle" class="tag tag--ok">{{ row.deliverCycle }} 天</span>
              <span class="tag tag--muted">已售 {{ row.salesCount ?? 0 }}</span>
            </div>
            <div class="row" style="gap: 6px">
              <StarRating :model-value="row.ratingAvg" read-only show-value />
              <span class="cell-mute" style="font-size: 12px">（{{ row.ratingCount ?? 0 }} 条）</span>
            </div>
            <p class="skill-card__desc">{{ row.skillDesc || '暂无描述' }}</p>
          </div>
          <footer class="skill-card__foot">
            <RouterLink :to="`/skill/${row.id}`" class="btn btn--sm">查看详情</RouterLink>
          </footer>
        </article>
      </div>

      <PaginationBar
        :page-num="pageNum"
        :page-size="pageSize"
        :total="skillTotal"
        :size-options="[12, 24]"
        @change="onPageChange"
      />
    </section>

    <!-- 收到的评价 -->
    <section class="card">
      <div class="card__head">
        <div>
          <h2 class="card__title">TA 收到的评价</h2>
          <p class="card__desc">只展示正常状态的评价；被平台屏蔽的评价不计入评分</p>
        </div>
      </div>

      <div v-if="commentsLoading" class="loading">加载中…</div>
      <div v-else-if="!comments.length" class="empty">还没有评价</div>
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
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import PaginationBar from '../components/PaginationBar.vue'
import StarRating from '../components/StarRating.vue'
import { pageSellerSkills } from '../api/skill'
import { getSellerStat, pageSellerComments } from '../api/comment'
import { avatarLetter, formatDateTime, formatPrice, formatScore } from '../utils/format'
import { toastError } from '../utils/toast'

const route = useRoute()
const router = useRouter()

const sellerUserId = computed(() => Number(route.params.sellerUserId))

const skills = ref([])
const skillTotal = ref(0)
const loading = ref(false)
const pageNum = ref(1)
const pageSize = ref(12)

/**
 * 服务商统计。默认全 0 而不是 null：
 * 新服务商还没被评价过时，页面要能正常渲染「暂无评分」，
 * 不能因为后端没统计行就整块空白或报错。
 */
const stat = ref({
  ratingAvg: 0,
  ratingCount: 0,
  finishRate: 0,
  onSaleSkillCount: 0
})

const comments = ref([])
const commentTotal = ref(0)
const commentsLoading = ref(false)
const commentPage = ref(1)
const commentPageSize = ref(10)

/**
 * 昵称与头像从它自己的任意一个在售技能里带出来。
 *
 * 为什么不再单独调用户接口：技能列表接口（TSkillMarketVo）本来就带着
 * sellerNickname / sellerAvatar，为了页头再发一次 RPC 属于重复取数。
 * 一个在售技能都没有时这里会是空 —— 那种情况下页头显示「服务商 #id」也合理。
 */
const nickname = computed(() => skills.value[0]?.sellerNickname ?? '')
const avatar = computed(() => skills.value[0]?.sellerAvatar ?? '')

async function loadStat() {
  try {
    const data = await getSellerStat(sellerUserId.value)
    if (data) stat.value = data
  } catch (e) {
    // 统计失败不阻断页面：技能列表和评价仍然要能看到
    toastError(e, '服务商统计加载失败')
  }
}

async function loadSkills() {
  loading.value = true
  try {
    const data = await pageSellerSkills(sellerUserId.value, {
      pageNum: pageNum.value,
      pageSize: pageSize.value
    })
    skills.value = data?.records ?? []
    skillTotal.value = Number(data?.total ?? 0)
  } catch (e) {
    skills.value = []
    skillTotal.value = 0
    toastError(e, '在售技能加载失败')
  } finally {
    loading.value = false
  }
}

async function loadComments() {
  commentsLoading.value = true
  try {
    const data = await pageSellerComments(sellerUserId.value, {
      pageNum: commentPage.value,
      pageSize: commentPageSize.value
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

function reloadAll() {
  loadStat()
  loadSkills()
  loadComments()
}

function onPageChange(page, size) {
  pageNum.value = page
  if (size) pageSize.value = size
  loadSkills()
}

function onCommentPage(page, size) {
  commentPage.value = page
  if (size) commentPageSize.value = size
  loadComments()
}

function goBack() {
  if (window.history.length > 1) router.back()
  else router.push('/market')
}

onMounted(reloadAll)
</script>

<style scoped>
.avatar {
  width: 46px;
  height: 46px;
  border-radius: 50%;
  object-fit: cover;
  background: var(--brand-soft);
  flex: 0 0 46px;
}

.avatar--text {
  display: grid;
  place-items: center;
  color: var(--brand-dark);
  font-weight: 700;
}

.market-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(260px, 1fr));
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
  height: 130px;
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
  padding: 10px 14px 6px;
  flex: 1;
}

.skill-card__title {
  font-size: 14px;
  line-height: 1.4;
  margin: 0;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.skill-card__desc {
  margin: 6px 0 8px;
  font-size: 12.5px;
  color: var(--ink-soft);
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.skill-card__foot {
  padding: 9px 14px;
  border-top: 1px dashed var(--line);
}

.comment-list {
  display: flex;
  flex-direction: column;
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
  color: var(--brand-dark);
}
</style>
