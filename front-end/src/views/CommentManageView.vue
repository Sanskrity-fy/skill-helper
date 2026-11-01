<template>
  <div class="stack">
    <section class="card">
      <div class="card__head">
        <div>
          <h2 class="card__title">评价管理</h2>
          <p class="card__desc">
            GET /service/comment/admin/page + PUT /service/comment/admin/hide（需要
            <code>comment:manage</code>）
          </p>
        </div>
        <button class="btn btn--ghost btn--sm" :disabled="loading" @click="load">
          {{ loading ? '刷新中…' : '刷新' }}
        </button>
      </div>

      <div class="alert alert--info" style="margin-bottom: 14px">
        <b>这里只有「屏蔽」，没有「删除」</b>，这是刻意的：需求要求「删除须填写理由并保留原始记录」。
        屏蔽会把 <code>status</code> 改成 2 并记录理由，<b>原文一行不动</b>，
        只是不再出现在用户视野里、也不再计入服务商评分。恢复后评分会一起还原。
      </div>

      <div class="row" style="margin-bottom: 14px">
        <select v-model="query.status" class="select input--inline" @change="search">
          <option value="">全部状态</option>
          <option value="1">正常展示</option>
          <option value="2">已屏蔽</option>
          <option value="0">待审核</option>
        </select>
        <input
          v-model.trim="query.orderNo"
          class="input input--inline"
          placeholder="按订单号精确查"
          style="min-width: 200px"
          @keyup.enter="search"
        />
        <input
          v-model.trim="query.keyword"
          class="input input--inline"
          placeholder="按评价内容搜索"
          style="min-width: 180px"
          @keyup.enter="search"
        />
        <input
          v-model.trim="query.sellerUserId"
          class="input input--inline"
          placeholder="服务商 userId"
          style="min-width: 130px"
          @keyup.enter="search"
        />
        <button class="btn btn--ghost" @click="search">查询</button>
        <button class="btn btn--link" @click="resetQuery">重置</button>
      </div>

      <div v-if="loading" class="loading">加载中…</div>
      <div v-else-if="!rows.length" class="empty">没有符合条件的评价</div>
      <div v-else class="table-wrap">
        <table class="data">
          <thead>
            <tr>
              <th style="width: 150px">评价人</th>
              <th style="width: 90px">评分</th>
              <th>内容</th>
              <th style="width: 150px">关联订单</th>
              <th style="width: 96px">状态</th>
              <th style="width: 210px">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in rows" :key="row.id">
              <td>
                <div class="cell-strong">{{ row.fromUserNickname || `用户${row.fromUserId}` }}</div>
                <div class="cell-mute" style="font-size: 12px">
                  <template v-if="row.isAnonymous === 1">匿名提交 · </template>
                  userId {{ row.fromUserId }}
                </div>
              </td>
              <td><StarRating :model-value="row.score" read-only show-value /></td>
              <td>
                <div style="max-width: 460px; white-space: pre-wrap; word-break: break-word">
                  {{ row.commentContent || '（无内容）' }}
                </div>
                <div v-if="row.skillTitle" class="cell-mute" style="font-size: 12px">
                  技能：{{ row.skillTitle }}
                </div>
                <div v-if="row.status === 2" class="cell-mute" style="font-size: 12px; color: var(--danger)">
                  屏蔽理由：{{ row.hideReason || '（未填写）' }}
                </div>
                <div v-if="row.replyContent" class="cell-mute" style="font-size: 12px">
                  服务商回复：{{ row.replyContent }}
                </div>
              </td>
              <td class="cell-mute" style="font-size: 12px; word-break: break-all">
                {{ row.orderNo || '-' }}
                <div>服务商 #{{ row.sellerUserId }}</div>
              </td>
              <td>
                <span class="tag" :class="`tag--${commentStatusMeta(row.status).tone}`">
                  {{ row.statusDesc || commentStatusMeta(row.status).label }}
                </span>
                <div class="cell-mute" style="font-size: 11.5px; margin-top: 3px">
                  {{ formatDateTime(row.createTime) }}
                </div>
              </td>
              <td class="actions">
                <button
                  v-if="row.status === 1"
                  class="btn--link btn--link-danger"
                  @click="openHide(row)"
                >
                  屏蔽
                </button>
                <button
                  v-else-if="row.status === 2"
                  class="btn--link"
                  :disabled="restoring === row.id"
                  @click="restore(row)"
                >
                  {{ restoring === row.id ? '恢复中…' : '恢复展示' }}
                </button>
                <span v-else class="cell-mute">—</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <PaginationBar :page-num="pageNum" :page-size="pageSize" :total="total" @change="onPageChange" />
    </section>

    <!-- 屏蔽理由弹窗：理由必填，后端也会再校验一次 -->
    <AppModal v-model="hideVisible" :title="`屏蔽评价 #${hideTarget?.id ?? ''}`" width="520px">
      <div v-if="hideTarget" class="stack" style="gap: 12px">
        <div class="alert alert--warn">
          屏蔽后该评价不再展示、也不计入服务商评分，但<b>原始内容与理由都会保留</b>，
          随时可以恢复。
        </div>

        <dl class="kv">
          <dt>评价人</dt>
          <dd>{{ hideTarget.fromUserNickname || `用户${hideTarget.fromUserId}` }}</dd>
          <dt>评分</dt>
          <dd>{{ hideTarget.score }} 星</dd>
          <dt>原内容</dt>
          <dd style="white-space: pre-wrap">{{ hideTarget.commentContent || '（无内容）' }}</dd>
        </dl>

        <div class="field" style="margin-bottom: 0">
          <label class="field__label">屏蔽理由<span class="req">*</span></label>
          <textarea
            v-model.trim="hideReason"
            class="textarea"
            maxlength="500"
            placeholder="如：含站外联系方式 / 含人身攻击 / 与交易无关的广告"
            style="min-height: 70px"
          ></textarea>
          <span class="field__hint">
            理由没有实际填写的屏蔽，事后无法向用户或监管解释 —— 所以这里和后端都是必填
          </span>
        </div>
      </div>

      <template #footer>
        <button class="btn btn--ghost" @click="hideVisible = false">取消</button>
        <button class="btn btn--danger" :disabled="hiding || !hideReason" @click="confirmHide">
          {{ hiding ? '提交中…' : '确认屏蔽' }}
        </button>
      </template>
    </AppModal>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import AppModal from '../components/AppModal.vue'
