<template>
  <div class="stack">
    <section class="card">
      <div class="card__head">
        <div>
          <h2 class="card__title">
            我的{{ mode.title }}
            <span class="tag tag--info" style="margin-left: 6px">{{ modeTag }}</span>
          </h2>
        </div>
        <div class="row">
          <button class="btn btn--ghost btn--sm" :disabled="loading" @click="load">
            {{ loading ? '刷新中…' : '刷新' }}
          </button>
          <button class="btn" @click="openCreate">+ 新增{{ mode.title }}</button>
        </div>
      </div>

      <div v-if="!isSingleEntry" class="alert alert--info" style="margin-bottom: 12px">
        你同时是客户和卖家，这里维护的是<b>同一份地址簿</b>：收货地址用于下单，
        送货地址用于接单后发货/上门服务；左侧菜单可以分别进入。
      </div>

      <div class="alert alert--info" style="margin-bottom: 14px">
        {{ mode.intro }} 同一账号任何时候最多只有一条默认地址。
      </div>

      <div v-if="loading" class="loading">加载中…</div>
      <div v-else-if="!rows.length" class="empty">
        {{ mode.empty }}
      </div>
      <div v-else class="addr-grid">
        <article
          v-for="row in rows"
          :key="row.id"
          class="addr-card"
          :class="{ 'addr-card--default': row.isDefault === 1 }"
        >
          <header class="addr-card__head">
            <div>
              <b>{{ row.contactName }}</b>
              <span class="cell-mute" style="margin-left: 8px">{{ row.contactPhone }}</span>
            </div>
            <span v-if="row.isDefault === 1" class="tag tag--ok">默认</span>
            <span v-else class="tag tag--muted">普通</span>
          </header>

          <p class="addr-card__region">
            {{ row.province }} {{ row.city }} {{ row.district }}
          </p>
          <p class="addr-card__detail">{{ row.detailAddress }}</p>
          <p class="addr-card__geo">
            <template v-if="row.lng != null && row.lat != null">
              📍 {{ Number(row.lng).toFixed(5) }}, {{ Number(row.lat).toFixed(5) }}
            </template>
            <template v-else>
              未标点 · 订单里不显示距离
            </template>
          </p>

          <footer class="addr-card__foot">
            <span class="cell-mute" style="font-size: 12px">
              更新于 {{ formatDateTime(row.updateTime) }}
            </span>
            <div class="row" style="gap: 8px">
              <button
                v-if="row.isDefault !== 1"
                class="btn--link"
                @click="makeDefault(row)"
              >
                设为默认
              </button>
              <button class="btn--link" @click="openEdit(row)">编辑</button>
              <button class="btn--link btn--link-danger" @click="remove(row)">删除</button>
            </div>
          </footer>
        </article>
      </div>
    </section>

    <AppModal
      v-model="modalVisible"
      :title="editing ? `编辑${mode.title} #${form.id}` : `新增${mode.title}`"
      width="540px"
    >
      <form @submit.prevent="save">
        <div class="grid grid--2" style="gap: 0 14px">
          <div class="field">
            <label class="field__label">{{ nameLabel }}<span class="req">*</span></label>
            <input
              v-model.trim="form.contactName"
              class="input"
              maxlength="30"
              :placeholder="namePlaceholder"
            />
          </div>
          <div class="field">
            <label class="field__label">联系电话<span class="req">*</span></label>
            <input
              v-model.trim="form.contactPhone"
              class="input"
              maxlength="11"
              inputmode="numeric"
              placeholder="11 位手机号"
            />
          </div>
        </div>

        <div class="grid grid--3" style="gap: 0 14px">
          <div class="field">
            <label class="field__label">省份<span class="req">*</span></label>
            <input v-model.trim="form.province" class="input" maxlength="20" placeholder="广东省" />
          </div>
          <div class="field">
            <label class="field__label">城市<span class="req">*</span></label>
            <input v-model.trim="form.city" class="input" maxlength="20" placeholder="深圳市" />
          </div>
          <div class="field">
            <label class="field__label">区/县<span class="req">*</span></label>
            <input v-model.trim="form.district" class="input" maxlength="20" placeholder="南山区" />
          </div>
        </div>

        <div class="field">
          <label class="field__label">详细地址<span class="req">*</span></label>
          <textarea
            v-model.trim="form.detailAddress"
            class="textarea"
            maxlength="255"
            :placeholder="detailPlaceholder"
            style="min-height: 76px"
          ></textarea>
        </div>

        <!--
          地图选点：顺手把坐标一起存下来。
          为什么必须存坐标：订单要算买卖双方距离（并接高德展示位置），
          只有文本地址的话每次都得调地理编码 API，QPS 与费用都吃不消。
        -->
        <div class="map-row">
          <button type="button" class="btn btn--ghost btn--sm" @click="mapVisible = true">
            🗺️ 在地图上选点
          </button>
          <span v-if="hasCoords" class="tag tag--ok">
            已标点 {{ Number(form.lng).toFixed(5) }}, {{ Number(form.lat).toFixed(5) }}
          </span>
          <span v-else class="cell-mute" style="font-size: 12px">
            未标点：不影响保存，但订单里算不出距离
          </span>
          <button v-if="hasCoords" type="button" class="btn--link" @click="clearCoords">
            清除坐标
          </button>
        </div>

        <label class="checkbox" style="padding-left: 0">
          <input v-model="isDefaultChecked" type="checkbox" :disabled="defaultLocked" />
          <span>
            设为默认地址
            <br />
            <code>{{ defaultHint }}</code>
          </span>
        </label>

        <div class="row row--end" style="margin-top: 16px">
          <button type="button" class="btn btn--ghost" @click="modalVisible = false">取消</button>
          <button type="submit" class="btn" :disabled="saving">{{ saving ? '提交中…' : '保存' }}</button>
        </div>
      </form>
    </AppModal>

    <MapPicker
      v-model="mapVisible"
      :initial-lng="form.lng"
      :initial-lat="form.lat"
      @pick="onMapPicked"
    />
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watchEffect } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AppModal from '../components/AppModal.vue'
import MapPicker from '../components/MapPicker.vue'
import {
  addAddress,
  deleteAddress,
  listAddresses,
  setDefaultAddress,
  updateAddress
} from '../api/address'
import { useAuthStore } from '../store/auth'
import { addressModeTag, resolveAddressEntries, resolveAddressMode } from '../utils/addressEntry'
import { formatDateTime } from '../utils/format'
import { toast, toastError } from '../utils/toast'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

