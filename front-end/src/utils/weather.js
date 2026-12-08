/**
 * 天气数据层：IP 定位 + Open-Meteo 天气预报。
 *
 * 为什么不用高德天气：
 *   高德的天气接口（restapi.amap.com/v3/weather/weatherInfo）必须用【Web 服务】key，
 *   而项目目前只在前端配了 JS API key（地图选点用），后端 amap.enabled 还是关闭状态；
 *   想走通就得再申请 key、再加一层后端代理，成本明显高于收益。
 *
 * 选 Open-Meteo 的理由：
 *   1. 完全免费、不需要 key —— 前端可直接调用，不涉及把密钥暴露到浏览器；
 *   2. 支持和风一样的实况 + 多日预报，字段够用；
 *   3. 响应带 CORS 头，不需要为它单独开网关代理。
 *   代价是天气状况返回的是 WMO 天气码（数字），中文描述和图标要自己映射，
 *   下面的 WEATHER_CODES 就是这层映射。
 *
 * 定位为什么要单独找 IP 服务：
 *   Open-Meteo 只认经纬度，不认 IP。浏览器自带的 navigator.geolocation 会弹权限框，
 *   放在顶栏这种「每次进系统都要看一眼」的位置上太打扰，所以改用 IP 粗定位。
 *   主用 BigDataCloud（免 key、直接按请求方 IP 返回城市和经纬度），
 *   失败再试 ipwho.is，都失败就落到兜底城市，保证组件永远有内容可渲染。
 */

/** 所有定位手段都失败时的兜底城市（北京），避免顶栏出现一块空白 */
const FALLBACK_CITY = { city: '北京', latitude: 39.9042, longitude: 116.4074 }

/** IP 定位结果缓存：同一次会话里城市不会变，没必要每 30 分钟重查一遍 */
let cachedLocation = null

/**
 * 带超时的 JSON 请求。
 * 第三方接口不可控，必须自己掐断，否则网络一慢整个组件会一直卡在「定位中」。
 */
async function fetchJson(url, timeout = 8000) {
  const controller = new AbortController()
  const timer = setTimeout(() => controller.abort(), timeout)
  try {
    const res = await fetch(url, {
      signal: controller.signal,
      headers: { Accept: 'application/json' }
    })
    if (!res.ok) throw new Error(`HTTP ${res.status}`)
    return await res.json()
  } finally {
    clearTimeout(timer)
  }
}

/** 经纬度是否可用：0,0 是海洋上的占位坐标，不能当成有效位置 */
function validCoord(lat, lon) {
  return (
    Number.isFinite(lat) &&
    Number.isFinite(lon) &&
    !(lat === 0 && lon === 0) &&
    Math.abs(lat) <= 90 &&
    Math.abs(lon) <= 180
  )
}

/**
 * 按当前出口 IP 粗定位，返回 { city, latitude, longitude }。
 * 两个服务都是「不传参数就按请求方 IP 查」，所以前端不需要知道自己的公网 IP。
 */
export async function locateByIp() {
  if (cachedLocation) return cachedLocation

  // 主源：BigDataCloud 的 reverse-geocode-client，免 key，返回城市名 + 经纬度。
  // localityLanguage=zh 让城市名返回中文（默认是英文，显示在中文界面里很突兀）。
  try {
    const data = await fetchJson(
      'https://api.bigdatacloud.net/data/reverse-geocode-client?localityLanguage=zh'
    )
    const lat = Number(data.latitude)
    const lon = Number(data.longitude)
    if (validCoord(lat, lon)) {
      cachedLocation = {
        city: data.city || data.locality || data.principalSubdivision || '当前位置',
        latitude: lat,
        longitude: lon
      }
      return cachedLocation
    }
  } catch {
    // 主源失败不抛错，继续试备用源
  }

  // 备用源：ipwho.is，同样免 key；lang=zh 同样是为了中文城市名
  try {
    const data = await fetchJson('https://ipwho.is/?lang=zh')
    const lat = Number(data.latitude)
    const lon = Number(data.longitude)
    if (data.success !== false && validCoord(lat, lon)) {
      cachedLocation = {
        city: data.city || '当前位置',
        latitude: lat,
        longitude: lon
      }
      return cachedLocation
    }
  } catch {
    // 备用源也失败，走兜底
  }

  cachedLocation = { ...FALLBACK_CITY }
  return cachedLocation
}