import PaginationBar from '../components/PaginationBar.vue'
import StarRating from '../components/StarRating.vue'
import { hideComment, pageAdminComments } from '../api/comment'
import { commentStatusMeta } from '../utils/constants'
import { formatDateTime } from '../utils/format'
import { toast, toastError } from '../utils/toast'

const rows = ref([])
const loading = ref(false)
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const query = reactive({ status: '', orderNo: '', keyword: '', sellerUserId: '' })

const hideVisible = ref(false)
const hideTarget = ref(null)
const hideReason = ref('')
const hiding = ref(false)
const restoring = ref(null)

async function load() {
  loading.value = true
  try {
    const data = await pageAdminComments({
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      status: query.status === '' ? undefined : query.status,
      orderNo: query.orderNo || undefined,
      keyword: query.keyword || undefined,
      sellerUserId: query.sellerUserId || undefined
    })
    rows.value = data?.records ?? []
    total.value = Number(data?.total ?? 0)
  } catch (e) {
    rows.value = []
    total.value = 0
    toastError(e, '评价列表加载失败')
  } finally {
    loading.value = false
  }
}

function search() {
  pageNum.value = 1
  load()
}

function resetQuery() {
  query.status = ''
  query.orderNo = ''
  query.keyword = ''
  query.sellerUserId = ''
  search()
}

function onPageChange(page, size) {
  pageNum.value = page
  if (size) pageSize.value = size
  load()
}

function openHide(row) {
  hideTarget.value = row
  hideReason.value = ''
  hideVisible.value = true
}

async function confirmHide() {
  if (!hideReason.value) {
    toast.warn('请填写屏蔽理由')
    return
  }
  hiding.value = true
  try {
    await hideComment({ commentId: hideTarget.value.id, hidden: true, hideReason: hideReason.value })
    toast.success('已屏蔽，评分已同步重算')
    hideVisible.value = false
    load()
  } catch (e) {
    toastError(e, '屏蔽失败')
  } finally {
    hiding.value = false
  }
}

async function restore(row) {
  if (!window.confirm(`确认恢复展示评价 #${row.id}？恢复后会重新计入服务商评分。`)) return
  restoring.value = row.id
  try {
    await hideComment({ commentId: row.id, hidden: false })
    toast.success('已恢复展示，评分已同步重算')
    load()
  } catch (e) {
    toastError(e, '恢复失败')
  } finally {
    restoring.value = null
  }
}

onMounted(load)
</script>
