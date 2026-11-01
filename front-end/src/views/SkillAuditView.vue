<template>
  <div class="stack">
    <section class="card">
      <div class="card__head">
        <div>
          <h2 class="card__title">技能审核</h2>
          <p class="card__desc">
            GET /service/skill/audit/page + PUT /service/skill/audit + GET
            /service/skill/audit/trail/{id}（需要 <code>skill:audit</code>）。
            这是跨用户的列表，卖家侧的 /service/skill/page 只看得到自己的技能
          </p>
        </div>
        <button class="btn btn--ghost btn--sm" :disabled="loading" @click="load">
          {{ loading ? '刷新中…' : '刷新' }}
        </button>
      </div>

      <div class="row" style="margin-bottom: 14px">
        <select v-model="query.status" class="select input--inline" @change="search">
          <option value="0">待审核</option>
          <option value="1">已上架</option>
          <option value="2">已下架</option>
          <option value="3">已驳回</option>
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
        <b>通过</b> = status 1（上架，客户才看得到）；<b>驳回</b> = status 3（内容不合规，
        卖家可见理由并可改完重提）；<b>强制下架</b> = status 2（已上架后发现违规）。
        驳回与强制下架都<b>必须填写理由</b>，否则卖家不知道该改什么。
        每次操作都会写一条审核流水，可在「审核记录」里追溯。
      </div>

      <div v-if="loading" class="loading">加载中…</div>
      <div v-else-if="!rows.length" class="empty">没有符合条件的技能</div>
      <div v-else class="table-wrap">
        <table class="data">
          <thead>
            <tr>
              <th style="width: 62px">封面</th>
              <th>技能</th>
              <th style="width: 130px">类目</th>
              <th style="width: 90px">单价</th>
              <th style="width: 90px">交付周期</th>
              <th style="width: 92px">状态</th>
              <th style="width: 145px">提交时间</th>
              <th style="width: 200px">操作</th>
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
                <div v-if="row.deliverStandard" class="cell-mute" style="font-size: 12px">
                  交付标准：{{ row.deliverStandard }}
                </div>
                <div v-if="row.skillDesc" class="cell-mute" style="font-size: 12px">
                  {{ row.skillDesc.slice(0, 60) }}{{ row.skillDesc.length > 60 ? '…' : '' }}
                </div>
                <div v-if="row.status === 3 && row.rejectReason" class="reject-reason">
                  驳回理由：{{ row.rejectReason }}
                </div>
              </td>
              <td class="cell-mute">{{ categoryName(row.categoryId) }}</td>
              <td>{{ formatPrice(row.price) }}</td>
              <td class="cell-mute">{{ row.deliverCycle ? `${row.deliverCycle} 天` : '—' }}</td>
              <td>
                <span class="tag" :class="`tag--${skillStatusMeta(row.status).tone}`">
                  {{ row.statusDesc || skillStatusMeta(row.status).label }}
                </span>
              </td>
              <td class="cell-mute">{{ formatDateTime(row.createTime) }}</td>
              <td class="actions">
                <button
                  v-if="row.status !== 1"
                  class="btn--link"
                  :disabled="acting === row.id"
                  @click="approve(row)"
                >
                  通过上架
                </button>
                <button
                  v-if="row.status !== 3"
                  class="btn--link btn--link-danger"
                  :disabled="acting === row.id"
                  @click="openReject(row, 3)"
                >
                  驳回
                </button>
                <button
                  v-if="row.status === 1"
                  class="btn--link btn--link-danger"
                  :disabled="acting === row.id"
                  @click="openReject(row, 2)"
                >
                  强制下架
                </button>
                <span class="cell-mute"> | </span>
                <button class="btn--link" @click="openTrail(row)">审核记录</button>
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

    <!-- 驳回 / 强制下架：理由必填（后端也会校验，这里先挡一次减少无谓往返） -->
    <AppModal v-model="rejectVisible" :title="rejectMode === 3 ? '驳回技能' : '强制下架技能'" width="520px">
      <div v-if="rejectTarget" class="stack" style="gap: 12px">
        <div class="alert" :class="rejectMode === 3 ? 'alert--warn' : 'alert--danger'">
          <template v-if="rejectMode === 3">
            驳回后该技能不再展示，卖家能看到理由、改完可重新提交审核。
          </template>
          <template v-else>
            强制下架用于「已上架后才发现违规」的情况，卖家同样能看到理由。
          </template>
        </div>

        <dl class="kv">
          <dt>技能</dt>
          <dd>{{ rejectTarget.skillTitle }}</dd>
          <dt>卖家</dt>
          <dd>userId {{ rejectTarget.userId }}</dd>
        </dl>

        <div class="field" style="margin-bottom: 0">
          <label class="field__label">理由<span class="req">*</span></label>
          <textarea
            v-model.trim="rejectReason"
            class="textarea"
            maxlength="500"
            placeholder="如：封面含二维码 / 描述含站外联系方式 / 与类目不符"
            style="min-height: 70px"
          ></textarea>
        </div>
      </div>

      <template #footer>
        <button class="btn btn--ghost" @click="rejectVisible = false">取消</button>
        <button class="btn btn--danger" :disabled="acting !== null || !rejectReason" @click="confirmReject">
          {{ acting !== null ? '提交中…' : '确认' }}
        </button>
      </template>
    </AppModal>

    <!-- 审核流水：需求「实现审核过程可追溯」 -->
    <AppModal v-model="trailVisible" :title="`审核记录 · ${trailTarget?.skillTitle ?? ''}`" width="620px">
      <div v-if="trailLoading" class="loading">加载中…</div>
      <div v-else-if="!trail.length" class="empty">暂无审核记录（这个技能是在流水表上线前创建的）</div>
      <ul v-else class="trail">
        <li v-for="log in trail" :key="log.id">
          <span class="trail__time">{{ formatDateTime(log.createTime) }}</span>
          <div class="trail__body">
            <div class="row" style="gap: 8px; flex-wrap: wrap">
              <b>{{ log.actionDesc || log.action }}</b>
              <span class="tag tag--muted">
                {{ log.beforeStatusDesc || '—' }} → {{ log.afterStatusDesc }}
              </span>
              <span class="cell-mute" style="font-size: 12px">
                {{ log.operatorName || `用户${log.operatorId}` }}
              </span>
            </div>
            <div v-if="log.reason" class="trail__reason">{{ log.reason }}</div>
          </div>
        </li>
      </ul>
      <template #footer>
        <button class="btn btn--ghost" @click="trailVisible = false">关闭</button>
      </template>
    </AppModal>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import AppModal from '../components/AppModal.vue'