/**
 * WMO 天气码 → 中文描述 + 图标类型。
 *
 * 图标类型对应 WeatherIcon.vue 里的一套线稿图标；tone 用来给顶栏按钮上一点点
 * 天气氛围色（晴偏暖、雨雪偏冷），不至于像一块纯白按钮。
 * 码表来源：Open-Meteo 文档的 WMO Weather interpretation codes。
 */
export function describeWeather(code, isDay = true) {
  if (code === 0) {
    return isDay
      ? { label: '晴', icon: 'sun', tone: 'sun' }
      : { label: '晴', icon: 'moon', tone: 'night' }
  }
  if (code === 1) return { label: '晴间多云', icon: isDay ? 'partly' : 'partly-night', tone: 'sun' }
  if (code === 2) return { label: '多云', icon: isDay ? 'partly' : 'partly-night', tone: 'cloud' }
  if (code === 3) return { label: '阴', icon: 'cloud', tone: 'cloud' }
  if (code === 45 || code === 48) return { label: '雾', icon: 'fog', tone: 'cloud' }
  if (code >= 51 && code <= 57) return { label: '毛毛雨', icon: 'drizzle', tone: 'rain' }
  if (code >= 61 && code <= 65) return { label: code === 61 ? '小雨' : code === 63 ? '中雨' : '大雨', icon: 'rain', tone: 'rain' }
  if (code === 66 || code === 67) return { label: '冻雨', icon: 'rain', tone: 'rain' }
  if (code >= 71 && code <= 77) return { label: '降雪', icon: 'snow', tone: 'snow' }
  if (code >= 80 && code <= 82) return { label: '阵雨', icon: 'rain', tone: 'rain' }
  if (code === 85 || code === 86) return { label: '阵雪', icon: 'snow', tone: 'snow' }
  if (code >= 95) return { label: '雷阵雨', icon: 'thunder', tone: 'thunder' }
  return { label: '未知', icon: 'cloud', tone: 'cloud' }
}

/**
 * 取实况 + 未来 4 天预报（第 0 天就是今天，用于弹层里的「今天/明天/后天」）。
 *
 * 只取组件真正会展示的字段：宁可少取，也不要为了以后可能用到而把响应撑大。
 */
export async function fetchWeather(latitude, longitude) {
  const params = new URLSearchParams({
    latitude: String(latitude),
    longitude: String(longitude),
    current:
      'temperature_2m,relative_humidity_2m,apparent_temperature,precipitation,weather_code,wind_speed_10m,is_day',
    daily: 'weather_code,temperature_2m_max,temperature_2m_min',
    timezone: 'auto',
    forecast_days: '4',
    wind_speed_unit: 'kmh'
  })

  const data = await fetchJson(`https://api.open-meteo.com/v1/forecast?${params}`)
  const current = data.current || {}
  const daily = data.daily || {}

  const round = (value) => {
    const n = Number(value)
    return Number.isFinite(n) ? Math.round(n) : null
  }

  const days = (daily.time || []).slice(0, 4).map((date, i) => {
    const code = Number(daily.weather_code?.[i])
    return {
      date,
      code,
      max: round(daily.temperature_2m_max?.[i]),
      min: round(daily.temperature_2m_min?.[i]),
      ...describeWeather(code, true)
    }
  })

  const code = Number(current.weather_code)
  return {
    code,
    temp: round(current.temperature_2m),
    feelsLike: round(current.apparent_temperature),
    humidity: round(current.relative_humidity_2m),
    wind: round(current.wind_speed_10m),
    precipitation: Number(current.precipitation) || 0,
    isDay: current.is_day === 1,
    ...describeWeather(code, current.is_day === 1),
    days
  }
}
