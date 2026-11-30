/**
 * 全局 echarts 实例登记表。
 *
 * 为什么需要这么一个东西：
 *   导出 PDF 时页面会切换成「打印布局」（隐藏侧边栏、并排图改单列），
 *   容器宽度随之变化。echarts 的画布尺寸是 init 时按容器算好的固定像素，
 *   容器变宽而画布不变的话，打印出来每张图右侧都会空出白边。
 *   所以导出前必须把所有图表 resize 一遍，而这一步需要拿到「当前页面上所有实例」。
 *
 * 为什么不用模板 ref 收集：
 *   看板里的图表大多带 v-if（没数据时不渲染），ref 会时有时无、顺序也不保证；
 *   组件自己在 mount/unmount 时登记/注销，天然和生命周期对齐，不会漏也不会留野引用。
 *
 * 这个表是模块级单例，全应用共用。目前只有「数据看板」会一次挂多个图表，
 * 其它页面挂一两个也无所谓 —— resize 本身很便宜。
 */

const instances = new Set()

export function registerChart(instance) {
  if (instance) instances.add(instance)
}

export function unregisterChart(instance) {
  if (instance) instances.delete(instance)
}

/**
 * 让所有登记的图表按当前容器尺寸重算画布。
 *
 * 用 try/catch 包住单个实例：卸载过程中可能出现「已经从表里拿到、但实例已 dispose」
 * 的瞬间，直接调用会抛 "Instance is disposed"。
 * 这种情况顺手把它从表里删掉，避免下次还踩。
 */
export function resizeAllCharts() {
  instances.forEach((chart) => {
    try {
      chart.resize()
    } catch {
      instances.delete(chart)
    }
  })
}

/** 当前登记的图表数量，仅用于调试与冒烟测试 */
export function chartCount() {
  return instances.size
}
