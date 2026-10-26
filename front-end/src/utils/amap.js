/**
 * 高德地图 JS API 的按需加载器。
 *
 * 为什么不在 index.html 里直接写 <script>：
 *   1. 一个 SPA 里可能只有「地址选点」这一个场景用到地图，首屏不该为它买单；
 *   2. key 只能来自环境变量，写死在 HTML 里等于把 key 提交进仓库；
 *   3. 没配 key 时要能优雅降级（提示怎么配），而不是整个应用白屏或报一堆 404。
 *
 * 【两种 key 不是一回事，别混】
 *   - 本文件用的是【JS API key】：给浏览器里的地图控件用，需要在控制台绑定域名白名单；
 *   - 后端 skill-order 的 DistanceService 用的是【Web 服务 key】：走服务端 IP 白名单，
 *     算买卖双方距离用。两者在控制台是两个独立应用，不能互相替代。
 *
 * 【安全密钥】高德 2.0 起，JS API key 通常要和「安全密钥」配对使用，
 *   安全密钥必须在加载脚本【之前】挂到 window._AMapSecurityConfig 上，
 *   否则控制台会报 INVALID_USER_SCODE。所以下面先设配置再插 script。
 *
 * 配置方式：在 front-end/.env.local（已被 gitignore）里写
 *   VITE_AMAP_JS_KEY=你的JS_API_key
 *   VITE_AMAP_SECURITY_CODE=你的安全密钥
 */

/** JS API key（编译期注入，没配就是空串） */
export const AMAP_JS_KEY = import.meta.env.VITE_AMAP_JS_KEY || ''

/** 安全密钥（可选，但高德 2.0 通常必须有） */
export const AMAP_SECURITY_CODE = import.meta.env.VITE_AMAP_SECURITY_CODE || ''

/** 是否已配置，未配置时 UI 应该显示「去配置」的提示而不是空白地图 */
export const isAmapConfigured = Boolean(AMAP_JS_KEY)

/** 需要的地图插件：逆地理编码、输入提示、地点搜索、定位 */
const PLUGINS = ['AMap.Geocoder', 'AMap.AutoComplete', 'AMap.PlaceSearch', 'AMap.Geolocation']

/** 单飞：并发调用只会插一次 script，避免重复加载导致 AMap 被覆盖 */
let loadingPromise = null

/**
 * 加载高德 JS API，返回 window.AMap。
 *
 * 失败一律 reject 一个可读的错误，调用方负责展示（不要静默吞掉，
 * 否则用户只会看到一片空白，还以为是自己网络问题）。
 */
export function loadAmap() {
  if (typeof window === 'undefined') {
    return Promise.reject(new Error('当前环境没有 window，无法加载高德地图'))
  }
  if (window.AMap) {
    return Promise.resolve(window.AMap)
  }
  if (loadingPromise) {
    return loadingPromise
  }
  if (!isAmapConfigured) {
    return Promise.reject(
      new Error('未配置高德 JS API key：请在前端目录的 .env.local 里设置 VITE_AMAP_JS_KEY')
    )
  }

  loadingPromise = new Promise((resolve, reject) => {
    // 安全密钥必须在脚本加载前挂上，否则地图会以 INVALID_USER_SCODE 拒绝服务
    if (AMAP_SECURITY_CODE) {
      window._AMapSecurityConfig = { securityJsCode: AMAP_SECURITY_CODE }
    }

    const script = document.createElement('script')
    script.async = true
    script.src =
      'https://webapi.amap.com/maps?v=2.0' +
      `&key=${encodeURIComponent(AMAP_JS_KEY)}` +
      `&plugin=${PLUGINS.join(',')}`
    script.onload = () => {
      if (window.AMap) {
        resolve(window.AMap)
      } else {
        loadingPromise = null
        reject(new Error('高德 SDK 已加载但 window.AMap 不可用'))
      }
    }
    script.onerror = () => {
      // 允许下次重试（比如用户刚把 key 填进 .env.local 并重启了 dev server）
      loadingPromise = null
      reject(new Error('高德 JS API 加载失败：请检查 key 是否正确、域名白名单是否包含当前地址'))
    }
    document.head.appendChild(script)
  })

  return loadingPromise
}
