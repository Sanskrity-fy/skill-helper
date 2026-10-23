<template>
  <div class="stack">
    <section class="card">
      <div class="card__head">
        <div>
          <h2 class="card__title">用户列表</h2>
          <p class="card__desc">
            对应 GET /user/page（需要 user:manage）。返回 TUserAdminVo，角色由 SQL 一次 GROUP_CONCAT
            带出，不再逐行查询；已从「一次拉全表」改为分页（每页上限 100）
          </p>
        </div>
        <button class="btn" @click="openCreate">+ 新增用户</button>
      </div>

      <div class="row" style="margin-bottom: 14px">
        <input
          v-model.trim="query.phone"
          class="input input--inline"
          placeholder="手机号（模糊）"
          @keyup.enter="load"
        />
        <select v-model="query.roleId" class="select input--inline">
          <option value="">全部角色</option>
          <option v-for="role in allRoles" :key="role.id" :value="String(role.id)">
            {{ role.roleName }} ({{ role.roleCode }})
          </option>
        </select>
        <button class="btn btn--ghost" @click="search">查询</button>
        <button class="btn btn--link" @click="reset">重置</button>
      </div>

      <div v-if="roleLoadHint" class="alert alert--warn" style="margin-bottom: 12px">
        {{ roleLoadHint }}
      </div>

      <div v-if="loading" class="loading">加载中…</div>
      <div v-else-if="!rows.length" class="empty">没有匹配的用户</div>
      <div v-else class="table-wrap">
        <table class="data">
          <thead>
            <tr>
              <th style="width: 56px">ID</th>
              <th style="width: 130px">账号</th>
              <th style="width: 130px">手机号</th>
              <th>角色</th>
              <th style="width: 84px">状态</th>
              <th style="width: 145px">创建时间</th>
              <th style="width: 210px">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in rows" :key="row.id">
              <td class="cell-mute">{{ row.id }}</td>
              <td class="cell-strong">{{ row.username }}</td>
              <td>{{ row.phone }}</td>
              <td>
                <div v-if="row.roles?.length" class="chips">
                  <span v-for="code in row.roles" :key="code" class="tag tag--info">
                    {{ roleCodeLabel(code) }}
                  </span>
                </div>
                <span v-else class="tag tag--warn">未分配角色</span>
              </td>
              <td>
                <span class="tag" :class="row.status === 1 ? 'tag--ok' : 'tag--danger'">
                  {{ ACCOUNT_STATUS_LABEL[row.status] || '未知' }}
                </span>
              </td>
              <td class="cell-mute">{{ formatDateTime(row.createTime) }}</td>
              <td class="actions">
                <button class="btn--link" @click="openEdit(row)">编辑</button>
                <span class="cell-mute"> | </span>
                <button class="btn--link" @click="openRoles(row)">分配角色</button>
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

    <AppModal v-model="modalVisible" :title="editing ? `编辑用户 #${form.id}` : '新增用户'" width="520px">
      <form @submit.prevent="save">
        <div class="field">
          <label class="field__label">账号<span class="req">*</span></label>
          <input v-model.trim="form.username" class="input" :disabled="editing" />
          <span v-if="editing" class="field__hint">更新接口不能改账号；角色请用「分配角色」</span>
        </div>
        <div class="field">
          <label class="field__label">手机号<span class="req">*</span></label>
          <input v-model.trim="form.phone" class="input" maxlength="11" />
        </div>
        <div v-if="!editing" class="field">
          <label class="field__label">初始密码<span class="req">*</span></label>
          <input v-model="form.password" class="input" type="password" placeholder="至少 6 位" />
        </div>
        <div v-if="!editing" class="field">
          <label class="field__label">角色<span class="req">*</span></label>
          <select v-model="form.roleId" class="select">
            <option :value="null">请选择角色</option>
            <option v-for="role in allRoles" :key="role.id" :value="role.id">
              {{ role.roleName }} ({{ role.roleCode }})
            </option>
          </select>
          <span class="field__hint">
            管理端新增允许选择任意已存在角色（含管理员）；自助注册只能选客户/卖家
          </span>
        </div>
        <div class="field">
          <label class="field__label">真实姓名</label>
          <input v-model.trim="form.realName" class="input" />
        </div>
        <div class="field">
          <label class="field__label">账户状态</label>
          <select v-model="form.status" class="select">
            <option :value="1">正常（1）</option>
            <option :value="0">禁用（0）</option>
          </select>
        </div>
        <div class="row row--end">
          <button type="button" class="btn btn--ghost" @click="modalVisible = false">取消</button>
          <button type="submit" class="btn" :disabled="saving">{{ saving ? '提交中…' : '保存' }}</button>
        </div>
      </form>
    </AppModal>

    <AppModal v-model="roleVisible" :title="`分配角色 · ${currentUser?.username ?? ''}`" width="560px">
      <div v-if="roleLoading" class="loading">加载中…</div>
      <template v-else>
        <div v-if="roleError" class="alert alert--danger" style="margin-bottom: 12px">
          {{ roleError }}
        </div>
        <div v-if="!allRoles.length" class="empty">没有可分配的角色</div>
        <div v-else class="checkbox-grid">
          <label v-for="role in allRoles" :key="role.id" class="checkbox">
            <input v-model="selectedRoleIds" type="checkbox" :value="role.id" />
            <span>
              {{ role.roleName }}
              <br />
              <code>{{ role.roleCode }}</code>
            </span>
          </label>
        </div>
        <div class="alert alert--info" style="margin-top: 14px">
          保存是<b>覆盖式</b>绑定：不勾任何角色等价于清空该用户全部角色。
          改动后该用户需要<b>重新登录</b>，登录响应里的 roles/permissions 才会刷新。
        </div>
      </template>
      <template #footer>
        <button class="btn btn--ghost" @click="roleVisible = false">取消</button>
        <button class="btn" :disabled="savingRole || roleLoading" @click="saveRoles">
          {{ savingRole ? '保存中…' : '保存' }}
        </button>
      </template>
    </AppModal>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import AppModal from '../components/AppModal.vue'