/** 客户看到「收货地址」、卖家看到「送货地址」、其余看到「地址」（由角色算出来） */
const mode = computed(() => resolveAddressMode(auth.roles, route.query.mode))
const modeTag = computed(() => addressModeTag(mode.value.mode))
const isSingleEntry = computed(() => resolveAddressEntries(auth.roles).length === 1)

/** 同一个字段在不同视角下叫法不同：客户填的是收件人，卖家填的是发货人 */
const nameLabel = computed(
  () => ({ receive: '收件人姓名', send: '发货人姓名', generic: '联系人姓名' })[mode.value.mode]
)
const namePlaceholder = computed(
  () => ({ receive: '如 张三', send: '如 李四（发货人）', generic: '如 王五' })[mode.value.mode]
)
const detailPlaceholder = computed(() =>
  mode.value.mode === 'send'
    ? '发货地址：街道、门牌号、楼层房间号等'
    : '街道、门牌号、楼层房间号等'
)

const rows = ref([])
const loading = ref(false)
const saving = ref(false)
const modalVisible = ref(false)
const editing = ref(false)

const emptyForm = () => ({
  id: null,
  contactName: '',
  contactPhone: '',
  province: '',
  city: '',
  district: '',
  detailAddress: '',
  // 高德 GCJ-02 坐标；null 表示没标点（订单里距离会显示「暂不可用」）
  lng: null,
  lat: null,
  isDefault: 0
})
const form = reactive(emptyForm())
const isDefaultChecked = ref(false)

