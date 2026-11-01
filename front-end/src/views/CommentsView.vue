<template>
  <div class="stack">
    <section class="card">
      <div class="card__head">
        <div>
          <h2 class="card__title">{{ isSellerTab ? '收到的评价' : '我的评价' }}</h2>
          <p class="card__desc">
            <template v-if="isSellerTab">
              对应 GET /service/comment/seller/{我的userId}。未回复的评价可以回复一次；
              回复后平台会推送站内消息通知评价人
            </template>
            <template v-else>
              对应 GET /service/comment/my。含被平台屏蔽的评价 ——
              屏蔽不会删除记录，所以这里会连屏蔽理由一起显示，你才知道自己的评价为什么不见了
            </template>
          </p>
        </div>
        <div class="row" style="gap: 8px">
          <button
            class="btn btn--sm"
            :class="!isSellerTab ? '' : 'btn--ghost'"
            @click="switchTab(false)"
          >
            我写的
          </button>
          <button
            class="btn btn--sm"
            :class="isSellerTab ? '' : 'btn--ghost'"
            @click="switchTab(true)"
          >
            我收到的
          </button>
        </div>
      </div>

      <!-- 服务商视角的统计：数据源 t_seller_stat，与技能详情页同一个数 -->
      <div v-if="isSellerTab" class="stat-panel">
        <div class="stat">
          <span class="stat__value">{{ stat.ratingCount ? formatScore(stat.ratingAvg) : '暂无' }}</span>
          <span class="stat__label">综合评分（{{ stat.ratingCount ?? 0 }} 条）</span>
        </div>
        <div class="stat">
          <span class="stat__value">{{ stat.onSaleSkillCount ?? 0 }}</span>
          <span class="stat__label">在售技能</span>
        </div>
        <div class="stat">
          <span class="stat__value">{{ stat.finishCount ?? 0 }} / {{ stat.orderCount ?? 0 }}</span>
          <span class="stat__label">已完成 / 累计子单</span>
        </div>
        <div class="stat">
          <span class="stat__value">{{ Number(stat.finishRate ?? 0).toFixed(1) }}%</span>
          <span class="stat__label">完成率</span>
        </div>
      </div>

      <div v-if="loading" class="loading">加载中…</div>
      <div v-else-if="!rows.length" class="empty">
        {{ isSellerTab ? '还没有收到评价' : '你还没有写过评价。订单确认完成后，在「我的订单」里点「评价」。' }}
      </div>
      <div v-else class="comment-list">
        <article v-for="c in rows" :key="c.id" class="comment">
          <img v-if="c.fromUserAvatar" :src="c.fromUserAvatar" class="comment__avatar" alt="avatar" />
          <span v-else class="comment__avatar comment__avatar--text">
            {{ avatarLetter(c.fromUserNickname) }}
          </span>
          <div class="comment__body">
            <div class="row" style="gap: 8px; flex-wrap: wrap">
              <b>{{ c.fromUserNickname }}</b>
              <span v-if="c.isAnonymous === 1" class="tag tag--muted">匿名</span>
              <StarRating :model-value="c.score" read-only />
              <span class="tag" :class="`tag--${commentStatusMeta(c.status).tone}`">
                {{ c.statusDesc || commentStatusMeta(c.status).label }}
              </span>
              <span class="cell-mute" style="font-size: 12px; margin-left: auto">
                {{ formatDateTime(c.createTime) }}
              </span>
            </div>

            <p class="comment__text">{{ c.commentContent || '（未填写评价内容）' }}</p>

            <div class="row" style="gap: 10px; flex-wrap: wrap">
              <span v-if="c.skillTitle" class="cell-mute" style="font-size: 12px">
                技能：{{ c.skillTitle }}
              </span>
              <span v-if="c.orderNo" class="cell-mute" style="font-size: 12px">
                订单：{{ c.orderNo }}
              </span>
            </div>

            <!-- 被屏蔽：把理由亮出来，否则用户完全不知道发生了什么 -->
            <div v-if="c.status === 2" class="alert alert--danger" style="margin-top: 4px">
              该评价已被平台屏蔽{{ c.hideReason ? `，理由：${c.hideReason}` : '' }}。
              屏蔽只是不再展示（不计入服务商评分），原始内容仍然保留。
            </div>

            <div v-if="c.replyContent" class="comment__reply">
              <b>服务商回复：</b>{{ c.replyContent }}
              <span class="cell-mute" style="font-size: 11.5px">
                （{{ formatDateTime(c.replyTime) }}）
              </span>
            </div>

            <div v-else-if="isSellerTab && c.canReply" class="reply-box">
              <textarea
                v-model="replyDrafts[c.id]"
                class="textarea"
                maxlength="1000"
                placeholder="回复这条评价（只能回复一次）"
                style="min-height: 58px"
              ></textarea>
              <div class="row row--end">
                <button class="btn btn--sm" :disabled="replying === c.id" @click="submitReply(c)">
                  {{ replying === c.id ? '提交中…' : '提交回复' }}
                </button>
              </div>
            </div>
          </div>
        </article>
      </div>

      <PaginationBar :page-num="pageNum" :page-size="pageSize" :total="total" @change="onPageChange" />
    </section>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import PaginationBar from '../components/PaginationBar.vue'
