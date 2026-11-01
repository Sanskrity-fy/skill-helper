<template>
  <div class="stack">
    <section class="card">
      <div class="card__head">
        <div>
          <h2 class="card__title">消息中心</h2>
          <p class="card__desc">
            对应 /user/message/**。消息由各业务服务投递到 skill-user 统一落库
            （技能审核结果、新评价、服务商回复、订单提醒等）
          </p>
        </div>
        <div class="row" style="gap: 8px">
          <button class="btn btn--ghost btn--sm" :disabled="loading" @click="load">
            {{ loading ? '刷新中…' : '刷新' }}
          </button>
          <button class="btn btn--ghost btn--sm" :disabled="!unread || markingAll" @click="markAll">
            {{ markingAll ? '处理中…' : `全部已读（${unread}）` }}
          </button>
        </div>
      </div>

      <div class="row" style="margin-bottom: 14px">
        <button
          class="btn btn--sm"
          :class="query.onlyUnread ? '' : 'btn--ghost'"
          @click="toggleUnreadOnly"
        >
          只看未读
        </button>
        <select v-model="query.msgType" class="select input--inline" @change="search">
          <option value="">全部类型</option>
          <option v-for="opt in TYPE_OPTIONS" :key="opt.value" :value="opt.value">
            {{ opt.label }}
          </option>
        </select>
      </div>

      <div v-if="loading" class="loading">加载中…</div>
      <div v-else-if="!rows.length" class="empty">
        {{ query.onlyUnread ? '没有未读消息' : '还没有收到消息' }}
      </div>
      <ul v-else class="msg-list">
        <li
          v-for="row in rows"
          :key="row.id"
          class="msg-item"
          :class="{ 'msg-item--unread': row.isRead === 0 }"
        >
          <span class="msg-item__icon">{{ messageTypeIcon(row.msgType) }}</span>
          <div class="msg-item__body">
            <div class="row" style="gap: 8px; flex-wrap: wrap">
              <b class="msg-item__title">{{ row.title }}</b>
              <span class="tag tag--muted">{{ row.typeDesc || row.msgType }}</span>
              <span v-if="row.isRead === 0" class="tag tag--danger">未读</span>
              <span class="cell-mute" style="font-size: 12px; margin-left: auto">
                {{ formatRelative(row.createTime) }}
              </span>
            </div>
            <p v-if="row.content" class="msg-item__text">{{ row.content }}</p>
            <div class="row" style="gap: 8px">
              <button v-if="jumpTarget(row)" class="btn--link" @click="jump(row)">
                {{ jumpLabel(row) }} →
              </button>
              <button v-if="row.isRead === 0" class="btn--link" @click="markOne(row)">标记已读</button>
              <button class="btn--link btn--link-danger" @click="remove(row)">删除</button>
            </div>
          </div>
        </li>
      </ul>

      <PaginationBar :page-num="pageNum" :page-size="pageSize" :total="total" @change="onPageChange" />
    </section>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import PaginationBar from '../components/PaginationBar.vue'
import {
  deleteMessage,
  getMessageUnreadCount,
  markAllMessagesRead,
  markMessageRead,
  pageMessages
} from '../api/message'
import { messageTypeIcon } from '../utils/constants'
import { formatRelative } from '../utils/format'
import { toast, toastError } from '../utils/toast'

const router = useRouter()

/**
 * 类型筛选项与后端 TMessageServiceImpl.TYPE_DESC 一一对应。
 * 文案仍然以后端返回的 typeDesc 为准，这里只是给下拉框用。
 */
const TYPE_OPTIONS = [
  { value: 'ORDER_NEW', label: '新订单' },
  { value: 'ORDER_STATUS', label: '订单状态' },
  { value: 'ORDER_TIMEOUT', label: '订单提醒' },
  { value: 'SKILL_AUDIT', label: '技能审核' },
  { value: 'CONSULT', label: '咨询消息' },
  { value: 'COMMENT', label: '评价动态' },
  { value: 'SYSTEM', label: '系统通知' }
]

