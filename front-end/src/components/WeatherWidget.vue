<template>
  <!--
    顶栏天气：放在「公告」左边。

    为什么是这种形态：
      - 顶栏只有 62px 高，默认只露「图标 + 温度 + 城市」，保证一眼能看懂；
      - 鼠标悬停才展开详情（体感/湿度/风/未来 3 天），避免长期占地方；
      - 天气是「看一眼」的信息，所以做成无边框、白底的一行展示，
        看起来是顶栏信息而不是按钮；失败时点击可以重试。
  -->
  <div
    class="weather"
    @mouseenter="onEnter"
    @mouseleave="onLeave"
    @focusin="onEnter"
    @focusout="onLeave"
  >
    <button
      class="weather__trigger"
      type="button"
      :aria-expanded="open ? 'true' : 'false'"
      aria-haspopup="dialog"
      :title="status === 'error' ? '天气加载失败，点击重试' : '查看天气预报'"
      @click="onTrigger"
    >
      <template v-if="status === 'ready'">
        <WeatherIcon class="weather__icon" :name="now.icon" />
        <span class="weather__temp">{{ now.temp }}<i>°</i></span>
        <span class="weather__text">
          <b class="weather__city">{{ city }}</b>
          <small class="weather__label">{{ now.label }}</small>
        </span>
      </template>
      <template v-else-if="status === 'error'">
        <WeatherIcon class="weather__icon" name="cloud" />
        <span class="weather__text">
          <b class="weather__city">天气</b>
          <small class="weather__label">加载失败</small>
        </span>
      </template>
      <template v-else>
        <span class="weather__skeleton"></span>
        <span class="weather__text">
          <b class="weather__city">天气</b>
          <small class="weather__label">定位中…</small>
        </span>
      </template>
    </button>

    <transition name="weather-fade">
      <div v-if="open && status === 'ready'" class="weather__panel" role="dialog" aria-label="天气预报">
        <header class="weather__head">
          <div>
            <strong>{{ city }}</strong>
            <small>{{ todayText }}</small>
          </div>
          <span class="weather__badge">{{ now.label }}</span>
        </header>

        <div class="weather__hero">
          <WeatherIcon class="weather__hero-icon" :name="now.icon" />
          <span class="weather__hero-temp">{{ now.temp }}<i>°</i></span>
          <div class="weather__hero-side">
            <span>体感 {{ now.feelsLike }}°</span>
            <small>{{ now.isDay ? '白天' : '夜间' }}</small>
          </div>
        </div>

        <dl class="weather__facts">
          <div>
            <dt>湿度</dt>
            <dd>{{ now.humidity }}%</dd>
          </div>
          <div>
            <dt>风速</dt>
            <dd>{{ now.wind }} km/h</dd>
          </div>
          <div>
            <dt>降水</dt>
            <dd>{{ now.precipitation }} mm</dd>
          </div>
        </dl>

        <ul class="weather__days">
          <li v-for="(day, i) in days" :key="day.date">
            <span class="weather__day-name">{{ dayLabel(i) }}</span>
            <WeatherIcon class="weather__day-icon" :name="day.icon" />
            <span class="weather__day-text">{{ day.label }}</span>
            <span class="weather__day-temp">{{ day.min }}° / <b>{{ day.max }}°</b></span>
          </li>
        </ul>

        <p class="weather__foot">数据来源 Open-Meteo · 按 IP 定位，仅供参考</p>
      </div>
    </transition>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import WeatherIcon from './WeatherIcon.vue'
import { fetchWeather, locateByIp } from '../utils/weather'

/** 30 分钟刷新一次：天气不需要秒级更新，刷太勤反而会被第三方限流 */
const REFRESH_MS = 30 * 60 * 1000

const open = ref(false)
const status = ref('loading') // loading | ready | error
const city = ref('')
const now = ref(null)
const days = ref([])

let refreshTimer = null

const todayText = computed(() => {
  const d = new Date()
  return `${d.getMonth() + 1}月${d.getDate()}日`
})

function dayLabel(index) {
  return ['今天', '明天', '后天', '大后天'][index] || ''
}

async function load() {
  // 只有首次加载才显示「定位中」：定时刷新时保留上一次的数据，
  // 否则每 30 分钟顶栏会闪一下，弹层开着的话还会被卸载重建。
  if (!now.value) status.value = 'loading'
  try {
    // 定位结果在 utils/weather.js 里有会话级缓存，刷新天气不会重复打 IP 接口
    const location = await locateByIp()
    city.value = location.city
    const weather = await fetchWeather(location.latitude, location.longitude)
    now.value = weather
    days.value = weather.days
    status.value = 'ready'
  } catch {
    // 刷新失败时如果已有旧数据就继续用旧数据，不打扰用户；
    // 首次加载失败则只在按钮上提示，点击可重试。
    if (!now.value) {
      status.value = 'error'
      open.value = false
    }
  }
}

function onEnter() {
  // 加载中/失败时不弹空面板；失败态交给点击重试
  if (status.value === 'ready') open.value = true
}

function onLeave() {
  open.value = false
}

function onTrigger() {
  // 触发方式是悬停，点击只保留一个用途：加载失败后重试
  if (status.value === 'error') load()
}

/** 按 Esc 收起，避免弹层一直挂在顶栏上挡内容 */
function onKeydown(e) {
  if (e.key === 'Escape') open.value = false
}

