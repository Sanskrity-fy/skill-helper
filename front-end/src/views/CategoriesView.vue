<template>
  <div class="stack">
    <section class="card">
      <div class="card__head">
        <div>
          <h2 class="card__title">技能类目</h2>
          <p class="card__desc">
            对应 /service/category/page（需要 skill:category:manage）。这是运营端视角，能看到禁用类目
          </p>
        </div>
        <button class="btn" @click="openCreate">+ 新增类目</button>
      </div>

      <div class="row" style="margin-bottom: 14px">
        <select v-model="query.parentId" class="select input--inline">
          <option value="">全部层级</option>
          <option value="0">仅一级类目（parentId=0）</option>
          <option v-for="cat in parentOptions" :key="cat.id" :value="String(cat.id)">
            {{ cat.categoryName }} 的子类目
          </option>
        </select>
        <select v-model="query.status" class="select input--inline">
          <option value="">全部状态</option>
          <option value="1">启用</option>
          <option value="0">禁用</option>
        </select>
        <input
          v-model.trim="query.keyword"
          class="input input--inline"
          placeholder="类目名称关键字"
          @keyup.enter="search"
        />
        <button class="btn btn--ghost" @click="search">查询</button>
        <button class="btn btn--link" @click="resetQuery">重置</button>
      </div>

      <div v-if="loading" class="loading">加载中…</div>
      <div v-else-if="!rows.length" class="empty">暂无类目数据。先用「新增类目」建一个一级类目。</div>
      <div v-else class="table-wrap">
        <table class="data">
          <thead>
            <tr>
              <th style="width: 70px">ID</th>
              <th>类目名称</th>
              <th style="width: 170px">父类目</th>
              <th style="width: 80px">排序</th>
              <th style="width: 90px">状态</th>
              <th style="width: 150px">创建时间</th>
              <th style="width: 150px">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in rows" :key="row.id">
              <td class="cell-mute">{{ row.id }}</td>
              <td class="cell-strong">{{ row.categoryName }}</td>
              <td class="cell-mute">
                {{ row.parentId === 0 ? '根类目' : categoryName(row.parentId) }}
              </td>
              <td>{{ row.sort }}</td>
              <td>
                <span class="tag" :class="`tag--${categoryStatusMeta(row.status).tone}`">
                  {{ categoryStatusMeta(row.status).label }}
                </span>
              </td>
              <td class="cell-mute">{{ formatDateTime(row.createTime) }}</td>
              <td class="actions">
                <button class="btn--link" @click="openEdit(row)">编辑</button>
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
          <h2 class="card__title">恢复已删除类目</h2>
          <p class="card__desc">PUT /service/category/recover/{id}；分页接口默认只查 is_deleted = 0</p>
        </div>
      </div>
      <div class="row">
        <input v-model.trim="recoverId" class="input input--inline" placeholder="要恢复的类目 ID" />
        <button class="btn btn--ghost" @click="recover">恢复</button>
        <span class="cell-mute">
          提示：父类目下还有子类目时，删除会被后端挡下（先删子类目）
        </span>
      </div>
    </section>

    <AppModal v-model="modalVisible" :title="editing ? `编辑类目 #${form.id}` : '新增类目'" width="480px">
      <form @submit.prevent="save">
        <div class="field">
          <label class="field__label">类目名称<span class="req">*</span></label>
          <input v-model.trim="form.categoryName" class="input" placeholder="如 设计与创意" />
        </div>

        <div class="field">
          <label class="field__label">父类目</label>
          <select v-model="form.parentId" class="select">
            <option value="0">无（作为一级类目）</option>
            <option
              v-for="cat in parentOptions"
              :key="cat.id"
              :value="String(cat.id)"
              :disabled="editing && cat.id === form.id"
            >
              {{ cat.categoryName }}
            </option>
          </select>
          <span class="field__hint">新增时不传 parentId 后端按 0（根类目）处理</span>
        </div>

        <div class="field">
          <label class="field__label">排序</label>
          <input v-model="form.sort" class="input" inputmode="numeric" placeholder="数字越小越靠前，默认 0" />
        </div>

        <div class="field">
          <label class="field__label">状态</label>
          <select v-model="form.status" class="select">
            <option :value="1">启用（1）</option>
            <option :value="0">禁用（0）</option>
          </select>
          <span class="field__hint">只返回启用类目的 /service/category/list 会过滤掉禁用项</span>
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
import { computed, onMounted, reactive, ref } from 'vue'
import AppModal from '../components/AppModal.vue'
import PaginationBar from '../components/PaginationBar.vue'
import {
  addCategory,
  deleteCategory,
  listEnabledCategories,
  pageCategories,
  recoverCategory,
  updateCategory
} from '../api/category'
import { categoryStatusMeta } from '../utils/constants'
import { formatDateTime } from '../utils/format'
import { toast, toastError } from '../utils/toast'

