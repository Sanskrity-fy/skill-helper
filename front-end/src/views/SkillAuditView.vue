<template>
  <div class="stack">
    <section class="card">
      <div class="card__head">
        <div>
          <h2 class="card__title">技能审核</h2>
          <p class="card__desc">
            对应 GET /service/skill/audit/page + PUT /service/skill/audit（需要 skill:audit）。
            这是跨用户的列表，卖家侧的 /service/skill/page 只看得到自己的技能
          </p>
        </div>
        <button class="btn btn--ghost btn--sm" :disabled="loading" @click="load">
          {{ loading ? '刷新中…' : '刷新' }}
        </button>
      </div>

      <div class="row" style="margin-bottom: 14px">
        <select v-model="query.status" class="select input--inline">
          <option value="0">待审核（0）</option>
          <option value="1">已上架（1）</option>
          <option value="2">已下架/驳回（2）</option>
          <option value="">全部状态</option>
        </select>
        <select v-model="query.categoryId" class="select input--inline">
          <option value="">全部类目</option>
          <option v-for="cat in categories" :key="cat.id" :value="String(cat.id)">
            {{ cat.categoryName }}
          </option>
        </select>
        <input
          v-model.trim="query.keyword"
          class="input input--inline"
          placeholder="技能标题关键字"
          @keyup.enter="search"
        />
        <button class="btn btn--ghost" @click="search">查询</button>
      </div>

      <div class="alert alert--info" style="margin-bottom: 14px">
        通过 = <code>status 1</code>（上架，客户才看得到）；驳回 = <code>status 2</code>（下架）。
        卖家自己无法把技能置为上架，所以审核是技能上架的唯一入口。
      </div>

      <div v-if="loading" class="loading">加载中…</div>
      <div v-else-if="!rows.length" class="empty">没有符合条件的技能</div>
      <div v-else class="table-wrap">
        <table class="data">
          <thead>
            <tr>
              <th style="width: 62px">封面</th>
              <th>技能</th>
              <th style="width: 150px">类目</th>
              <th style="width: 96px">单价</th>
              <th style="width: 96px">状态</th>
              <th style="width: 145px">提交时间</th>
              <th style="width: 160px">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in rows" :key="row.id">
              <td>
                <img v-if="row.coverImg" :src="row.coverImg" class="thumb" alt="封面" />
                <span v-else class="thumb" style="display: grid; place-items: center; color: var(--ink-mute)">
                  无
                </span>
              </td>
              <td>
                <div class="cell-strong">{{ row.skillTitle }}</div>
                <div class="cell-mute" style="font-size: 12px">
                  ID {{ row.id }} · 卖家 userId {{ row.userId }}
                </div>
                <div v-if="row.skillDesc" class="cell-mute" style="font-size: 12px">
                  {{ row.skillDesc.slice(0, 60) }}{{ row.skillDesc.length > 60 ? '…' : '' }}
                </div>
              </td>
              <td class="cell-mute">{{ categoryName(row.categoryId) }}</td>
              <td>{{ formatPrice(row.price) }}</td>
              <td>
                <span class="tag" :class="`tag--${skillStatusMeta(row.status).tone}`">
                  {{ skillStatusMeta(row.status).label }}
                </span>
              </td>
              <td class="cell-mute">{{ formatDateTime(row.createTime) }}</td>
              <td class="actions">
                <button
                  class="btn--link"
                  :disabled="row.status === 1"
                  @click="audit(row, 1)"
                >
                  通过上架
                </button>
                <span class="cell-mute"> | </span>
                <button
                  class="btn--link btn--link-danger"
                  :disabled="row.status === 2"
                  @click="audit(row, 2)"
                >
                  驳回下架
                </button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <PaginationBar
        :page-num="pageNum"
        :page-size="pageSize"
        :total="total"
        @change="onPageChange"
      />
    </section>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import PaginationBar from '../components/PaginationBar.vue'
import { listEnabledCategories } from '../api/category'
import { auditSkill, pageAuditSkills } from '../api/skill'
import { skillStatusMeta } from '../utils/constants'
import { formatDateTime, formatPrice } from '../utils/format'
import { toast, toastError } from '../utils/toast'

const rows = ref([])
const categories = ref([])
const loading = ref(false)
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
// 默认只看待审核：审核页最常见的用法就是「把 0 的都处理掉」
const query = reactive({ status: '0', categoryId: '', keyword: '' })

function categoryName(id) {
  return categories.value.find((c) => c.id === id)?.categoryName ?? `#${id ?? '-'}`
}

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
    const data = await pageAuditSkills({
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      status: query.status === '' ? undefined : query.status,
      categoryId: query.categoryId || undefined,
      keyword: query.keyword || undefined
    })
    rows.value = data?.records ?? []
    total.value = Number(data?.total ?? 0)
  } catch (e) {
    rows.value = []
    total.value = 0
    toastError(e, '待审核列表加载失败')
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

async function audit(row, status) {
  const action = status === 1 ? '通过（上架）' : '驳回（下架）'
  if (!window.confirm(`确认对「${row.skillTitle}」执行 ${action}？`)) return
  try {
    await auditSkill({ id: row.id, status })
    toast.success(`已${status === 1 ? '通过并上架' : '驳回下架'}`)
    load()
  } catch (e) {
    toastError(e, '审核失败')
  }
}

onMounted(() => {
  loadCategories()
  load()
})
</script>