/** 地图选点弹窗 */
const mapVisible = ref(false)

/**
 * 是否已有有效坐标。
 * 0,0 视为"没有坐标"——那是占位值，算距离会得出几千公里，比没有更糟。
 */
const hasCoords = computed(() => {
  const lng = Number(form.lng)
  const lat = Number(form.lat)
  if (form.lng === null || form.lat === null) return false
  if (!Number.isFinite(lng) || !Number.isFinite(lat)) return false
  return !(lng === 0 && lat === 0)
})

/** 地图选点回调：结构性字段（省市区）直接覆盖，详细地址只在空着时填充，避免洗掉用户手打的门牌号 */
function onMapPicked(picked) {
  form.lng = picked.lng
  form.lat = picked.lat
  if (picked.province) form.province = picked.province
  if (picked.city) form.city = picked.city
  if (picked.district) form.district = picked.district
  if (!form.detailAddress && picked.detailAddress) {
    form.detailAddress = picked.detailAddress
  }
  toast.success('已填入坐标与省市区，可继续微调文字')
}

function clearCoords() {
  form.lng = null
  form.lat = null
}

/** 没有地址时新增的第一条一定是默认地址，勾选框锁死并说明原因 */
const forceDefault = computed(() => !editing.value && rows.value.length === 0)

/**
 * 正在编辑的这条本身就是默认地址时也锁住勾选框：
 * 默认标记的转移只走「设为默认」（先清后设，一个事务），
 * 在编辑里直接取消会让「补默认」逻辑把它又设回去，用户会觉得点了没反应。
 */
const lockAsDefault = computed(() => editing.value && form.isDefault === 1)

const defaultLocked = computed(() => forceDefault.value || lockAsDefault.value)

const defaultHint = computed(() => {
  if (forceDefault.value) return '当前是第一个地址，后端会强制设为默认'
  if (lockAsDefault.value) return '这是当前的默认地址，想换默认请对另一条点「设为默认」'
  return '勾选后会取消其它地址的默认标记'
})

async function load() {
  loading.value = true
  try {
    rows.value = (await listAddresses()) ?? []
  } catch (e) {
    rows.value = []
    toastError(e, '地址列表加载失败')
  } finally {
    loading.value = false
  }
}

function openCreate() {
  editing.value = false
  Object.assign(form, emptyForm())
  isDefaultChecked.value = forceDefault.value
  modalVisible.value = true
}

function openEdit(row) {
  editing.value = true
  Object.assign(form, {
    id: row.id,
    contactName: row.contactName ?? '',
    contactPhone: row.contactPhone ?? '',
    province: row.province ?? '',
    city: row.city ?? '',
    district: row.district ?? '',
    detailAddress: row.detailAddress ?? '',
    lng: row.lng ?? null,
    lat: row.lat ?? null,
    isDefault: row.isDefault ?? 0
  })
  isDefaultChecked.value = row.isDefault === 1
  modalVisible.value = true
}

/** 与后端的校验规则保持一致，避免白跑一次请求 */
function validate() {
  if (!form.contactName) return '收件人姓名不能为空'
  if (!form.contactPhone) return '联系电话不能为空'
  if (!/^1[3-9]\d{9}$/.test(form.contactPhone)) return '手机号格式不正确'
  if (!form.province) return '省份不能为空'
  if (!form.city) return '城市不能为空'
  if (!form.district) return '区/县不能为空'
  if (!form.detailAddress) return '详细地址不能为空'
  return ''
}

