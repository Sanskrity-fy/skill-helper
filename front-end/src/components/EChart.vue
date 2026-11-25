<template>
  <div ref="host" class="echart-host" :style="{ height }"></div>
</template>

<script setup>
import { onBeforeUnmount, onMounted, ref, shallowRef, watch } from 'vue'
import echarts from '../utils/echarts'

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
  chart.value = echarts.init(host.value)
  chart.value.setOption(props.option || {}, true)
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
  // 不 dispose 会泄漏 canvas 和事件监听：单页应用切换路由几十次后内存明显上涨
  chart.value?.dispose()
  chart.value = null
})
</script>

<style scoped>
.echart-host {
  width: 100%;
  min-height: 180px;
}
</style>
