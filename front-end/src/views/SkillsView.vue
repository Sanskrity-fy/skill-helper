<template>
  <div class="stack">
    <section class="card">
      <div class="card__head">
        <div>
          <h2 class="card__title">我的技能</h2>
          <p class="card__desc">
            对应 /service/skill/page —— 结果永远被限制在当前登录用户名下；发布后状态固定为「待审核」
          </p>
        </div>
        <button class="btn" @click="openCreate">+ 发布技能</button>
      </div>

      <div class="row" style="margin-bottom: 14px">
        <select v-model="query.categoryId" class="select input--inline">
          <option value="">全部类目</option>
          <option v-for="cat in categories" :key="cat.id" :value="String(cat.id)">
            {{ cat.categoryName }}
          </option>
        </select>
        <select v-model="query.status" class="select input--inline">
          <option value="">全部状态</option>
          <option v-for="opt in SKILL_STATUS_OPTIONS" :key="opt.value" :value="String(opt.value)">
            {{ opt.label }}
          </option>
        </select>
        <input
          v-model.trim="query.keyword"
          class="input input--inline"
          placeholder="技能标题关键字"
          @keyup.enter="search"
        />
        <button class="btn btn--ghost" @click="search">查询</button>
        <button class="btn btn--link" @click="resetQuery">重置</button>
      </div>

      <div v-if="loading" class="loading">加载中…</div>
      <div v-else-if="!rows.length" class="empty">
        还没有技能。点击右上角「发布技能」，发布后由管理端审核（status=0 待审核）。
      </div>
      <div v-else class="table-wrap">
        <table class="data">
          <thead>
            <tr>
              <th style="width: 62px">封面</th>
              <th>技能</th>
              <th style="width: 140px">类目</th>
              <th style="width: 100px">单价</th>
              <th style="width: 100px">状态</th>
              <th style="width: 150px">更新时间</th>
              <th style="width: 230px">操作</th>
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
                <div class="cell-mute" style="font-size: 12px">ID {{ row.id }} · 用户 {{ row.userId }}</div>
              </td>
              <td class="cell-mute">{{ categoryName(row.categoryId) }}</td>
              <td>{{ formatPrice(row.price) }}</td>
              <td>
                <span class="tag" :class="`tag--${skillStatusMeta(row.status).tone}`">
                  {{ skillStatusMeta(row.status).label }}
                </span>
              </td>
              <td class="cell-mute">{{ formatDateTime(row.updateTime) }}</td>
              <td class="actions">
                <button class="btn--link" @click="openEdit(row)">编辑</button>
                <span class="cell-mute"> | </span>
                <button
                  v-if="row.status === 1"
                  class="btn--link"
                  @click="changeShelf(row, 2)"
                >
                  下架
                </button>
                <button
                  v-else-if="row.status === 2"
                  class="btn--link"
                  @click="changeShelf(row, 0)"
                >
                  重新提交审核
                </button>
                <span v-else class="cell-mute" title="待审核的技能不能自行改状态">待审核…</span>
                <span class="cell-mute"> | </span>
                <button class="btn--link btn--link-danger" @click="remove(row)">删除</button>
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

    <section class="card">
      <div class="card__head">
        <div>
          <h2 class="card__title">已删除的技能</h2>
          <p class="card__desc">
            列表接口只返回未删除数据（is_deleted = 0），恢复需要知道 id：PUT /service/skill/recover/{id}
          </p>
        </div>
      </div>
      <div class="row">
        <input v-model.trim="recoverId" class="input input--inline" placeholder="要恢复的技能 ID" />
        <button class="btn btn--ghost" @click="recover">恢复</button>
      </div>
    </section>

    <AppModal v-model="modalVisible" :title="editing ? `编辑技能 #${form.id}` : '发布技能'" width="560px">
      <form @submit.prevent="save">
        <div class="field">
          <label class="field__label">类目<span class="req">*</span></label>
          <select v-model="form.categoryId" class="select">
            <option value="">请选择类目（来自 /service/category/list）</option>
            <option v-for="cat in categories" :key="cat.id" :value="cat.id">
              {{ cat.categoryName }}
            </option>
          </select>
          <span class="field__hint">
            只能选启用中的类目；后端还会再校验一次「类目存在且未禁用」
          </span>
        </div>

        <div class="field">
          <label class="field__label">技能标题<span class="req">*</span></label>
          <input v-model.trim="form.skillTitle" class="input" maxlength="200" placeholder="最多 200 字" />
        </div>

        <div class="field">
          <label class="field__label">技能描述</label>
          <textarea v-model="form.skillDesc" class="textarea" placeholder="服务内容、交付形式、周期等"></textarea>
        </div>

        <div class="field">
          <label class="field__label">单价（元）<span class="req">*</span></label>
          <input v-model="form.price" class="input" inputmode="decimal" placeholder="如 199.00，最多两位小数" />
          <span class="field__hint">后端要求 &gt; 0，且小数位最多 2 位（price.scale() &gt; 2 会报错）</span>
        </div>

        <div class="field">
          <label class="field__label">封面图</label>
          <div class="row">
            <button type="button" class="btn btn--ghost btn--sm" :disabled="uploading" @click="pickCover">
              {{ uploading ? '上传中…' : '上传封面' }}
            </button>
            <input v-model.trim="form.coverImg" class="input" style="flex: 1; min-width: 200px" placeholder="上传后自动填入 URL" />
          </div>
          <input ref="coverInput" type="file" accept="image/*" hidden @change="onCoverChange" />
          <img v-if="form.coverImg" :src="form.coverImg" class="cover-preview" alt="封面预览" />
          <span class="field__hint">POST /service/skill/uploadCover（OSS），限制 5MB</span>
        </div>

        <div class="alert alert--info">
          技能状态只有管理端能置为「上架」：新发布的技能是 0 待审核，
          你可以在待审核阶段编辑内容，审核通过后可以下架，下架后可以「重新提交审核」。
          想让技能上架，请等运营在「技能审核」里通过。
        </div>

        <div class="row row--end">
          <button type="button" class="btn btn--ghost" @click="modalVisible = false">取消</button>
          <button type="submit" class="btn" :disabled="saving">{{ saving ? '提交中…' : '保存' }}</button>
        </div>
      </form>
    </AppModal>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import AppModal from '../components/AppModal.vue'
