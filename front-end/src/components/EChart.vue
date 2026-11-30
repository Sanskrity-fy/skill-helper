<template>
  <div ref="host" class="echart-host" :style="{ height }"></div>
</template>

<script setup>
import { onBeforeUnmount, onMounted, ref, shallowRef, watch } from 'vue'
import echarts from '../utils/echarts'
import { registerChart, unregisterChart } from '../utils/chartRegistry'

/**
 * ECharts 通用容器组件。
 *
 * 只做四件事：初始化、跟随 option 更新、自适应尺寸、卸载时销毁。
 * 业务配置（series/xAxis/tooltip…）全部由父组件以 computed 形式传进来，
 * 图表逻辑和业务逻辑不混在一起。
 *
 * 【用 shallowRef 而不是 ref】
 * echarts 实例上有大量内部状态和循环引用，用 ref() 会被 Vue 深度代理，
 * 既拖慢 setOption 又可能在某些版本上因为代理而报错。shallowRef 只做浅层响应。
 */
const props = defineProps({
  /** ECharts option 对象 */
  option: { type: Object, default: () => ({}) },
  /** 容器高度，直接写 CSS 长度，如 '320px' */
  height: { type: String, default: '320px' }
})

const emit = defineEmits(['ready'])

const host = ref(null)
const chart = shallowRef(null)
let observer = null
let rafId = 0

function resize() {
  // ✓ 用 rAF 合并同一帧内的多次 resize 回调。
  //   ResizeObserver 在 resize 引发布局微调时会再次触发，直接调用 resize() 可能自己喂自己，
  //   表现为控制台不停输出且 CPU 占用升高。
  if (rafId) return
  rafId = requestAnimationFrame(() => {
    rafId = 0
    chart.value?.resize()
  })
}

onMounted(() => {
  if (!host.value) return
  /*
   * devicePixelRatio 至少取 2（而不是系统的 1）：
   * echarts 的画布是一张位图，像素比就是它的「分辨率」。
   * 屏幕上 1 倍够用，但这个看板要支持导出 PDF —— 打印机是 300dpi 级别，
   * 1 倍画布放大到纸面上会明显发虚，图例和刻度几乎看不清。
   * 提到 2 倍后，打印出来的折线、文字边缘都是清晰的，
   * 代价是画布内存变成 4 倍（几张 1000×300 的图完全可以接受）。
   */
  const dpr = Math.max(window.devicePixelRatio || 1, 2)
  chart.value = echarts.init(host.value, null, { devicePixelRatio: dpr })
  chart.value.setOption(props.option || {}, true)
  // 登记到全局表：导出 PDF 前需要一次性把所有图表按打印布局 resize
  registerChart(chart.value)
  emit('ready', chart.value)

  /*
   * 用 ResizeObserver 而不是只监听 window.resize：
   * 侧边栏折叠、grid 断点换行、父容器 display 切换，都不会触发 window 的 resize 事件。
   * 只靠 window.resize 的典型症状是「窗口没变，但图表右侧被裁掉一截」。
   */
  if (typeof ResizeObserver !== 'undefined') {
    observer = new ResizeObserver(resize)
    observer.observe(host.value)
  }
  window.addEventListener('resize', resize)
})

watch(
  () => props.option,
  (opt) => {
    /*
     * notMerge = true（setOption 的第二个参数）：
     * 切换日期区间时数据点个数会变化，合并模式会把上一份的残余系列、坐标轴、图例留在图上，
     * 表现为「换成 7 天后还能看到 30 天的图例」。这里一律整体替换。
     */
    chart.value?.setOption(opt || {}, true)
  },
  { deep: true }
)

onBeforeUnmount(() => {
  if (rafId) {
    cancelAnimationFrame(rafId)
    rafId = 0
  }
  if (observer) {
    observer.disconnect()
    observer = null
  }
  window.removeEventListener('resize', resize)
  // 先从登记表摘掉再 dispose：反过来的话 resizeAllCharts 可能刚好拿到已销毁的实例
  unregisterChart(chart.value)
  // 不 dispose 会泄漏 canvas 和事件监听：单页应用切换路由几十次后内存明显上涨
  chart.value?.dispose()
  chart.value = null
})

/**
 * 暴露给父组件：
 *   resize() —— 父组件改完布局（比如切打印样式）后主动让图表重算尺寸。
 * 父组件一般用 utils/chartRegistry 的 resizeAllCharts 统一处理，
 * 这里保留单实例方法，方便将来只局部刷新某一张图。
 */
defineExpose({ resize })
</script>

<style scoped>
.echart-host {
  width: 100%;
  min-height: 180px;
}
</style>
