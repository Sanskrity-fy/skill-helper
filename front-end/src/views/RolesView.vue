<template>
  <div class="stack">
    <section class="card">
      <div class="card__head">
        <div>
          <h2 class="card__title">角色列表</h2>
          <p class="card__desc">对应 /role/page（需要 role:manage，整类方法都受保护）</p>
        </div>
        <button class="btn" @click="openCreate">+ 新增角色</button>
      </div>

      <div v-if="loading" class="loading">加载中…</div>
      <div v-else-if="!rows.length" class="empty">
        暂无角色。可参考 sql/rbac.sql 里的 customer / provider / admin 三个角色初始化。
      </div>
      <div v-else class="table-wrap">
        <table class="data">
          <thead>
            <tr>
              <th style="width: 70px">ID</th>
              <th style="width: 150px">角色名称</th>
              <th style="width: 150px">角色编号</th>
              <th>描述</th>
              <th style="width: 150px">创建时间</th>
              <th style="width: 190px">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in rows" :key="row.id">
              <td class="cell-mute">{{ row.id }}</td>
              <td class="cell-strong">{{ row.roleName }}</td>
              <td><code>{{ row.roleCode }}</code></td>
              <td class="cell-mute">{{ row.description || '-' }}</td>
              <td class="cell-mute">{{ formatDateTime(row.createTime) }}</td>
              <td class="actions">
                <button class="btn--link" @click="openEdit(row)">编辑</button>
                <span class="cell-mute"> | </span>
                <button class="btn--link" @click="openPermissions(row)">分配权限</button>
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
          <h2 class="card__title">恢复已删除角色</h2>
          <p class="card__desc">PUT /role/recover/{id}</p>
        </div>
      </div>
      <div class="row">
        <input v-model.trim="recoverId" class="input input--inline" placeholder="要恢复的角色 ID" />
        <button class="btn btn--ghost" @click="recover">恢复</button>
      </div>
    </section>

    <AppModal v-model="modalVisible" :title="editing ? `编辑角色 #${form.id}` : '新增角色'" width="460px">
      <form @submit.prevent="save">
        <div class="field">
          <label class="field__label">角色名称<span class="req">*</span></label>
          <input v-model.trim="form.roleName" class="input" placeholder="如 卖家" />
        </div>
        <div class="field">
          <label class="field__label">角色编号<span class="req">*</span></label>
          <input v-model.trim="form.roleCode" class="input" placeholder="如 provider" />
          <span class="field__hint">
            编号是服务端鉴权用的，skill-service 会硬编码判断 <code>provider</code>，改名前请确认
          </span>
        </div>
        <div class="field">
          <label class="field__label">描述</label>
          <textarea v-model="form.description" class="textarea" style="min-height: 72px"></textarea>
        </div>
        <div class="alert alert--info">
          注意：<code>PUT /role/update</code> 在 XML 里是<b>全字段覆盖</b>
          （role_name、role_code、description 一起 SET），所以这里始终提交三个字段。
        </div>
        <div class="row row--end" style="margin-top: 14px">
          <button type="button" class="btn btn--ghost" @click="modalVisible = false">取消</button>
          <button type="submit" class="btn" :disabled="saving">{{ saving ? '提交中…' : '保存' }}</button>
        </div>
      </form>
    </AppModal>

    <AppModal v-model="permVisible" :title="`分配权限 · ${permRole?.roleName ?? ''}`" width="640px">
      <div v-if="permLoading" class="loading">加载中…</div>
      <template v-else>
        <div v-if="permLoadError" class="alert alert--danger" style="margin-bottom: 14px">
          {{ permLoadError }}
          <div class="row" style="margin-top: 10px">
            <button class="btn btn--ghost btn--sm" @click="loadPermissionData">重试</button>
          </div>
        </div>
        <div v-if="!permissions.length" class="empty">权限字典为空，请先执行 sql/rbac.sql 初始化 t_permission</div>
        <template v-else>
          <div class="row" style="margin-bottom: 10px">
            <button class="btn btn--link" @click="selectAll">全选</button>
            <button class="btn btn--link" @click="clearAll">清空</button>
            <span class="cell-mute">已选 {{ selectedPermIds.length }} / {{ permissions.length }}</span>
          </div>
          <div class="checkbox-grid">
            <label v-for="perm in permissions" :key="perm.id" class="checkbox">
              <input v-model="selectedPermIds" type="checkbox" :value="perm.id" />
              <span>
                {{ perm.permName }}
                <span class="tag" style="margin-left: 4px">{{ PERMISSION_TYPE_LABEL[perm.type] || perm.type }}</span>
                <br />
                <code>{{ perm.permCode }}</code>
              </span>
            </label>
          </div>
        </template>
      </template>
      <template #footer>
        <button class="btn btn--ghost" @click="permVisible = false">取消</button>
        <button class="btn" :disabled="savingPerm || permLoading || !permissions.length" @click="savePermissions">
          {{ savingPerm ? '保存中…' : '保存（覆盖式）' }}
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
  addRole,
  bindRolePermissions,
  deleteRole,
  getRolePermissions,
  listPermissions,
  pageRoles,
  recoverRole,
  updateRole
} from '../api/role'
import { PERMISSION_TYPE_LABEL } from '../utils/constants'
import { formatDateTime } from '../utils/format'
import { toast, toastError } from '../utils/toast'