onMounted(() => {
  load()
  refreshTimer = setInterval(load, REFRESH_MS)
  document.addEventListener('keydown', onKeydown)
})

onBeforeUnmount(() => {
  if (refreshTimer) clearInterval(refreshTimer)
  document.removeEventListener('keydown', onKeydown)
})
</script>

<style scoped>
.weather {
  position: relative;
}

/* ===== 顶栏上的一行信息（刻意做成不像按钮） ===== */
.weather__trigger {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  height: 38px;
  padding: 0;
  border: 0;
  border-radius: 0;
  background: transparent;
  color: var(--ink);
  font-family: inherit;
  cursor: default;
  transition: opacity 0.15s;
}

/* 悬停只做极轻微的不透明度反馈，没有边框和底色 */
.weather__trigger:hover {
  opacity: 0.8;
}

/* 鼠标点出来的焦点不画框，键盘 Tab 过来的才画，保证可访问性 */
.weather__trigger:focus {
  outline: none;
}

.weather__trigger:focus-visible {
  outline: 1px solid var(--line-strong);
  outline-offset: 3px;
}

.weather__icon {
  width: 22px;
  height: 22px;
}

.weather__temp {
  font-size: 19px;
  font-weight: 650;
  line-height: 1;
  letter-spacing: -0.4px;
}

.weather__temp i {
  font-style: normal;
  font-size: 12px;
  font-weight: 600;
  vertical-align: super;
}

.weather__text {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  line-height: 1.2;
}

.weather__city {
  font-size: 12.5px;
  font-weight: 600;
}

.weather__label {
  font-size: 11px;
  color: var(--ink-mute);
}

/* 定位中的占位：一个缓慢呼吸的小方块，比转圈更贴近全站的直角风格 */
.weather__skeleton {
  width: 22px;
  height: 22px;
  background: var(--brand-soft);
  animation: weather-pulse 1.2s ease-in-out infinite;
}

@keyframes weather-pulse {
  0%,
  100% {
    opacity: 0.35;
  }
  50% {
    opacity: 0.9;
  }
}

/* ===== 展开面板 ===== */
.weather__panel {
  position: absolute;
  top: calc(100% + 8px);
  right: 0;
  width: 296px;
  padding: 14px;
  background: var(--panel);
  border: 1px solid var(--line-strong);
  border-radius: 0;
  z-index: 60;
}

/* 透明桥接：盖住按钮和面板之间 8px 的缝，
   否则鼠标从顶部信息移到面板的瞬间会触发 mouseleave，面板一闪就没 */
.weather__panel::before {
  content: '';
  position: absolute;
  left: 0;
  right: 0;
  top: -10px;
  height: 10px;
}

.weather__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
}

.weather__head strong {
  display: block;
  font-size: 14px;
}

.weather__head small {
  font-size: 11.5px;
  color: var(--ink-mute);
}

.weather__badge {
  padding: 1px 7px;
  border: 1px solid var(--line);
  font-size: 11.5px;
  color: var(--ink-soft);
}

.weather__hero {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 12px;
}

.weather__hero-icon {
  width: 40px;
  height: 40px;
}

.weather__hero-temp {
  font-size: 36px;
  font-weight: 650;
  line-height: 1;
  letter-spacing: -1px;
}

.weather__hero-temp i {
  font-style: normal;
  font-size: 18px;
  font-weight: 600;
  vertical-align: super;
}

.weather__hero-side {
  display: flex;
  flex-direction: column;
  margin-left: auto;
  text-align: right;
  font-size: 12.5px;
  color: var(--ink-soft);
  line-height: 1.5;
}

.weather__hero-side small {
  font-size: 11px;
  color: var(--ink-mute);
}

.weather__facts {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  margin: 14px 0 0;
  padding: 10px 0;
  border-top: 1px solid var(--line);
  border-bottom: 1px solid var(--line);
}

.weather__facts > div {
  text-align: center;
}

.weather__facts > div + div {
  border-left: 1px solid var(--line);
}

.weather__facts dt {
  font-size: 11px;
  color: var(--ink-mute);
}

.weather__facts dd {
  margin: 2px 0 0;
  font-size: 12.5px;
  font-weight: 600;
}

.weather__days {
  list-style: none;
  margin: 8px 0 0;
  padding: 0;
}

.weather__days li {
  display: grid;
  grid-template-columns: 42px 24px 1fr auto;
  align-items: center;
  gap: 8px;
  padding: 5px 0;
  font-size: 12.5px;
}

.weather__day-name {
  color: var(--ink-soft);
}

.weather__day-icon {
  width: 22px;
  height: 22px;
}

.weather__day-text {
  color: var(--ink-mute);
}

.weather__day-temp {
  color: var(--ink-soft);
  font-variant-numeric: tabular-nums;
}

.weather__day-temp b {
  color: var(--ink);
}

.weather__foot {
  margin: 10px 0 0;
  padding-top: 8px;
  border-top: 1px solid var(--line);
  font-size: 11px;
  color: var(--ink-mute);
}

.weather-fade-enter-active,
.weather-fade-leave-active {
  transition: opacity 0.12s ease, transform 0.12s ease;
}

.weather-fade-enter-from,
.weather-fade-leave-to {
  opacity: 0;
  transform: translateY(-4px);
}

/* 窄屏只保留图标和温度，城市/天气描述让位给业务内容 */
@media (max-width: 860px) {
  .weather__text {
    display: none;
  }
}
</style>