import PaginationBar from '../components/PaginationBar.vue'
import { listEnabledCategories } from '../api/category'
import { auditSkill, getAuditTrail, pageAuditSkills } from '../api/skill'
import { skillStatusMeta } from '../utils/constants'
import { formatDateTime, formatPrice } from '../utils/format'
import { toast, toastError } from '../utils/toast'

const rows = ref([])
const categories = ref([])
const loading = ref(false)
const acting = ref(null)
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
// 默认只看待审核：审核页最常见的用法就是「把 0 的都处理掉」
const query = reactive({ status: '0', categoryId: '', keyword: '' })

const rejectVisible = ref(false)
const rejectTarget = ref(null)
const rejectMode = ref(3)
const rejectReason = ref('')

const trailVisible = ref(false)
const trailTarget = ref(null)
const trail = ref([])
const trailLoading = ref(false)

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
    toastError(e, '技能列表加载失败')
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

async function approve(row) {
  if (!window.confirm(`确认通过「${row.skillTitle}」并上架？`)) return
  acting.value = row.id
  try {
    await auditSkill({ id: row.id, status: 1 })
    toast.success('已通过并上架')
    load()
  } catch (e) {
    toastError(e, '审核失败')
  } finally {
    acting.value = null
  }
}

function openReject(row, mode) {
  rejectTarget.value = row
  rejectMode.value = mode
  rejectReason.value = ''
  rejectVisible.value = true
}

async function confirmReject() {
  if (!rejectReason.value) {
    toast.warn('请填写理由')
    return
  }
  acting.value = rejectTarget.value.id
  try {
    await auditSkill({
      id: rejectTarget.value.id,
      status: rejectMode.value,
      rejectReason: rejectReason.value
    })
    toast.success(rejectMode.value === 3 ? '已驳回' : '已强制下架')
    rejectVisible.value = false
    load()
  } catch (e) {
    toastError(e, '操作失败')
  } finally {
    acting.value = null
  }
}

async function openTrail(row) {
  trailTarget.value = row
  trailVisible.value = true
  trailLoading.value = true
  trail.value = []
  try {
    trail.value = (await getAuditTrail(row.id)) ?? []
  } catch (e) {
    toastError(e, '审核记录加载失败')
  } finally {
    trailLoading.value = false
  }
}

onMounted(() => {
  loadCategories()
  load()
})
</script>

<style scoped>
.reject-reason {
  margin-top: 3px;
  font-size: 12px;
  color: var(--danger);
  background: var(--danger-soft);
  border-radius: 6px;
  padding: 2px 7px;
  display: inline-block;
  max-width: 320px;
}

.trail {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.trail li {
  display: flex;
  gap: 12px;
  align-items: flex-start;
}

.trail__time {
  flex: 0 0 128px;
  font-size: 12px;
  color: var(--ink-mute);
  padding-top: 2px;
}

.trail__body {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
  border-left: 2px solid var(--line);
  padding-left: 12px;
}

.trail__reason {
  font-size: 12.5px;
  color: var(--danger);
  background: var(--danger-soft);
  border-radius: 6px;
  padding: 5px 9px;
  line-height: 1.6;
}
</style>
