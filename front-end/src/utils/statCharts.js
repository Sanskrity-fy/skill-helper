/**
 * 数据看板的 5 个 ECharts 配置构造器。
 *
 * 【为什么从 .vue 里抽出来】
 *   option 是纯数据变换（数据进、配置对象出），不含任何响应式或 DOM 依赖。
 *   抽成纯函数后有两个好处：
 *     1) 可以在 Node 里用 echarts 的 SSR 能力直接渲染验证（真实跑一遍 setOption），
 *        而不是只靠「能编译过」这种弱保障 —— 配置写错时构建是不会报错的，
 *        只会在浏览器里表现为图表空白；
 *     2) 看板页面变薄，只剩下「取数 + 组装参数」，业务逻辑和图形细节分开。
 *
 * 刻意**五种图形各不相同**（组合图 / 面积图 / 环形饼 / 横向条形 / 多线折线），
 * 不是随便换着玩：每张图回答一个不同的问题，见各函数注释。
 *
 * 缺数据的表达统一为 null 而不是 0（见 alignSeries 的说明），
 * 所以所有 series 都显式设置 connectNulls: false。
 */
// 显式写 .js 后缀：本模块是纯函数，需要能脱离打包器直接在 Node 里 import
// （图表配置的 SSR 冒烟校验就是这么跑的）。Node 的 ESM 解析不接受省略扩展名，
// 而 Vite 两种写法都支持，所以统一用带后缀的写法不影响任何一侧。
import { formatPrice } from './format.js'

/**
 * 调色板：与 styles/main.css 的 CSS 变量对齐，
 * 保证图表、卡片、标签是同一套视觉语言。
 */
export const PALETTE = {
  brand: '#3b6ef6',
  brandLight: '#7ba1ff',
  ok: '#12a06a',
  warn: '#c47b09',
  purple: '#7b4bff',
  cyan: '#0ea5b7',
  idle: '#c9d2e3',
  text: '#5b6577',
  mute: '#8a93a4',
  line: '#e3e8f0'
}

/** 公共坐标轴样式，避免 5 份配置里复制粘贴出一致性 bug */
const axisCommon = {
  axisTick: { show: false },
  axisLine: { lineStyle: { color: PALETTE.line } },
  axisLabel: { color: PALETTE.mute, fontSize: 11 }
}

const valueAxis = {
  type: 'value',
  minInterval: 1,
  splitLine: { lineStyle: { color: PALETTE.line, type: 'dashed' } },
  axisLabel: { color: PALETTE.mute, fontSize: 11 }
}

/** 竖向渐变（柱子/面积用） */
function verticalGradient(from, to) {
  return {
    type: 'linear',
    x: 0,
    y: 0,
    x2: 0,
    y2: 1,
    colorStops: [
      { offset: 0, color: from },
      { offset: 1, color: to }
    ]
  }
}

/** 横向渐变（横向条形图用） */
function horizontalGradient(from, to) {
  return {
    type: 'linear',
    x: 0,
    y: 0,
    x2: 1,
    y2: 0,
    colorStops: [
      { offset: 0, color: from },
      { offset: 1, color: to }
    ]
  }
}

/* ==========================================================================
 * 图 1：订单量与成交额 —— 组合图（柱 + 折线，双 Y 轴）
 *
 * 回答的问题：单量和金额是否同步增长（有没有「单多钱少」的低价促销迹象）。
 * 为什么用双 Y 轴：订单数是几个到几十的量级，成交额是几百到几万，
 * 共用一个轴时订单柱会被压成一条贴地的线，完全看不出变化。
 * ========================================================================== */
export function buildOrderOption({ dates = [], count = [], amount = [] } = {}) {
  return {
    grid: { left: 8, right: 8, top: 48, bottom: 4, containLabel: true },
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
    legend: {
      top: 0,
      right: 0,
      icon: 'roundRect',
      itemWidth: 10,
      itemHeight: 10,
      textStyle: { color: PALETTE.text, fontSize: 12 }
    },
    xAxis: { type: 'category', data: dates, ...axisCommon },
    yAxis: [
      {
        ...valueAxis,
        name: '订单数',
        nameTextStyle: { color: PALETTE.mute, fontSize: 11 }
      },
      {
        ...valueAxis,
        name: '成交额(元)',
        nameTextStyle: { color: PALETTE.mute, fontSize: 11 },
        // 右轴不画网格线，否则两条虚线交错，图会很脏
        splitLine: { show: false }
      }
    ],
    series: [
      {
        name: '订单数',
        type: 'bar',
        data: count,
        barMaxWidth: 20,
        itemStyle: {
          borderRadius: [4, 4, 0, 0],
          color: verticalGradient(PALETTE.brandLight, PALETTE.brand)
        }
      },
      {
        name: '成交额',
        type: 'line',
        yAxisIndex: 1,
        data: amount,
        smooth: true,
        symbol: 'circle',
        symbolSize: 6,
        connectNulls: false,
        lineStyle: { width: 2.5, color: PALETTE.warn },
        itemStyle: { color: PALETTE.warn }
      }
    ]
  }
}

/* ==========================================================================
 * 图 2：每日新增用户 —— 平滑面积图
 *
 * 回答的问题：拉新节奏怎么样（是平稳增长还是集中爆发）。
 * 用面积图而不是柱状图：这里读的是「趋势形状」，填充面积让波峰波谷更直观，
 * 而且和上面那张带柱子的组合图形成区分，不会一屏全是柱子。
 * ========================================================================== */
