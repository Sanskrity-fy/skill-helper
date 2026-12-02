<template>
  <div class="stack">
    <section class="card">
      <div class="card__head">
        <div>
          <h2 class="card__title">公告管理</h2>
          <p class="card__desc">
            发布后会出现在用户端的「公告」入口里；勾选「登录后弹窗」的公告还会在买家/卖家
            进入系统时主动弹出一次（弹过即记为已读，不会反复打扰）。
            「已下线」的公告用户看不到，但记录保留，便于追溯「当时到底发过什么」。
          </p>
        </div>
        <button class="btn" type="button" @click="openCreate">新建公告</button>
      </div>

      <div class="row">
        <select v-model="filters.status" class="select input--inline" @change="load(1)">
          <option :value="null">全部状态</option>
          <option :value="1">已发布</option>
          <option :value="0">草稿</option>
          <option :value="2">已下线</option>
        </select>
        <input
          v-model.trim="filters.keyword"
          class="input input--inline"
          placeholder="搜索标题或正文"
          @keyup.enter="load(1)"
        />
        <button class="btn btn--ghost" type="button" :disabled="loading" @click="load(1)">搜索</button>
        <button class="btn btn--ghost" type="button" :disabled="loading" @click="resetFilters">重置</button>
      </div>
    </section>

    <section class="card">
      <div class="table-wrap">
        <table class="data">
          <thead>
            <tr>
              <th>标题</th>
              <th>类型</th>
              <th>可见角色</th>
              <th>登录弹窗</th>
              <th>状态</th>
              <th>发布时间</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="n in notices" :key="n.id">
              <td>
                <b>{{ n.title }}</b>
                <div class="notice-manage__snippet">{{ snippet(n.content) }}</div>
              </td>
              <td>
                <span class="tag" :class="`tag--${noticeTypeMeta(n.noticeType).tone}`">
                  {{ n.noticeTypeLabel }}
                </span>
              </td>
              <td>{{ roleLabel(n.targetRole) }}</td>
              <td>{{ n.isPopup === 1 ? '是' : '否' }}</td>
              <td>
                <span class="tag" :class="`tag--${noticeStatusMeta(n.status).tone}`">
                  {{ n.statusLabel }}
                </span>
              </td>
              <td>{{ n.publishTime ? formatDateTime(n.publishTime) : '—' }}</td>
              <td class="row">
                <button class="btn btn--link btn--sm" type="button" @click="openEdit(n)">编辑</button>
                <button
                  v-if="n.status !== 1"
                  class="btn btn--link btn--sm"
                  type="button"
                  @click="doPublish(n)"
                >发布</button>
                <button
                  v-if="n.status === 1"
                  class="btn btn--link btn--sm"
                  type="button"
                  @click="doOffline(n)"
                >下线</button>
                <button class="btn btn--link-danger btn--sm" type="button" @click="doRemove(n)">删除</button>
              </td>
            </tr>
            <tr v-if="!notices.length && !loading">
              <td colspan="7" class="empty">还没有公告，点右上角「新建公告」发布第一条。</td>
            </tr>
          </tbody>
        </table>
      </div>

      <div v-if="total > pageSize" class="notice-manage__pager">
        <button class="btn btn--ghost btn--sm" type="button" :disabled="page <= 1 || loading" @click="load(page - 1)">
          上一页
        </button>
        <span class="notice-manage__pager-text">
          第 {{ page }} / {{ Math.ceil(total / pageSize) }} 页 · 共 {{ total }} 条
        </span>
        <button
          class="btn btn--ghost btn--sm"
          type="button"
          :disabled="page >= Math.ceil(total / pageSize) || loading"
          @click="load(page + 1)"
        >
          下一页
        </button>
      </div>
    </section>

    <!-- 新建 / 编辑 -->
    <AppModal
      v-model="editorVisible"
      :title="form.id ? '编辑公告' : '新建公告'"
      width="640px"
    >
      <div class="field">
        <label class="field__label">标题 <span class="req">*</span></label>
        <input v-model.trim="form.title" class="input" maxlength="200" placeholder="一句话说清这条公告是什么" />
      </div>

      <div class="notice-manage__grid">
        <div class="field">
          <label class="field__label">类型</label>
          <select v-model.number="form.noticeType" class="input">
            <option :value="1">系统公告</option>
            <option :value="2">活动通知</option>
            <option :value="3">维护通知</option>
          </select>
        </div>
        <div class="field">
          <label class="field__label">可见角色</label>
          <select v-model="form.targetRole" class="input">
            <option value="ALL">全部用户</option>
            <option value="customer">仅客户（买家）</option>
            <option value="provider">仅服务商（卖家）</option>
            <option value="customer,provider">客户 + 服务商</option>
          </select>
        </div>
        <div class="field">
          <label class="field__label">登录后弹窗</label>
          <select v-model.number="form.isPopup" class="input">
            <option :value="1">是（主动弹出一次）</option>
            <option :value="0">否（只在公告列表里可见）</option>
          </select>
        </div>
      </div>

      <div class="field">
        <label class="field__label">正文 <span class="req">*</span></label>
        <textarea
          v-model="form.content"
          class="input notice-manage__textarea"
          rows="10"
          maxlength="20000"
          placeholder="支持换行。正文按纯文本渲染，不会解析 HTML。"
        />
        <span class="field__hint">{{ form.content.length }} / 20000</span>
      </div>

      <p v-if="form.id" class="field__hint">
        编辑已发布的公告不会改变它的发布时间 —— 否则改个错别字就会把它顶到历史列表最前面。
      </p>

      <template #footer>
        <button class="btn btn--ghost" type="button" @click="editorVisible = false">取消</button>
        <button class="btn btn--ghost" type="button" :disabled="saving" @click="submit(0)">
          存草稿
        </button>
        <button class="btn" type="button" :disabled="saving" @click="submit(1)">
          {{ saving ? '保存中…' : '发布' }}
        </button>
      </template>
    </AppModal>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import AppModal from '../components/AppModal.vue'
