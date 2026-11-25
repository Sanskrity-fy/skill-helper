<template>
  <div class="stack">
    <section class="card">
      <div class="card__head">
        <div>
          <h2 class="card__title">我的账号</h2>
        </div>
        <div class="row">
          <button class="btn btn--ghost btn--sm" :disabled="loadingMe" @click="loadMe">
            {{ loadingMe ? '刷新中…' : '刷新资料' }}
          </button>
        </div>
      </div>

      <div class="grid grid--2">
        <div class="row" style="align-items: flex-start; gap: 16px">
          <div class="avatar-box">
            <img v-if="profile?.avatar" :src="profile.avatar" class="avatar-box__img" alt="头像" />
            <span v-else class="avatar-box__img avatar-box__img--text">
              {{ avatarLetter(profile?.username) }}
            </span>
            <button class="btn btn--ghost btn--sm" :disabled="uploading" @click="pickFile">
              {{ uploading ? '上传中…' : '更换头像' }}
            </button>
            <input ref="fileInput" type="file" accept="image/*" hidden @change="onFileChange" />
          </div>

          <dl class="kv" style="flex: 1; min-width: 220px">
            <dt>账号</dt>
            <dd>{{ profile?.username ?? auth.user?.username ?? '-' }}</dd>
            <dt>手机号</dt>
            <dd>{{ maskedPhone(profile?.phone ?? auth.user?.phone) }}</dd>
            <dt>真实姓名</dt>
            <dd>{{ profile?.realName || '未填写' }}</dd>
            <dt>账户状态</dt>
            <dd>
              <span class="tag" :class="(profile?.status ?? 1) === 1 ? 'tag--ok' : 'tag--danger'">
                {{ ACCOUNT_STATUS_LABEL[profile?.status ?? 1] || '未知' }}
              </span>
            </dd>
            <dt>创建时间</dt>
            <dd>{{ formatDateTime(profile?.createTime) }}</dd>
          </dl>
        </div>

        <div class="stack">
          <div>
            <div v-if="auth.roles.length" class="chips">
              <span v-for="role in auth.roles" :key="role" class="tag tag--info">
                {{ roleCodeLabel(role) }} · {{ role }}
              </span>
            </div>
            <div v-else class="alert alert--warn">
              当前账号没有任何角色，所有 <code>@RequiresPermission</code> 接口都会返回 403。
              常见原因有两个：① 本次改造（去掉 user_type）之前注册的老账号，注册时没写
              <code>t_user_role</code>；② 管理员清空了这个账号的角色。
              处理方式：管理员在「用户管理 → 分配角色」里补绑客户或卖家角色。
            </div>
          </div>

          
        </div>
      </div>
    </section>

    <div class="grid grid--3">
      <section class="card">
        <div class="stat">
          <span class="stat__value">{{ auth.roles.length }}</span>
          <span class="stat__label">已绑定角色数</span>
        </div>
      </section>
      <section class="card">
        <div class="stat">
          <span class="stat__value">{{ auth.permissions.length }}</span>
          <span class="stat__label">已授予权限码</span>
        </div>
      </section>
      <section class="card">
        <div class="stat">
          <span class="stat__value">{{ baseUrl }}</span>
          <span class="stat__label">当前接口前缀（Vite 代理 → 网关 8080）</span>
        </div>
      </section>
    </div>

    <section class="card">
      <div class="card__head">
        <div>
          <h2 class="card__title">可进入的功能</h2>
          <p class="card__desc">菜单根据 roles / permissions 显隐，隐藏项说明后端也会拒绝访问</p>
        </div>
      </div>
      <div class="table-wrap">
        <table class="data">
          <thead>
            <tr>
              <th style="width: 180px">功能</th>
              <th style="width: 260px">需要的条件</th>
              <th>当前状态</th>
              <th style="width: 110px">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="entry in entries" :key="entry.key || entry.path">
              <td class="cell-strong">{{ entry.title }}</td>
              <td><code class="cell-mute">{{ entry.need }}</code></td>
              <td>
                <span class="tag" :class="entry.ok ? 'tag--ok' : 'tag--muted'">
                  {{ entry.ok ? '可访问' : '无权限' }}
                </span>
              </td>
              <td>
                <RouterLink
                  v-if="entry.ok"
                  :to="entry.to || entry.path"
                  class="btn--link"
                >
                  进入
                </RouterLink>
                <span v-else class="cell-mute">—</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { getMe, uploadAvatar } from '../api/user'