const rows = ref([])
const enabled = ref([])
const loading = ref(false)
const saving = ref(false)
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const query = reactive({ parentId: '', status: '', keyword: '' })

const modalVisible = ref(false)
const editing = ref(false)
const recoverId = ref('')

const emptyForm = () => ({ id: null, categoryName: '', parentId: '0', sort: 0, status: 1 })
const form = reactive(emptyForm())

/** 父类目下拉：优先用启用列表；当前页里的类目也并进去，避免编辑时看不到自己的父级名 */
const parentOptions = computed(() => {
  const map = new Map()
  ;[...enabled.value, ...rows.value].forEach((c) => {
    if (c && c.id && !map.has(c.id)) map.set(c.id, c)
  })
  return [...map.values()].sort((a, b) => (a.sort ?? 0) - (b.sort ?? 0))
})

function categoryName(id) {
  if (id === 0) return '根类目'
  return parentOptions.value.find((c) => c.id === id)?.categoryName ?? `#${id}`
}

async function loadEnabled() {
  try {
    enabled.value = (await listEnabledCategories()) ?? []
  } catch (e) {
    // 这个接口不加权限，失败通常意味着网关注册/服务没起来
    toastError(e, '启用类目列表加载失败')
  }
}

async function load() {
  loading.value = true
  try {
    const data = await pageCategories({
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      parentId: query.parentId === '' ? undefined : query.parentId,
      status: query.status === '' ? undefined : query.status,
      keyword: query.keyword || undefined
    })
    rows.value = data?.records ?? []
    total.value = Number(data?.total ?? 0)
  } catch (e) {
    rows.value = []
    total.value = 0
    toastError(e, '类目分页加载失败')
  } finally {
    loading.value = false
  }
}

function search() {
  pageNum.value = 1
  load()
}

function resetQuery() {
  query.parentId = ''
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
    categoryName: row.categoryName,
    parentId: String(row.parentId ?? 0),
    sort: row.sort ?? 0,
    status: row.status ?? 1
  })
  modalVisible.value = true
}

async function save() {
  if (!form.categoryName) {
    toast.warn('类目名称不能为空')
    return
  }
  saving.value = true
  try {
    const payload = {
      categoryName: form.categoryName,
      parentId: Number(form.parentId),
      sort: form.sort === '' ? 0 : Number(form.sort),
      status: Number(form.status)
    }
    if (editing.value) {
      await updateCategory({ ...payload, id: form.id })
      toast.success('类目已更新')
    } else {
      await addCategory(payload)
      toast.success('类目已新增')
    }
    modalVisible.value = false
    load()
    loadEnabled()
  } catch (e) {
    toastError(e, '保存失败')
  } finally {
    saving.value = false
  }
}

async function remove(row) {
  if (!window.confirm(`确认删除类目「${row.categoryName}」？`)) return
  try {
    await deleteCategory(row.id)
    toast.success('已删除')
    load()
    loadEnabled()
  } catch (e) {
    toastError(e, '删除失败')
  }
}

async function recover() {
  const id = Number(recoverId.value)
  if (!id) {
    toast.warn('请输入类目 ID')
    return
  }
  try {
    await recoverCategory(id)
    toast.success('已恢复')
    recoverId.value = ''
    load()
    loadEnabled()
  } catch (e) {
    toastError(e, '恢复失败')
  }
}

onMounted(() => {
  loadEnabled()
  load()
})
</script>