import { formatDateTime } from '../utils/format'
import { noticeStatusMeta, noticeTypeMeta } from '../utils/constants'
import { toast, toastError } from '../utils/toast'
import {
  deleteNotice,
  offlineNotice,
  pageAdminNotices,
  publishNotice,
  saveNotice
} from '../api/notice'

const loading = ref(false)
const saving = ref(false)
const notices = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(10)
const filters = reactive({ status: null, keyword: '' })

const editorVisible = ref(false)
const form = reactive(emptyForm())

function emptyForm() {
  return { id: null, title: '', content: '', noticeType: 1, targetRole: 'ALL', isPopup: 1 }
}

function snippet(text) {
  const oneLine = String(text || '').replace(/\s+/g, ' ').trim()
  return oneLine.length <= 60 ? oneLine : oneLine.slice(0, 60) + '…'
}

function roleLabel(role) {
  if (!role || role === 'ALL') return '全部用户'
  return role
    .split(',')
    .map((r) => (r === 'customer' ? '客户' : r === 'provider' ? '服务商' : r === 'admin' ? '管理员' : r))
    .join('、')
}

async function load(targetPage = 1) {
  loading.value = true
  try {
    const data = await pageAdminNotices({
      pageNum: targetPage,
      pageSize: pageSize.value,
      status: filters.status ?? undefined,
      // 空串会被 request.js 过滤掉，这里传 undefined 语义更明确
      keyword: filters.keyword || undefined
    })
    notices.value = data?.records || []
    total.value = Number(data?.total || 0)
    page.value = Number(data?.pageNum || targetPage)
  } catch (e) {
    toastError(e, '公告列表加载失败')
  } finally {
    loading.value = false
  }
}

function resetFilters() {
  filters.status = null
  filters.keyword = ''
  load(1)
}

function openCreate() {
  Object.assign(form, emptyForm())
  editorVisible.value = true
}

function openEdit(n) {
  Object.assign(form, {
    id: n.id,
    title: n.title,
    content: n.content,
    noticeType: n.noticeType ?? 1,
    targetRole: n.targetRole || 'ALL',
    isPopup: n.isPopup ?? 1
  })
  editorVisible.value = true
}

async function submit(status) {
  if (!form.title) return toast.warn('请填写标题')
  if (!form.content || !form.content.trim()) return toast.warn('请填写正文')

  saving.value = true
  try {
    await saveNotice({
      id: form.id || undefined,
      title: form.title,
      content: form.content,
      noticeType: form.noticeType,
      targetRole: form.targetRole,
      isPopup: form.isPopup,
      status
    })
    editorVisible.value = false
    toast.success(status === 1 ? '已发布' : '已存为草稿')
    await load(status === 1 ? 1 : page.value)
  } catch (e) {
    toastError(e, '保存失败')
  } finally {
    saving.value = false
  }
}

async function doPublish(n) {
  try {
    await publishNotice(n.id)
    toast.success('已发布')
    await load(page.value)
  } catch (e) {
    toastError(e, '发布失败')
  }
}

async function doOffline(n) {
  if (!window.confirm(`确定下线「${n.title}」吗？下线后用户端将看不到这条公告。`)) return
  try {
    await offlineNotice(n.id)
    toast.success('已下线')
    await load(page.value)
  } catch (e) {
    toastError(e, '下线失败')
  }
}

async function doRemove(n) {
  if (!window.confirm(`确定删除「${n.title}」吗？`)) return
  try {
    await deleteNotice(n.id)
    toast.success('已删除')
    await load(page.value)
  } catch (e) {
    toastError(e, '删除失败')
  }
}

onMounted(() => load(1))
</script>

<style scoped>
.notice-manage__snippet {
  margin-top: 3px;
  font-size: 11.5px;
  color: var(--ink-mute);
  line-height: 1.5;
}

.notice-manage__grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;
}

.notice-manage__textarea {
  font-family: inherit;
  font-size: 13px;
  line-height: 1.7;
  resize: vertical;
}

.notice-manage__pager {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 12px;
  margin-top: 14px;
}

.notice-manage__pager-text {
  font-size: 12px;
  color: var(--ink-mute);
}

@media (max-width: 900px) {
  .notice-manage__grid {
    grid-template-columns: 1fr;
  }
}
</style>