import PaginationBar from '../components/PaginationBar.vue'
import {
  addUser,
  bindUserRoles,
  deleteUser,
  getUserRoles,
  listRegisterRoles,
  pageUsers,
  updateUser
} from '../api/user'
import { pageRoles } from '../api/role'
import { ACCOUNT_STATUS_LABEL, roleCodeLabel } from '../utils/constants'
import { formatDateTime } from '../utils/format'
import { toast, toastError } from '../utils/toast'

const rows = ref([])
const loading = ref(false)
const saving = ref(false)
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const query = reactive({ phone: '', roleId: '' })

/** 全部角色：优先 /role/page（管理端全量），没权限时退化为公开的两个角色 */
const allRoles = ref([])
const roleLoadHint = ref('')

const modalVisible = ref(false)
const editing = ref(false)
const emptyForm = () => ({
  id: null,
  username: '',
  phone: '',
  password: '',
  realName: '',
  roleId: null,
  status: 1
})
const form = reactive(emptyForm())

const roleVisible = ref(false)
const roleLoading = ref(false)
const savingRole = ref(false)
const roleError = ref('')
const currentUser = ref(null)
const selectedRoleIds = ref([])

async function loadAllRoles() {
  roleLoadHint.value = ''
  try {
    const data = await pageRoles(1, 100)
    allRoles.value = data?.records ?? []
  } catch (e) {
    // /role/page 需要 role:manage。只有 user:manage 的账号在这里会 403，
    // 退化成公开注册角色（customer/provider），至少不影响新增用户。
    try {
      allRoles.value = (await listRegisterRoles()) ?? []
      roleLoadHint.value = `无法读取全部角色（${e?.message ?? '未知错误'}），已退化为仅客户/卖家两个角色。需要分配管理类角色请让拥有 role:manage 的账号操作。`
    } catch (e2) {
      allRoles.value = []
      roleLoadHint.value = `角色列表加载失败：${e?.message ?? e2?.message ?? '未知错误'}`
    }
  }
}

async function load() {
  loading.value = true
  try {
    const data = await pageUsers({
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      phone: query.phone || undefined,
      roleId: query.roleId || undefined
    })
    rows.value = data?.records ?? []
    total.value = Number(data?.total ?? 0)
  } catch (e) {
    rows.value = []
    total.value = 0
    toastError(e, '用户列表加载失败')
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

function reset() {
  query.phone = ''
  query.roleId = ''
  search()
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
    username: row.username,
    phone: row.phone,
    password: '',
    realName: row.realName ?? '',
    roleId: null,
    status: row.status ?? 1
  })
  modalVisible.value = true
}

async function save() {
  if (!form.username || !form.phone) {
    toast.warn('账号和手机号都不能为空')
    return
  }
  if (!editing.value && !form.password) {
    toast.warn('请填写初始密码')
    return
  }
  if (!editing.value && !form.roleId) {
    toast.warn('请选择角色')
    return
  }
  if (!/^1[3-9]\d{9}$/.test(form.phone)) {
    toast.warn('手机号格式不正确')
    return
  }
  saving.value = true
  try {
    if (editing.value) {
      await updateUser({
        id: form.id,
        username: form.username,
        phone: form.phone,
        // 用空串而不是 null：MyBatis-Plus updateById 默认忽略 null 字段，
        // 传 null 会导致「清空真实姓名」这个操作静默失效
        realName: form.realName || '',
        status: Number(form.status)
      })
      toast.success('用户已更新')
    } else {
      await addUser({
        username: form.username,
        password: form.password,
        phone: form.phone,
        roleId: form.roleId
      })
      toast.success('用户已新增，角色已绑定')
    }
    modalVisible.value = false
    load()  } catch (e) {
    toastError(e, '保存失败')
  } finally {
    saving.value = false
  }
}

async function remove(row) {
  if (!window.confirm(`确认删除用户「${row.username}」？逻辑删除，手机号唯一索引可能仍占用。`)) return
  try {
    await deleteUser(row.id)
    toast.success('已删除')
    // 删掉当前页最后一条时回退一页，避免停留在空白页
    if (rows.value.length === 1 && pageNum.value > 1) pageNum.value -= 1
    load()
  } catch (e) {
    toastError(e, '删除失败')
  }
}

async function openRoles(row) {
  currentUser.value = row
  roleVisible.value = true
  roleLoading.value = true
  roleError.value = ''
  // 列表接口已经把角色 id 带回来了，先回显，再拉一次最新值兜底
  selectedRoleIds.value = Array.isArray(row.roleIds) ? [...row.roleIds] : []
  if (!allRoles.value.length) {
    await loadAllRoles()
  }
  try {
    const bound = await getUserRoles(row.id)
    if (Array.isArray(bound)) selectedRoleIds.value = bound.map(Number)
  } catch (e) {
    roleError.value = `角色回显失败，当前显示的是列表里的角色：${e?.message ?? '未知错误'}`
  } finally {
    roleLoading.value = false
  }
}

async function saveRoles() {
  savingRole.value = true
  try {
    await bindUserRoles(currentUser.value.id, selectedRoleIds.value)
    toast.success('角色已更新，被改的用户需重新登录才会刷新权限码')
    roleVisible.value = false
    load()
  } catch (e) {
    toastError(e, '角色保存失败')
  } finally {
    savingRole.value = false
  }
}

onMounted(async () => {
  await loadAllRoles()
  load()
})
</script>