import StarRating from '../components/StarRating.vue'
import { getSellerStat, pageMyComments, pageSellerComments, replyComment } from '../api/comment'
import { useAuthStore } from '../store/auth'
import { commentStatusMeta } from '../utils/constants'
import { avatarLetter, formatDateTime, formatScore } from '../utils/format'
import { toast, toastError } from '../utils/toast'

const auth = useAuthStore()

const isSellerTab = ref(false)
const rows = ref([])
const loading = ref(false)
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const replying = ref(null)
const replyDrafts = reactive({})

/**
 * 服务商统计。默认全 0 而不是 null：
 * 没被评价过的服务商也要能正常渲染页面，不能因为后端没统计行就报错。
 */
const stat = ref({
  ratingAvg: 0,
  ratingCount: 0,
  orderCount: 0,
  finishCount: 0,
  finishRate: 0,
  onSaleSkillCount: 0
})

async function loadStat() {
  const myId = auth.user?.userId
  if (!myId) return
  try {
    const data = await getSellerStat(myId)
    if (data) stat.value = data
  } catch (e) {
    // 统计失败不阻断评价列表
    toastError(e, '统计加载失败')
  }
}

async function load() {
  loading.value = true
  try {
    const params = { pageNum: pageNum.value, pageSize: pageSize.value }
    let data
    if (isSellerTab.value) {
      const myId = auth.user?.userId
      if (!myId) {
        rows.value = []
        total.value = 0
        return
      }
      data = await pageSellerComments(myId, params)
    } else {
      data = await pageMyComments(params)
    }
    rows.value = data?.records ?? []
    total.value = Number(data?.total ?? 0)
  } catch (e) {
    rows.value = []
    total.value = 0
    toastError(e, '评价加载失败')
  } finally {
    loading.value = false
  }
}

function switchTab(seller) {
  if (isSellerTab.value === seller) return
  isSellerTab.value = seller
  pageNum.value = 1
  // 切换 tab 时清掉草稿，避免把上一个 tab 的回复内容带到另一个列表
  Object.keys(replyDrafts).forEach((k) => delete replyDrafts[k])
  if (seller) loadStat()
  load()
}

function onPageChange(page, size) {
  pageNum.value = page
  if (size) pageSize.value = size
  load()
}

/**
 * 提交回复。
 *
 * 一条评价只能回复一次（后端 reply 的 WHERE 里带 reply_content IS NULL），
 * 所以成功后必须重新拉列表 —— 本地的 canReply 不会自己变成 false。
 */
async function submitReply(c) {
  const content = (replyDrafts[c.id] || '').trim()
  if (!content) {
    toast.warn('请填写回复内容')
    return
  }
  replying.value = c.id
  try {
    await replyComment({ commentId: c.id, replyContent: content })
    toast.success('回复已提交，评价人会收到站内消息')
    delete replyDrafts[c.id]
    load()
  } catch (e) {
    toastError(e, '回复失败')
  } finally {
    replying.value = null
  }
}

onMounted(() => {
  // 服务商默认落在「我收到的」更符合使用习惯；普通客户落在「我写的」
  isSellerTab.value = auth.isProvider && !auth.isCustomer
  if (isSellerTab.value) loadStat()
  load()
})
</script>

<style scoped>
.stat-panel {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(140px, 1fr));
  gap: 14px;
  padding: 12px 14px;
  border: 1px solid var(--line);
  border-radius: 12px;
  background: #fafbfe;
  margin-bottom: 14px;
}

.comment-list {
  display: flex;
  flex-direction: column;
}

.comment {
  display: flex;
  gap: 10px;
  padding: 13px 0;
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
  gap: 5px;
}

.comment__text {
  margin: 0;
  font-size: 13.5px;
  line-height: 1.65;
  white-space: pre-wrap;
  word-break: break-word;
}

.comment__reply {
  margin-top: 2px;
  padding: 8px 10px;
  border-radius: 8px;
  background: var(--brand-soft);
  font-size: 12.5px;
  line-height: 1.6;
  color: var(--brand-dark);
}

.reply-box {
  margin-top: 4px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}
</style>