import PaginationBar from '../components/PaginationBar.vue'
import { listEnabledCategories } from '../api/category'
import {
  addSkill,
  deleteSkill,
  pageSkills,
  recoverSkill,
  updateSkill,
  uploadCover
} from '../api/skill'
import { SKILL_STATUS_OPTIONS, skillStatusMeta } from '../utils/constants'
import { formatDateTime, formatPrice } from '../utils/format'
import { toast, toastError } from '../utils/toast'

const rows = ref([])
const categories = ref([])
const loading = ref(false)
const saving = ref(false)
const uploading = ref(false)
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const query = reactive({ categoryId: '', status: '', keyword: '' })

const modalVisible = ref(false)
const editing = ref(false)
const coverInput = ref(null)
const recoverId = ref('')

const emptyForm = () => ({
  id: null,
  categoryId: '',
  skillTitle: '',
  skillDesc: '',
  price: '',
  coverImg: ''
})
const form = reactive(emptyForm())

function categoryName(id) {
  return categories.value.find((c) => c.id === id)?.categoryName ?? `#${id ?? '-'}`
}

async function loadCategories() {
  try {
    categories.value = (await listEnabledCategories()) ?? []
  } catch (e) {
    toastError(e, '类目加载失败')
  }
}

async function load() {
  loading.value = true
  try {
    const data = await pageSkills({
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      categoryId: query.categoryId || undefined,
      status: query.status === '' ? undefined : query.status,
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

function resetQuery() {
  query.categoryId = ''
  query.status = ''
  query.keyword = ''
  search()
}

function onPageChange(page, size) {
  pageNum.value = page
  if (size) pageSize.value = size
  load()
}

function openCreate() {
  editing.value = false
  Object.assign(form, emptyForm())
  modalVisible.value = true
}

function openEdit(row) {
  editing.value = true
  Object.assign(form, {
    id: row.id,
    categoryId: row.categoryId,
    skillTitle: row.skillTitle,
    skillDesc: row.skillDesc ?? '',
    price: row.price,
    coverImg: row.coverImg ?? ''
  })
  modalVisible.value = true
}

function pickCover() {
  coverInput.value?.click()
}

async function onCoverChange(event) {
  const file = event.target.files?.[0]
  event.target.value = ''
  if (!file) return
  uploading.value = true
  try {
    const url = await uploadCover(file)
    form.coverImg = url
    toast.success('封面已上传')
  } catch (e) {
    toastError(e, '封面上传失败')
  } finally {
    uploading.value = false
  }
}

async function save() {
  if (!form.categoryId) {
    toast.warn('请选择类目')
    return
  }
  if (!form.skillTitle) {
    toast.warn('请填写技能标题')
    return
  }
  if (!form.price || Number(form.price) <= 0) {
    toast.warn('单价必须大于 0')
    return
  }
  if (!/^\d+(\.\d{1,2})?$/.test(String(form.price))) {
    toast.warn('单价最多两位小数')
    return
  }

  saving.value = true
  try {
    const payload = {
      categoryId: Number(form.categoryId),
      skillTitle: form.skillTitle,
      skillDesc: form.skillDesc || null,
      price: Number(form.price),
      coverImg: form.coverImg || null
    }
    if (editing.value) {
      // 不带 status：状态迁移由下面的 changeShelf 单独走，
      // 混在编辑里提交容易被后端状态机拒绝（也就说不上"保存失败"还是"状态非法"）
      await updateSkill({ ...payload, id: form.id })
      toast.success('技能已更新')
    } else {
      await addSkill(payload)
      toast.success('已提交，状态为待审核')
    }
    modalVisible.value = false
    load()
  } catch (e) {
    toastError(e, '保存失败')
  } finally {
    saving.value = false
  }
}

/**
 * 卖家可做的状态迁移（与后端 validateSellerStatusTransition 一一对应）：
 *   1 上架 -> 2 下架
 *   2 下架 -> 0 重新提交审核
 * 「上架」只能由管理端审核产生，这里刻意不提供入口。
 */
async function changeShelf(row, target) {
  const labels = { 2: '下架', 0: '重新提交审核' }
  if (!window.confirm(`确认将「${row.skillTitle}」${labels[target] ?? '改状态'}？`)) return
  try {
    await updateSkill({ id: row.id, status: target })
    toast.success(target === 2 ? '已下架' : '已重新提交审核，等待管理端审核')
    load()
  } catch (e) {
    toastError(e, '操作失败')
  }
}

async function remove(row) {
  if (!window.confirm(`确认删除技能「${row.skillTitle}」？逻辑删除后可通过 ID 恢复。`)) return
  try {
    await deleteSkill(row.id)
    toast.success('已删除')
    if (rows.value.length === 1 && pageNum.value > 1) pageNum.value -= 1
    load()
  } catch (e) {
    toastError(e, '删除失败')
  }
}

async function recover() {
  const id = Number(recoverId.value)
  if (!id) {
    toast.warn('请输入技能 ID')
    return
  }
  try {
    await recoverSkill(id)
    toast.success('已恢复')
    recoverId.value = ''
    load()
  } catch (e) {
    toastError(e, '恢复失败')
  }
}

onMounted(() => {
  loadCategories()
  load()
})
</script>

<style scoped>
.cover-preview {
  margin-top: 10px;
  width: 120px;
  height: 120px;
  object-fit: cover;
  border-radius: 10px;
  border: 1px solid var(--line);
}
</style>
