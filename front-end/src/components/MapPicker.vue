<template>
  <AppModal
    :model-value="modelValue"
    title="在地图上选点"
    width="860px"
    @update:model-value="(v) => emit('update:modelValue', v)"
  >
    <!-- 没配 key：给出准确的配置步骤，而不是一块空白地图 -->
    <div v-if="!configured" class="stack" style="gap: 10px">
      <div class="alert alert--warn">
        还没有配置高德 <b>JS API key</b>，地图选点暂时不可用。
      </div>
      <ol class="steps">
        <li>
          到 <code>https://console.amap.com/dev/key/app</code> 建一个
          <b>Web 端（JS API）</b> 类型的应用，拿到 key 与安全密钥。
          <span class="cell-mute">注意不是后端算距离用的「Web 服务」key。</span>
        </li>
        <li>
          在 <code>front-end/.env.local</code> 里写：
          <pre class="code">VITE_AMAP_JS_KEY=你的JS_API_key
VITE_AMAP_SECURITY_CODE=你的安全密钥</pre>
        </li>
        <li>重启 <code>npm run dev</code>，再回来点「在地图上选点」。</li>
      </ol>
      <p class="cell-mute" style="margin: 0">
        不配也能用：手工填省市区 + 详细地址即可保存地址，只是订单里算不出距离，
        会显示「距离暂不可用」。
      </p>
    </div>

    <template v-else>
      <div v-if="loadError" class="alert alert--danger">{{ loadError }}</div>

      <div class="picker__bar">
        <input
          ref="searchInput"
          class="input"
          type="text"
          placeholder="搜索地点，例如「深圳大学粤海校区」"
        />
        <button class="btn btn--ghost btn--sm" type="button" :disabled="locating" @click="locateMe">
          {{ locating ? '定位中…' : '定位到我' }}
        </button>
      </div>

      <div ref="mapEl" class="picker__map" :class="{ 'picker__map--loading': !ready }">
        <div v-if="!ready" class="picker__mask">{{ loadError ? '地图不可用' : '地图加载中…' }}</div>
      </div>

      <p class="picker__hint">在地图上点一下放置标点，标点可以拖动微调。</p>

      <div v-if="picked" class="picker__result">
        <div class="picker__addr">{{ picked.addressText || '—' }}</div>
        <div class="cell-mute" style="font-size: 12px">
          坐标（GCJ-02）：{{ picked.lng.toFixed(6) }}, {{ picked.lat.toFixed(6) }}
        </div>
      </div>
      <div v-else class="cell-mute" style="font-size: 12.5px">还没有选点。</div>
    </template>

    <template #footer>
      <button class="btn btn--ghost" type="button" @click="emit('update:modelValue', false)">
        {{ configured ? '取消' : '关闭' }}
      </button>
      <button
        v-if="configured"
        class="btn"
        type="button"
        :disabled="!picked"
        @click="confirm"
      >
        使用这个位置
      </button>
    </template>
  </AppModal>
</template>

<script setup>
import { nextTick, ref, watch } from 'vue'
import AppModal from './AppModal.vue'
import { isAmapConfigured, loadAmap } from '../utils/amap'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  /** 打开时的初始坐标（编辑已有地址时传入） */
  initialLng: { type: [Number, String], default: null },
  initialLat: { type: [Number, String], default: null }
})

const emit = defineEmits(['update:modelValue', 'pick'])

/** 默认视野中心：深圳（本项目示例地址都在这一带）；没初始坐标时用它兜底 */
const DEFAULT_CENTER = [114.057868, 22.543099]

const configured = isAmapConfigured
const ready = ref(false)
const loadError = ref('')
const locating = ref(false)
const picked = ref(null)

const mapEl = ref(null)
const searchInput = ref(null)

/** AMap 实例与插件实例，只在本组件生命周期里用，不需要响应式 */
let AMap = null
let map = null
let marker = null
let geocoder = null
let autoComplete = null
let geolocation = null

/** 高德有些字段在直辖市会返回数组（如 city: [] 或 [ '北京市' ]），统一拍平成字符串 */
function str(value) {
  if (value === null || value === undefined || value === '') return ''
  if (Array.isArray(value)) return value.filter(Boolean).join('')
  return String(value)
}

function num(value) {
  if (value === null || value === undefined || value === '') return null
  const n = Number(value)
  return Number.isFinite(n) ? n : null
}

/** 组件打开时才初始化地图：避免用户从没点过选点也去下载 SDK */
watch(
  () => props.modelValue,
  async (visible) => {
    if (!visible || !configured) return
    // 每次打开都重置结果，避免上次选的坐标被误当成这次的
    picked.value = null
    loadError.value = ''
    await nextTick()
    await initMap()
  }
)