import { BASE_URL } from '../api/request'
import { useAuthStore } from '../store/auth'
import { ACCOUNT_STATUS_LABEL, PERM, roleCodeLabel } from '../utils/constants'
import { resolveAddressEntries } from '../utils/addressEntry'
import { avatarLetter, formatDateTime, maskedPhone } from '../utils/format'
import { toast, toastError } from '../utils/toast'

const auth = useAuthStore()
const profile = ref(null)
const loadingMe = ref(false)
const uploading = ref(false)
const fileInput = ref(null)
const baseUrl = BASE_URL

const entries = computed(() => [
  // 地址入口按角色拆：客户=收货地址、卖家=送货地址、其余=地址；同时具备两个角色时两行都显示
  ...resolveAddressEntries(auth.roles).map((entry) => ({
    key: `address-${entry.mode}`,
    title: entry.title,
    to: { path: '/address', query: { mode: entry.mode } },
    need: '仅需登录',
    ok: true
  })),
  {
    key: 'market',
    title: '技能市场（客户）',
    path: '/market',
    need: 'role = customer 或 admin',
    ok: auth.roles.includes('customer') || auth.roles.includes('admin')
  },
  {
    key: 'orders',
    title: '我的订单',
    path: '/orders',
    need: '仅需登录',
    ok: true
  },
  {
    key: 'skills',
    title: '技能管理（卖家）',
    path: '/skills',
    need: 'role = provider（另有 skill:publish）',
    ok: auth.roles.includes('provider')
  },
  {
    title: '数据看板（运营）',
    path: '/stats',
    need: PERM.STAT_VIEW,
    ok: auth.has(PERM.STAT_VIEW)
  },
  {
    title: '技能审核（运营）',
    path: '/skill-audit',
    need: PERM.SKILL_AUDIT,
    ok: auth.has(PERM.SKILL_AUDIT)
  },
  {
    title: '类目管理（运营）',
    path: '/categories',
    need: PERM.CATEGORY_MANAGE,
    ok: auth.has(PERM.CATEGORY_MANAGE)
  },
  {
    title: '角色与权限（管理）',
    path: '/roles',
    need: PERM.ROLE_MANAGE,
    ok: auth.has(PERM.ROLE_MANAGE)
  },
  {
    title: '用户管理（管理）',
    path: '/users',
    need: PERM.USER_MANAGE,
    ok: auth.has(PERM.USER_MANAGE)
  },
  { title: '接口自检（开发）', path: '/debug', need: '仅需登录', ok: true }
])

async function loadMe() {
  loadingMe.value = true
  try {
    profile.value = await getMe()
    await auth.refreshProfile()
  } catch (e) {
    toastError(e, '获取个人信息失败')
  } finally {
    loadingMe.value = false
  }
}

function pickFile() {
  fileInput.value?.click()
}

async function onFileChange(event) {
  const file = event.target.files?.[0]
  event.target.value = ''
  if (!file) return
  if (!file.type.startsWith('image/')) {
    toast.warn('请选择图片文件')
    return
  }
  if (file.size > 5 * 1024 * 1024) {
    toast.warn('图片不能超过 5MB（后端 multipart 限制）')
    return
  }
  uploading.value = true
  try {
    const url = await uploadAvatar(file)
    auth.updateAvatar(url)
    if (profile.value) profile.value.avatar = url
    toast.success('头像已更新')
  } catch (e) {
    toastError(e, '头像上传失败')
  } finally {
    uploading.value = false
  }
}

onMounted(loadMe)
</script>

<style scoped>
.avatar-box {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
}

.avatar-box__img {
  width: 96px;
  height: 96px;
  border-radius: 50%;
  object-fit: cover;
  border: 1px solid var(--line);
  background: var(--brand-soft);
}

.avatar-box__img--text {
  display: grid;
  place-items: center;
  font-size: 34px;
  font-weight: 700;
  color: var(--brand-dark);
}
</style>
