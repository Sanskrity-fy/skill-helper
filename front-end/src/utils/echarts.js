/**
 * ECharts 按需注册（tree-shaking）。
 *
 * 【为什么不直接 import * as echarts from 'echarts'】
 * 完整引入会把 1MB+ 的 echarts 全量打进包里（柱、线、饼、地图、3D、关系图、仪表盘全都算上），
 * 而看板实际只用到 3 种图 + 4 个组件。按需注册后进入打包的只有用到的那部分，
 * vite build 的产物明显更小，首屏也更快。
 *
 * 【为什么收敛到这一个文件】
 * 按需注册是「一次注册、全局可用」的副作用式 API：如果每个页面各写一遍 echarts.use([...])，
 * 不同页面注册的组件集合就会不一致 —— A 页面能画饼图、B 页面从 B 页面首次进入时饼图空白，
 * 这种 bug 只在特定进入顺序下复现，极难排查。所以统一在这里注册一次，页面只 import 这里导出的对象。
 *
 * 新增图表类型时：在 charts 里加对应的 *Chart，并把用到的组件（比如 DataZoomComponent）补进 components。
 */
import * as echarts from 'echarts/core'
import { BarChart, LineChart, PieChart } from 'echarts/charts'
import {
  GridComponent,
  LegendComponent,
  TitleComponent,
  TooltipComponent
} from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'

echarts.use([
  // 图表类型：看板用到的三种
  BarChart, // 组合图里的柱、类目排行横向条形
  LineChart, // 趋势折线、面积图、多类目折线
  PieChart, // 技能上架构成环形图
  // 组件：直角坐标系、悬浮提示、图例、标题
  GridComponent,
  TooltipComponent,
  LegendComponent,
  TitleComponent,
  // 渲染器：只用 Canvas（SVG 渲染器体积更大，看板没有这个需求）
  CanvasRenderer
])

export default echarts
