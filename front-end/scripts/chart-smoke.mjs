/**
 * 图表配置冒烟校验：用 echarts 的 SSR 能力把看板的 5 个 option 真实渲染成 SVG。
 *
 * 用法：在 front-end 目录执行 npm run smoke:charts。
 *
 * 为什么需要它：`npm run build` 只能证明「语法和导入没问题」，
 * 而 ECharts 的 option 写错（比如 yAxisIndex 越界、series 缺 type、formatter 返回非字符串）
 * 构建阶段完全不报错，运行时却会让图表整块空白 —— 这类问题只能靠真正 setOption 一次才发现。
 *
 * 除了业务尺寸，还会按【A4 打印宽度】再渲染一遍：
 * 导出 PDF 时并排的两张图会变成单列、卡片变宽，如果某个 option 在窄/宽尺寸下会崩（比如
 * 类目标签太长撑破画布），只有按打印宽度实际渲染一次才能提前发现。
 */
import echarts from '../src/utils/echarts.js'
import { SVGRenderer } from 'echarts/renderers'
import {
  buildOrderOption,
  buildUserOption,
  buildSkillPieOption,
  buildCategoryBarOption,
  buildSkillTrendOption
} from '../src/utils/statCharts.js'
import {
  registerChart,
  unregisterChart,
  resizeAllCharts,
  chartCount
} from '../src/utils/chartRegistry.js'

// 业务里只注册了 Canvas 渲染器，SSR 需要 SVG，这里按需补一个（不影响线上包）
echarts.use([SVGRenderer])

let failed = 0

function render(name, option, width = 900, height = 340) {
  try {
    const chart = echarts.init(null, null, { renderer: 'svg', ssr: true, width, height })
    chart.setOption(option)
    const svg = chart.renderToSVGString()
    chart.dispose()
    const ok = typeof svg === 'string' && svg.includes('<svg') && svg.length > 800
    console.log(`${ok ? 'OK  ' : 'FAIL'}  ${name.padEnd(24)} svg=${svg.length}B`)
    if (!ok) failed++
  } catch (e) {
    failed++
    console.log(`FAIL  ${name.padEnd(24)} ${e.message}`)
  }
}

const dates = [
  '2026-11-18',
  '2026-11-19',
  '2026-11-20',
  '2026-11-21',
  '2026-11-22',
  '2026-11-23',
  '2026-11-24'
]

console.log('--- 正常数据 ---')
render(
  '组合图(订单/成交额)',
  buildOrderOption({ dates, count: [0, 1, 2, null, 1, 0, 3], amount: [0, 41, 82, null, 41, 0, 123] })
)
render('面积图(新增用户)', buildUserOption({ dates, values: [1, 0, 2, 2, null, 0, 1] }), 900, 280)
render('环形饼(技能构成)', buildSkillPieOption({ onSale: 7, offSale: 3 }), 520, 300)
render(
  '横向条形(类目排行)',
  buildCategoryBarOption({
    rows: [
      { name: 'UI 设计', value: 820 },
      { name: '前端开发', value: 540 },
      { name: '文案撰写', value: 210 }
    ]
  }),
  520,
  300
)
render(
  '多线(类目技能趋势)',
  buildSkillTrendOption({
    dates,
    series: [
      { name: 'UI 设计', data: [0, 1, 0, 0, 1, 0, 1] },
      { name: '前端开发', data: [1, 0, 1, 0, 0, 0, 2] }
    ]
  }),
  900,
  300
)

console.log('--- 边界：空数据 / 全 null / 单点 ---')
render('边界(空订单系列)', buildOrderOption({ dates, count: [], amount: [] }))
render('边界(用户全 null)', buildUserOption({ dates, values: dates.map(() => null) }))
render('边界(饼图 0/0)', buildSkillPieOption({ onSale: 0, offSale: 0 }), 520, 300)
render('边界(单类目排行)', buildCategoryBarOption({ rows: [{ name: '类目 #6', value: 82 }] }), 520, 300)
render('边界(无类目趋势)', buildSkillTrendOption({ dates, series: [] }))

/*
 * A4 竖版 210mm 减去左右各 12mm 页边距 = 186mm。
 * 浏览器打印按 96dpi 换算：186mm ≈ 703px。
 * 导出 PDF 后并排的卡片会变成单列，宽度就是这个值。
 */
console.log('--- 打印宽度（A4 竖版 186mm ≈ 703px）---')
const PRINT_W = 703
render(
  '打印·组合图',
  buildOrderOption({ dates, count: [0, 1, 2, null, 1, 0, 3], amount: [0, 41, 82, null, 41, 0, 123] }),
  PRINT_W,
  330
)
render('打印·面积图', buildUserOption({ dates, values: [1, 0, 2, 2, null, 0, 1] }), PRINT_W, 260)
render('打印·环形饼', buildSkillPieOption({ onSale: 7, offSale: 3 }), PRINT_W, 300)
render(
  '打印·类目排行',
  buildCategoryBarOption({
    rows: [
      { name: 'UI 设计', value: 820 },
      { name: '前端开发', value: 540 },
      { name: '文案撰写', value: 210 }
    ]
  }),
  PRINT_W,
  300
)
render(
  '打印·类目趋势',
  buildSkillTrendOption({
    dates,
    series: [
      { name: 'UI 设计', data: [0, 1, 0, 0, 1, 0, 1] },
      { name: '前端开发', data: [1, 0, 1, 0, 0, 0, 2] }
    ]
  }),
  PRINT_W,
  300
)

/*
 * 图表登记表：导出 PDF 前靠 resizeAllCharts() 把所有图表按打印宽度重绘。
 * 这里用两个假实例验证两件事：
 *   1) resize 会被逐个调用；
 *   2) 某个实例已销毁（resize 抛错）时不能中断后面的实例，而且要把它从表里剔除，
 *      否则下次导出还会再踩一次。
 */
console.log('--- 导出 PDF：图表登记表 ---')
{
  let resized = 0
  const alive = { resize: () => { resized++ } }
  const disposed = { resize: () => { throw new Error('Instance is disposed') } }
  registerChart(alive)
  registerChart(disposed)
  registerChart(null) // 传 null 不该污染登记表

  const before = chartCount()
  resizeAllCharts()
  const after = chartCount()
  unregisterChart(alive)
  const empty = chartCount()

  const ok = before === 2 && resized === 1 && after === 1 && empty === 0
  if (!ok) failed++
  console.log(
    `${ok ? 'OK  ' : 'FAIL'}  ${'登记表/失效剔除'.padEnd(24)} 登记=${before} resize=${resized} 剔除后=${after} 清空后=${empty}`
  )
}

console.log(failed === 0 ? '\n全部通过 ✓' : `\n${failed} 项失败 ✗`)
process.exit(failed === 0 ? 0 : 1)