const rows = ref([])
const loading = ref(false)
const saving = ref(false)
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const recoverId = ref('')

const modalVisible = ref(false)
const editing = ref(false)
const emptyForm = () => ({ id: null, roleName: '', roleCode: '', description: '' })
const form = reactive(emptyForm())

const permVisible = ref(false)
const permLoading = ref(false)
const permLoadError = ref('')
const savingPerm = ref(false)
const permRole = ref(null)
const permissions = ref([])
const selectedPermIds = ref([])

async function load() {
  loading.value = true
  try {
    const data = await pageRoles(pageNum.value, pageSize.value)
    rows.value = data?.records ?? []
    total.value = Number(data?.total ?? 0)
  } catch (e) {
    rows.value = []
    total.value = 0
    toastError(e, '角色列表加载失败')
  } finally {
    loading.value = false
  }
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
    roleName: row.roleName,
    roleCode: row.roleCode,
    description: row.description ?? ''
  })
  modalVisible.value = true
}

async function save() {
  if (!form.roleName || !form.roleCode) {
    toast.warn('角色名称和角色编号都不能为空')
    return
  }
  saving.value = true
  try {
    const payload = {
      roleName: form.roleName,
      roleCode: form.roleCode,
      description: form.description
    }
    if (editing.value) {
      await updateRole({ ...payload, id: form.id })
      toast.success('角色已更新')
    } else {
      await addRole(payload)
      toast.success('角色已新增')
    }
    modalVisible.value = false
    load()
  } catch (e) {
    toastError(e, '保存失败')
  } finally {
    saving.value = false
  }
}

async function remove(row) {
  if (!window.confirm(`确认删除角色「${row.roleName}」？逻辑删除后可用 ID 恢复。`)) return
  try {
    await deleteRole(row.id)
    toast.success('已删除')
    load()
  } catch (e) {
    toastError(e, '删除失败')
  }
}

async function recover() {
  const id = Number(recoverId.value)
  if (!id) {
    toast.warn('请输入角色 ID')
    return
  }
  try {
    await recoverRole(id)
    toast.success('已恢复')
    recoverId.value = ''
    load()
  } catch (e) {
    toastError(e, '恢复失败')
  }
}

function openPermissions(row) {
  permRole.value = row
  permVisible.value = true
  loadPermissionData()
}

async function loadPermissionData() {
  permLoading.value = true
  permLoadError.value = ''
  permissions.value = []
  selectedPermIds.value = []
  try {
    // 两个请求都必须成功：字典给可选项，绑定关系给回显
    const [dict, bound] = await Promise.all([
      listPermissions(),
      getRolePermissions(permRole.value.id)
    ])
    permissions.value = dict ?? []
    selectedPermIds.value = (bound ?? []).map(Number)
  } catch (e) {
    permLoadError.value =
      e?.message ||
      '权限数据加载失败。请确认 skill-user 已启动，且网关 skill-user-route 的 Path 包含 /permission/**' +
        '（GET /permission/list 需要 role:manage 权限）。'
  } finally {
    permLoading.value = false
  }
}

function selectAll() {
  selectedPermIds.value = permissions.value.map((p) => p.id)
}

function clearAll() {
  selectedPermIds.value = []
}

async function savePermissions() {
  savingPerm.value = true
  try {
    await bindRolePermissions(permRole.value.id, selectedPermIds.value)
    toast.success('权限已更新（覆盖式绑定，后端会清缓存）')
    permVisible.value = false
  } catch (e) {
    toastError(e, '权限保存失败')
  } finally {
    savingPerm.value = false
  }
}

onMounted(load)
</script>