async function save() {
  const message = validate()
  if (message) {
    toast.warn(message)
    return
  }
  saving.value = true
  try {
    const payload = {
      contactName: form.contactName,
      contactPhone: form.contactPhone,
      province: form.province,
      city: form.city,
      district: form.district,
      detailAddress: form.detailAddress,
      // 坐标：只在有有效值时传（后端 BigDecimal，传 null 等于"不改"）
      lng: hasCoords.value ? Number(form.lng) : null,
      lat: hasCoords.value ? Number(form.lat) : null,
      // 编辑时始终显式带 isDefault：不传等于"不改"，
      // 用户取消勾选就变成"取消默认"，后端会自动补一条默认地址
      isDefault: isDefaultChecked.value ? 1 : 0
    }
    if (editing.value) {
      // clearGeo：用户点过「清除坐标」时才置 true ——
      // update 接口的 <if test="lng != null"> 表达不了"写入 NULL"，后端为它单开了一条语句
      const editingHadCoords = rows.value.some(
        (r) => r.id === form.id && r.lng != null && r.lat != null
      )
      if (editingHadCoords && !hasCoords.value) {
        payload.clearGeo = true
      }
      await updateAddress({ ...payload, id: form.id })
      toast.success('地址已更新')
    } else {
      await addAddress(payload)
      toast.success('地址已新增')
    }
    modalVisible.value = false
    load()
  } catch (e) {
    toastError(e, '保存失败')
  } finally {
    saving.value = false
  }
}

async function makeDefault(row) {
  try {
    await setDefaultAddress(row.id)
    toast.success('已设为默认地址')
    load()
  } catch (e) {
    toastError(e, '设置失败')
  }
}

async function remove(row) {
  if (!window.confirm(`确认删除「${row.contactName} ${row.contactPhone}」这条地址？`)) return
  try {
    await deleteAddress(row.id)
    toast.success('已删除')
    load()
  } catch (e) {
    toastError(e, '删除失败')
  }
}

/**
 * 把 URL 规范化成 ?mode=xxx：
 * 1. 直接访问 /address（没有 query）时补上当前角色的默认入口，左侧菜单高亮才准；
 * 2. 手改成不属于自己角色的 mode（比如客户改 ?mode=send）时纠正回来，
 *    否则页面会显示卖家文案、数据却是同一份，容易误解。
 */
watchEffect(() => {
  const target = resolveAddressMode(auth.roles, route.query.mode)
  if (route.query.mode !== target.mode) {
    router.replace({ path: '/address', query: { mode: target.mode } })
  }
})

// 浏览器标题跟着叫法走（路由 meta 只能写一个通用值）
watchEffect(() => {
  document.title = `我的${mode.value.title} · skill-helper`
})

onMounted(load)
</script>

<style scoped>
.addr-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(300px, 1fr));
  gap: 14px;
}

.addr-card {
  border: 1px solid var(--line);
  border-radius: 12px;
  padding: 14px 16px;
  background: #fff;
  display: flex;
  flex-direction: column;
  gap: 6px;
  transition: border-color 0.15s, box-shadow 0.15s;
}

.addr-card:hover {
  box-shadow: var(--shadow-sm);
}

.addr-card--default {
  border-color: #bfe9d5;
  background: linear-gradient(180deg, #f6fdf9, #fff);
}

.addr-card__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.addr-card__region {
  margin: 4px 0 0;
  font-size: 13px;
  color: var(--ink-soft);
}

.addr-card__detail {
  margin: 0;
  font-size: 13px;
  color: var(--ink);
  line-height: 1.6;
  word-break: break-all;
}

.addr-card__geo {
  margin: 2px 0 0;
  font-size: 12px;
  color: var(--ink-mute);
  font-variant-numeric: tabular-nums;
}

.map-row {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin: -4px 0 12px;
}

.addr-card__foot {
  margin-top: 8px;
  padding-top: 10px;
  border-top: 1px dashed var(--line);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
}
</style>