const rows = ref([])
const loading = ref(false)
const markingAll = ref(false)
const unread = ref(0)
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const query = reactive({ msgType: '', onlyUnread: false })

/**
 * 消息跳转目标。
 *
 * bizType + bizId 是后端特意为「点开跳哪」存的：
 *   SKILL   → 技能详情
 *   CONSULT → 咨询会话
 *   ORDER / COMMENT → 订单页（评价的上下文就是订单）
 * 没有这两个字段的消息（纯系统通知）就不给跳转按钮。
 */
function jumpTarget(row) {
  if (!row.bizId) return null
  switch (row.bizType) {
    case 'SKILL':
      return `/skill/${row.bizId}`
    case 'CONSULT':
      return `/consult?sessionId=${row.bizId}`
    case 'ORDER':
    case 'COMMENT':
      return '/orders'
    case 'NOTICE':
      return '/messages'
    default:
      return null
  }
}

function jumpLabel(row) {
  switch (row.bizType) {
    case 'SKILL':
      return '查看技能'
    case 'CONSULT':
      return '进入会话'
    case 'ORDER':
    case 'COMMENT':
      return '查看订单'
    default:
      return '查看'
  }
}

async function load() {
  loading.value = true
  try {
    const data = await pageMessages({
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      msgType: query.msgType || undefined,
      onlyUnread: query.onlyUnread ? 'true' : undefined
    })
    rows.value = data?.records ?? []
    total.value = Number(data?.total ?? 0)
    unread.value = Number(await getMessageUnreadCount()) || 0
  } catch (e) {
    rows.value = []
    total.value = 0
    toastError(e, '消息加载失败')
  } finally {
    loading.value = false
  }
}

function search() {
  pageNum.value = 1
  load()
}

function toggleUnreadOnly() {
  query.onlyUnread = !query.onlyUnread
  search()
}

function onPageChange(page, size) {
  pageNum.value = page
  if (size) pageSize.value = size
  load()
}

/**
 * 跳转前顺手标记已读。
 * 不标的话用户点进去看完回来，这条还顶着「未读」标签，观感很怪。
 */
async function jump(row) {
  if (row.isRead === 0) await markOne(row, { silent: true })
  const target = jumpTarget(row)
  if (target) router.push(target)
}

async function markOne(row, { silent = false } = {}) {
  try {
    await markMessageRead(row.id)
    row.isRead = 1
    unread.value = Math.max(0, unread.value - 1)
    if (!silent) toast.success('已标记为已读')
  } catch (e) {
    if (!silent) toastError(e, '标记失败')
  }
}

async function markAll() {
  markingAll.value = true
  try {
    await markAllMessagesRead()
    toast.success('已全部标记为已读')
    load()
  } catch (e) {
    toastError(e, '操作失败')
  } finally {
    markingAll.value = false
  }
}

async function remove(row) {
  if (!window.confirm(`确认删除消息「${row.title}」？`)) return
  try {
    await deleteMessage(row.id)
    toast.success('已删除')
    if (rows.value.length === 1 && pageNum.value > 1) pageNum.value -= 1
    load()
  } catch (e) {
    toastError(e, '删除失败')
  }
}

onMounted(load)
</script>

<style scoped>
.msg-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
}

.msg-item {
  display: flex;
  gap: 12px;
  padding: 13px 6px;
  border-bottom: 1px dashed var(--line);
}

.msg-item:last-child {
  border-bottom: none;
}

.msg-item--unread {
  background: #f7f9ff;
  border-radius: 10px;
}

.msg-item__icon {
  font-size: 18px;
  flex: 0 0 22px;
  text-align: center;
  line-height: 1.5;
}

.msg-item__body {
  min-width: 0;
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 5px;
}

.msg-item__title {
  font-size: 13.5px;
}

.msg-item__text {
  margin: 0;
  font-size: 12.5px;
  color: var(--ink-soft);
  line-height: 1.65;
  white-space: pre-wrap;
  word-break: break-word;
}
</style>
