/**
 * 图表配置冒烟校验：用 echarts 的 SSR 能力把看板的 5 个 option 真实渲染成 SVG。
 *
 * 用法：在 front-end 目录执行 
pm run smoke:charts。
 *
 * 为什么需要它：`npm run build` 只能证明「语法和导入没问题」，
 * 而 ECharts 的 option 写错（比如 yAxisIndex 越界、series 缺 type、formatter 返回非字符串）
 * 构建阶段完全不报错，运行时却会让图表整块空白 —— 这类问题只能靠真正 setOption 一次才发现。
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

console.log(failed === 0 ? '\n全部通过 ✓' : `\n${failed} 项失败 ✗`)
process.exit(failed === 0 ? 0 : 1)