export function buildUserOption({ dates = [], values = [] } = {}) {
  return {
    grid: { left: 8, right: 16, top: 16, bottom: 4, containLabel: true },
    tooltip: { trigger: 'axis' },
    xAxis: { type: 'category', data: dates, boundaryGap: false, ...axisCommon },
    yAxis: { ...valueAxis },
    series: [
      {
        name: '新增用户',
        type: 'line',
        data: values,
        smooth: true,
        // symbol: 'none' —— 30 个数据点全画圆点会糊成一片，只保留线 + 悬浮提示
        symbol: 'none',
        connectNulls: false,
        lineStyle: { width: 2.5, color: PALETTE.purple },
        areaStyle: { color: verticalGradient('rgba(123, 75, 255, 0.30)', 'rgba(123, 75, 255, 0.02)') }
      }
    ]
  }
}

/* ==========================================================================
 * 图 3：技能上架构成 —— 环形饼图
 *
 * 回答的问题：供给侧健康度 —— 有多少技能卡在「待审核 / 已下架 / 审核驳回」。
 * 为什么用环形而不是实心饼：中间留白可以放总数，而且环形在两个占比时的视觉对比更清楚。
 * 注意这不是趋势图：它表达的是「截至数据截止日的时点构成」，所以数据来自 overview 的快照。
 * ========================================================================== */
export function buildSkillPieOption({ onSale = 0, offSale = 0 } = {}) {
  return {
    tooltip: { trigger: 'item', formatter: '{b}：{c} 个（{d}%）' },
    legend: {
      bottom: 0,
      icon: 'circle',
      itemWidth: 10,
      itemHeight: 10,
      textStyle: { color: PALETTE.text, fontSize: 12 }
    },
    series: [
      {
        type: 'pie',
        radius: ['52%', '74%'],
        center: ['50%', '44%'],
        avoidLabelOverlap: true,
        // 白色描边把两块切开，不然颜色接近时边界会糊在一起
        itemStyle: { borderColor: '#fff', borderWidth: 2 },
        label: { show: false },
        emphasis: {
          label: { show: true, fontWeight: 600, fontSize: 13, formatter: '{b}\n{c} 个' }
        },
        data: [
          { value: onSale, name: '在架', itemStyle: { color: PALETTE.ok } },
          { value: offSale, name: '未上架', itemStyle: { color: PALETTE.idle } }
        ]
      }
    ]
  }
}

/* ==========================================================================
 * 图 4：类目成交额排行 —— 横向条形图
 *
 * 回答的问题：到底哪些品类在赚钱（排第几比「具体是多少」更重要）。
 * 为什么用横向条形：类目名是中文，竖排时要么旋转 45° 要么被截断；
 * 横向布局把类目名放在左边，可以完整显示，而且天然按长度排出「排行」的观感。
 * ========================================================================== */
export function buildCategoryBarOption({ rows = [] } = {}) {
  // 类目轴从下往上绘制，所以数据整体反向，视觉上最大值才落在最上方
  const names = rows.map((r) => r.name).reverse()
  const values = rows.map((r) => r.value).reverse()

  return {
    grid: { left: 8, right: 64, top: 8, bottom: 4, containLabel: true },
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      // valueFormatter 是 echarts 5.3+ 的写法，比给整个 tooltip 写 formatter 字符串好维护
      valueFormatter: (v) => formatPrice(v)
    },
    xAxis: {
      type: 'value',
      splitLine: { lineStyle: { color: PALETTE.line, type: 'dashed' } },
      axisLabel: { color: PALETTE.mute, fontSize: 11 }
    },
    yAxis: {
      type: 'category',
      data: names,
      axisTick: { show: false },
      axisLine: { show: false },
      axisLabel: { color: PALETTE.text, fontSize: 11.5 }
    },
    series: [
      {
        type: 'bar',
        data: values,
        barMaxWidth: 16,
        itemStyle: {
          borderRadius: [0, 4, 4, 0],
          color: horizontalGradient(PALETTE.cyan, PALETTE.brand)
        },
        // 直接标数值，省掉「必须悬浮才知道多少」的交互成本
        label: {
          show: true,
          position: 'right',
          color: PALETTE.mute,
          fontSize: 11,
          formatter: ({ value }) => `¥${Number(value).toFixed(0)}`
        }
      }
    ]
  }
}

/* ==========================================================================
 * 图 5：各类目新增技能趋势 —— 多系列折线图
 *
 * 回答的问题：供给在往哪些品类倾斜（哪个类目在持续上新，哪个只是某天冒了一下）。
 * 为什么用多条折线而不是堆叠柱：堆叠柱只能看「总量」，看不出单个类目的走势；
 * 而「趋势」正是这张图要回答的，所以用折线。只取新增量前 5 的类目，
 * 再多列表就变成一团乱线，「其它类目」对决策没有价值。
 * ========================================================================== */
export function buildSkillTrendOption({ dates = [], series = [] } = {}) {
  return {
    color: [PALETTE.brand, PALETTE.ok, PALETTE.warn, PALETTE.purple, PALETTE.cyan],
    grid: { left: 8, right: 16, top: 44, bottom: 4, containLabel: true },
    tooltip: { trigger: 'axis' },
    legend: {
      // type: 'scroll' —— 类目名较长时 5 条图例一行放不下，用滚动图例避免换行挤压绘图区
      type: 'scroll',
      top: 0,
      left: 0,
      icon: 'roundRect',
      itemWidth: 10,
      itemHeight: 10,
      textStyle: { color: PALETTE.text, fontSize: 12 }
    },
    xAxis: { type: 'category', data: dates, boundaryGap: false, ...axisCommon },
    yAxis: { ...valueAxis },
    series: series.map((s) => ({
      name: s.name,
      type: 'line',
      data: s.data,
      smooth: true,
      symbol: 'circle',
      symbolSize: 5,
      connectNulls: false,
      lineStyle: { width: 2 }
    }))
  }
}