async function initMap() {
  if (ready.value) {
    // 已经初始化过：只把视野/标点挪到初始坐标
    focusInitial()
    return
  }
  try {
    AMap = await loadAmap()
  } catch (e) {
    loadError.value = e.message || '高德地图加载失败'
    return
  }
  if (!mapEl.value) return

  const center = initialCenter()

  map = new AMap.Map(mapEl.value, {
    zoom: 15,
    center,
    viewMode: '2D',
    resizeEnable: true
  })

  geocoder = new AMap.Geocoder({ city: '全国' })
  geolocation = new AMap.Geolocation({ enableHighAccuracy: true, timeout: 8000 })

  // 点击地图放标点：这是主要交互，所以不加额外的"开始选点"开关
  map.on('click', (e) => {
    setMarker(e.lnglat.getLng(), e.lnglat.getLat())
  })

  // 输入提示：选中候选项后直接把地图跳过去并打点
  if (searchInput.value) {
    autoComplete = new AMap.AutoComplete({ input: searchInput.value })
    autoComplete.on('select', (e) => {
      if (!e.poi || !e.poi.location) return
      const { lng, lat } = e.poi.location
      map.setZoomAndCenter(16, [lng, lat])
      setMarker(lng, lat)
    })
  }

  ready.value = true
  focusInitial()
}

function initialCenter() {
  const lng = num(props.initialLng)
  const lat = num(props.initialLat)
  // 0,0 是"没有坐标"的占位值，不能当成真坐标用
  if (lng !== null && lat !== null && !(lng === 0 && lat === 0)) {
    return [lng, lat]
  }
  return DEFAULT_CENTER
}

/** 打开时如果已有坐标就把标点放上去，用户只微调即可 */
function focusInitial() {
  if (!map) return
  const [lng, lat] = initialCenter()
  map.setCenter([lng, lat])
  if (num(props.initialLng) !== null && num(props.initialLat) !== null) {
    setMarker(lng, lat)
  }
}

/**
 * 放标点 + 逆地理编码。
 *
 * 逆地理是为了把「坐标」翻译成「省市区 + 可读地址」，回填到表单里，
 * 否则用户选完点还得自己再手打一遍省市区。
 */
function setMarker(lng, lat) {
  if (!map || !AMap) return
  if (!marker) {
    marker = new AMap.Marker({
      position: [lng, lat],
      draggable: true,
      cursor: 'move',
      // 拖动结束后重新逆地理，保证地址和坐标始终一致
      map
    })
    marker.on('dragend', (e) => reverseGeocode(e.lnglat.getLng(), e.lnglat.getLat()))
  } else {
    marker.setPosition([lng, lat])
    marker.setMap(map)
  }
  reverseGeocode(lng, lat)
}

function reverseGeocode(lng, lat) {
  // 先把坐标落下来：即使逆地理失败（超配额/网络），用户至少能保存坐标
  picked.value = {
    lng,
    lat,
    province: '',
    city: '',
    district: '',
    detailAddress: '',
    addressText: ''
  }
  if (!geocoder) return

  geocoder.getAddress([lng, lat], (status, result) => {
    if (status !== 'complete' || !result || !result.regeocode) {
      return
    }
    const comp = result.regeocode.addressComponent || {}
    const province = str(comp.province)
    // 直辖市（北京/上海/天津/重庆）的 city 常为空，用 province 兜底，避免"城市"字段空着
    const city = str(comp.city) || province
    const district = str(comp.district)
    const formatted = str(result.regeocode.formattedAddress)
    // 详细地址优先用「乡镇街道 + 街道号」，拿不到就退回完整地址
    const street = [str(comp.township), str(comp.street), str(comp.streetNumber)]
      .filter(Boolean)
      .join('')

    picked.value = {
      lng,
      lat,
      province,
      city,
      district,
      detailAddress: street || formatted,
      addressText: formatted
    }
  })
}

function locateMe() {
  if (!geolocation) return
  locating.value = true
  geolocation.getCurrentPosition((status, result) => {
    locating.value = false
    if (status === 'complete' && result && result.position) {
      const lng = result.position.getLng()
      const lat = result.position.getLat()
      map.setZoomAndCenter(16, [lng, lat])
      setMarker(lng, lat)
    } else {
      loadError.value =
        '定位失败：浏览器定位需要 HTTPS 或 localhost，且用户必须允许定位权限。可以直接在地图上点选。'
    }
  })
}

function confirm() {
  if (!picked.value) return
  emit('pick', { ...picked.value })
  emit('update:modelValue', false)
}
</script>

<style scoped>
.steps {
  margin: 0;
  padding-left: 20px;
  font-size: 13px;
  line-height: 1.9;
}

.code {
  background: #f5f6f8;
  border: 1px solid var(--line);
  border-radius: 8px;
  padding: 8px 10px;
  font-size: 12px;
  line-height: 1.6;
  margin: 6px 0 0;
  white-space: pre-wrap;
  word-break: break-all;
}

.picker__bar {
  display: flex;
  gap: 8px;
  margin-bottom: 10px;
  align-items: center;
}

.picker__map {
  position: relative;
  width: 100%;
  height: 380px;
  border: 1px solid var(--line);
  border-radius: 10px;
  overflow: hidden;
  background: #f2f4f7;
}

.picker__map--loading {
  display: flex;
  align-items: center;
  justify-content: center;
}

.picker__mask {
  color: var(--ink-mute);
  font-size: 13px;
}

.picker__hint {
  margin: 8px 0 0;
  font-size: 12.5px;
  color: var(--ink-mute);
}

.picker__result {
  margin-top: 10px;
  padding: 10px 12px;
  border: 1px solid var(--line);
  border-radius: 10px;
  background: #fafbfc;
}

.picker__addr {
  font-size: 13px;
  font-weight: 550;
  margin-bottom: 4px;
  word-break: break-all;
}
</style>
