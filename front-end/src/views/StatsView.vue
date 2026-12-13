<template>
  <div class="stack">
    <!-- ==================== 工具条 ==================== -->
    <section class="card">
      <div class="card__head">
        <div>
          <h2 class="card__title">平台运营数据</h2>
          <p class="card__desc">
            数据来自日维度统计汇总表 <code>t_stat_daily</code>：XXL-JOB 每天凌晨 1 点采集
            用户 / 订单 / 技能三个域后汇总写入。区间含今天，今天的数据需要手动补采一次。
          </p>
        </div>
        <div class="row no-print">
          <select v-model.number="rangeDays" class="select input--inline" :disabled="loading">
            <option :value="7">近 7 天</option>
            <option :value="30">近 30 天</option>
            <option :value="90">近 90 天</option>
          </select>
          <button class="btn btn--ghost" :disabled="loading" @click="loadAll">
            {{ loading ? '加载中…' : '刷新' }}
          </button>
          <button
            v-if="canManage"
            class="btn btn--ghost"
            :disabled="collecting || loading || exporting"
            @click="doCollect"
          >
            {{ collecting ? '采集中…' : '补采所选区间' }}
          </button>
          <button class="btn" :disabled="loading || exporting" @click="exportPdf">
            {{ exporting ? '生成中…' : '导出 PDF' }}
          </button>
        </div>
      </div>

      <div class="row">
        <span v-if="overview?.statDate" class="tag tag--info">数据截止 {{ overview.statDate }}</span>
        <span class="tag tag--muted">{{ rangeLabel }}</span>
        <span v-if="collectedHint" class="tag tag--ok">{{ collectedHint }}</span>
      </div>

      <!-- 导出说明：只在屏幕上显示 -->
      <p class="field__hint no-print">
        导出会先打开一份独立的 A4 报表（封面抬头、指标表、图表、日明细），
        在打印窗口里选择「另存为 PDF」即可保存；它不是在当前页面上截图，
        文字是矢量文字、图表按纸宽重新排版。
      </p>

      <div v-if="missingSources.length" class="alert alert--warn" style="margin-top: 12px">
        以下来源<strong>最近一次采集失败</strong>，对应指标不可信：{{
          missingSources.map(sourceLabel).join('、')
        }}。后端在采集失败时只把 <code>collect_status</code> 标成 2 并记录原因，
        <strong>不会写 0 冒充数据</strong>，所以这里看到的是「缺失」而不是假的下跌。
        <template v-if="canManage">可点右上角「补采所选区间」重跑。</template>
      </div>

      <div v-if="!loading && !overview?.statDate" class="alert alert--info" style="margin-top: 12px">
        还没有任何统计数据。等 XXL-JOB 凌晨采集一次，或点「补采所选区间」立即补齐。
      </div>

      <div v-if="failedDates.length" class="alert alert--warn" style="margin-top: 12px">
        区间内以下日期存在采集失败，曲线上已按<strong>断点</strong>处理（不补 0）：
        {{ failedDates.slice(0, 12).join('、') }}{{ failedDates.length > 12 ? ' 等' : '' }}
      </div>

      <div
        v-if="overview?.statDate && coverage.collected < coverage.total"
        class="alert alert--info"
        style="margin-top: 12px"
      >
        所选区间共 {{ coverage.total }} 天，其中仅 <strong>{{ coverage.collected }}</strong> 天有采集数据。
        没采集的日期不会出现在曲线上（不补 0），所以图表可能看起来很空 —— 这是
        <strong>缺数据</strong>，不是业务量真的为 0。
        <template v-if="canManage">点右上角「补采所选区间」可一次性补齐。</template>
      </div>
    </section>

    <!-- ==================== 指标卡 ==================== -->
    <div class="grid grid--3">
      <section v-for="m in metrics" :key="m.key" class="card metric">
        <span class="metric__label">{{ m.label }}</span>
        <span class="metric__value">{{ m.value }}</span>
        <span class="metric__sub">{{ m.sub }}</span>
      </section>
    </div>

    <!-- ==================== 图 1：组合图（柱 + 折线，双 Y 轴） ==================== -->
    <section class="card">
      <div class="card__head">
        <div>
          <h2 class="card__title">订单量与成交额</h2>
          <p class="card__desc">
            柱 = 当日新建订单数；折线 = 当日成交额（按买家<strong>确认完成</strong>归集，
            与卖家收益口径一致）
          </p>
        </div>
      </div>
      <EChart v-if="hasOrderData" :option="orderOption" height="330px" />
      <div v-else class="empty">{{ emptyHint(orderRows, '订单') }}</div>
    </section>

    <!-- ==================== 图 2：平滑面积图 ==================== -->
    <section class="card">
      <div class="card__head">
        <div>
          <h2 class="card__title">每日新增用户</h2>
          <p class="card__desc">按注册时间统计；服务商的新增量见上方指标卡</p>
        </div>
      </div>
      <EChart v-if="hasUserData" :option="userOption" height="260px" />
      <div v-else class="empty">{{ emptyHint(userRows, '新增用户') }}</div>
    </section>

    <!-- ==================== 图 3 + 图 4：并排 ==================== -->
    <div class="grid grid--2">
      <section class="card">
        <div class="card__head">
          <div>
            <h2 class="card__title">技能上架构成</h2>
            <p class="card__desc">在架口径 = 技能审核通过且所属类目启用</p>
          </div>
        </div>
        <EChart v-if="hasSkillPie" :option="skillPieOption" height="300px" />
        <div v-else class="empty">还没有已发布的技能</div>
      </section>

      <section class="card">
        <div class="card__head">
          <div>
            <h2 class="card__title">类目成交额排行</h2>
            <p class="card__desc">
              区间内按类目汇总的成交额前 8 名。只统计<strong>下单时带类目快照</strong>且
              <strong>买家已确认完成</strong>的子单
            </p>
          </div>
        </div>
        <EChart v-if="categoryRank.length" :option="categoryBarOption" height="300px" />
        <div v-else class="empty">
          {{
            categoryEmptyHint(
              orderRows,
              '订单明细缺少类目快照（早期订单没有 category_id 字段），或区间内没有买家已确认完成的子单'
            )
          }}
        </div>
      </section>
    </div>

    <!-- ==================== 图 5：多类目折线 ==================== -->
    <section class="card">
      <div class="card__head">
        <div>
          <h2 class="card__title">各类目新增技能趋势</h2>
          <p class="card__desc">取区间内新增量前 5 的类目，看供给往哪些品类倾斜</p>
        </div>
      </div>
      <EChart v-if="skillTrend.series.length" :option="skillTrendOption" height="300px" />
      <div v-else class="empty">
        {{ categoryEmptyHint(skillRows, '这些日期内没有新建技能（技能本身带类目）') }}
      </div>
    </section>

    <!-- 导出用的独立报表，teleport 到 body，屏幕上是 A4 预览，打印时只留它 -->
    <StatReport
      v-if="reporting"
      :range-label="rangeLabel"
      :stat-date="overview?.statDate || ''"
      :generated-at="generatedAt"
      :metrics="metrics"
      :table-rows="reportTable"
      :order-option="orderOption"
      :user-option="userOption"
      :skill-pie-option="skillPieOption"
      :category-bar-option="categoryBarOption"
      :skill-trend-option="skillTrendOption"
      :has-order-data="hasOrderData"
      :has-user-data="hasUserData"
      :has-skill-pie="hasSkillPie"
      :category-rank="categoryRank"
      :skill-trend="skillTrend"
      @close="finishPrint"
    />
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import EChart from '../components/EChart.vue'
import StatReport from '../components/StatReport.vue'
import { resizeAllCharts } from '../utils/chartRegistry'
import { getStatOverview, getStatTrend, collectStat } from '../api/stat'
import { listEnabledCategories } from '../api/category'
import { useAuthStore } from '../store/auth'
import { PERM } from '../utils/constants'
import { formatPrice } from '../utils/format'
import { toast, toastError } from '../utils/toast'
import {
  buildOrderOption,
  buildUserOption,
  buildSkillPieOption,
  buildCategoryBarOption,
  buildSkillTrendOption
} from '../utils/statCharts'

const auth = useAuthStore()
const canManage = computed(() => auth.has(PERM.STAT_MANAGE))

/* ==================================================================
 * 状态
 * ================================================================== */
const loading = ref(false)
const collecting = ref(false)
const collectedHint = ref('')
const rangeDays = ref(30)
/** 导出 PDF 期间为 true：禁用按钮，防止连点弹出多个打印窗口 */
const exporting = ref(false)
/** 是否展示独立的 A4 报表（导出预览 + 打印内容） */
const reporting = ref(false)
/** 报表表头上的生成时间，只在点导出时取一次（不能放 computed，否则每帧都变） */
const generatedAt = ref('')

const overview = ref(null)
const orderRows = ref([]) // ORDER / ALL
const userRows = ref([]) // USER  / ALL
const skillRows = ref([]) // SKILL / ALL
const orderCatRows = ref([]) // ORDER / CATEGORY
const skillCatRows = ref([]) // SKILL / CATEGORY
const categoryMap = ref(new Map()) // category_id -> 类目名

/* ==================================================================
 * 日期工具
 * ==================================================================
 * 区间终点取「今天」。
 *
 * 曾经取的是「昨天」，理由是当天的数据要等次日凌晨那次采集才会有。
 * 但实测那样会带来一个很别扭的现象：刚下完单、刚点确认完成，看板上却看不到 ——
 * 因为这条数据落在今天，而图表根本没画今天。
 * 统计服务本身支持采当天（collect 接口允许到 today，任务参数也支持 today），
 * 所以把今天纳入区间；真的没采集时由上面的覆盖率提示来说明，
 * 比直接把今天从图上抹掉要好。
 */
function toDateStr(d) {
  const y = d.getFullYear()
  const m = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return `${y}-${m}-${day}`
}

function buildRange(days) {
  const end = new Date()
  const begin = new Date(end)
  begin.setDate(end.getDate() - (days - 1))
  return { begin: toDateStr(begin), end: toDateStr(end) }
}

/** 生成连续完整日期轴：后端只返回有数据的日期，没采集的那天不会出现在结果里 */
function buildAxis(begin, end) {
  const list = []
  const cur = new Date(begin.replace(/-/g, '/'))
  const stop = new Date(end.replace(/-/g, '/'))
  while (cur <= stop) {
    list.push(toDateStr(cur))
    cur.setDate(cur.getDate() + 1)
  }
  return list
}

const range = computed(() => buildRange(rangeDays.value))
const dateAxis = computed(() => buildAxis(range.value.begin, range.value.end))
const rangeLabel = computed(() => `${range.value.begin} ~ ${range.value.end}`)

/**
 * 把后端返回的稀疏行对齐到完整日期轴。
 *
 * 关键决策：缺失的日期填 null 而不是 0。
 * 「那天没采集」和「那天真的是 0」在业务上是两件事 —— 填 0 会画出一条假的业务断崖，
 * 看板上每个 0 都必须是真 0。ECharts 对 null 默认断线，正好是想要的表达。
 *
 * collectStatus === 2 表示该来源当天采集失败，数值可能是上一次成功时的残留，
 * 同样按缺失处理。
 */
function alignSeries(rows, dates, pick) {
  const map = new Map((rows || []).map((r) => [r.statDate, r]))
  return dates.map((d) => {
    const row = map.get(d)
    if (!row || row.collectStatus === 2) return null
    return pick(row)
  })
}

/** 区间内存在采集失败的日期（顶部提示用） */
const failedDates = computed(() => {
  const all = [...orderRows.value, ...userRows.value, ...orderCatRows.value, ...skillCatRows.value]
  const bad = new Set(all.filter((r) => r.collectStatus === 2).map((r) => r.statDate))
  return [...bad].sort()
})

/**
 * 区间采集覆盖率：「所选区间里有多少天是真的有汇总行」。
 *
 * 【为什么需要它】
 *   统计表按天累积。如果某天没跑采集任务，那天在库里就是「没有行」，
 *   前端拿到 null 后曲线上就是断点 —— 页面上看起来和「那天是 0」几乎一样。
 *   没有覆盖率提示时，用户只会看到「图表是空的」，然后怀疑系统坏了。
 *   实际最常见的原因就是「这段区间还没采集」，提示一句就能省掉一整轮排查。
 *
 *   这里取各来源的并集：只要某个来源当天有数据，就算「这天采过」。
 */
const coverage = computed(() => {
  const total = dateAxis.value.length
  const dates = new Set()
  const all = [...orderRows.value, ...userRows.value, ...orderCatRows.value, ...skillCatRows.value]
  all.forEach((r) => {
    if (r.collectStatus !== 2) dates.add(r.statDate)
  })
  return { total, collected: dates.size }
})

/** 区间内该来源采集成功的天数。用 ALL 维度判断：ALL 行每次采集都会写 */
function collectedDays(allRows) {
  return new Set(
    (allRows || []).filter((r) => r.collectStatus !== 2).map((r) => r.statDate)
  ).size
}

/**
 * ALL 维度图表的空状态文案：必须能区分「没采集」和「确实为 0」。
 *
 * 这两种情况在图上都是空白，但含义完全相反：
 *   没采集   -> 数据缺失，应该去补采；
 *   确实为 0 -> 业务事实，补采也还是 0。
 * 只写一句「没有数据」会把用户引向错误的方向。
 */
function emptyHint(allRows, label) {
  const total = dateAxis.value.length
  const collected = collectedDays(allRows)
  if (collected === 0) {
    return `所选 ${total} 天都没有采集到${label}数据，点右上角「补采所选区间」可补齐`
  }
  if (collected < total) {
    return `区间 ${total} 天中仅 ${collected} 天有采集数据；已采集的日期确实没有${label}`
  }
  return `区间 ${total} 天均已采集，确实没有${label}`
}

/**
 * CATEGORY 维度图表的空状态文案 —— 判断采集与否**不能用 CATEGORY 行本身**。
 *
 * 【这里踩过一个坑，必须写清楚】
 *   按类目的行只有在「明细真的带类目快照」时才会产生：后端 ORDER/CATEGORY 的 SQL 里
 *   就是 WHERE category_id IS NOT NULL，SKILL/CATEGORY 也是按 category_id 分组的。
 *   所以 CATEGORY 行数为 0 有两种完全不同的原因：
 *     1) 这段区间压根没采集            -> 该去补采；
 *     2) 采集了，但明细里没有类目快照  -> 补采一百次也还是 0。
 *   如果统一用「没采集，去补采」的文案，用户会反复点补采、反复看到空图，
 *   最后以为系统坏了。所以这里改成看**同一来源的 ALL 维度**（它每次都会写），
 *   再明确告诉用户数据侧缺的是什么。
 */
function categoryEmptyHint(allRows, dataReason) {
  const total = dateAxis.value.length
  const collected = collectedDays(allRows)
  if (collected === 0) {
    return `所选 ${total} 天都没有采集到数据，点右上角「补采所选区间」可补齐`
  }
  return `已采集 ${collected}/${total} 天，但区间内没有可统计的记录：${dataReason}`
}

/* ==================================================================
 * 数据加载
 * ================================================================== */
const SOURCE_LABEL = { USER: '用户', ORDER: '订单', SKILL: '技能' }
function sourceLabel(code) {
  return SOURCE_LABEL[code] || code
}

const missingSources = computed(() => overview.value?.missingSources || [])

async function loadAll() {
  loading.value = true
  const { begin, end } = range.value

  /*
   * 用 allSettled 而不是 all：七个请求里任何一个失败（比如某个服务正好在重启），
   * 其余图表仍然要能渲染，而不是整页白屏。
   *
   * 为什么要多取一个 SKILL/ALL：按类目的图（类目排行、类目技能趋势）在「没采集」和
   * 「采集了但明细缺类目快照」两种情况下都是空的，必须靠同来源的 ALL 维度来区分。
   */
  const settled = await Promise.allSettled([
    getStatOverview(),
    getStatTrend({ source: 'ORDER', dimType: 'ALL', begin, end }),
    getStatTrend({ source: 'USER', dimType: 'ALL', begin, end }),
    getStatTrend({ source: 'SKILL', dimType: 'ALL', begin, end }),
    getStatTrend({ source: 'ORDER', dimType: 'CATEGORY', begin, end }),
    getStatTrend({ source: 'SKILL', dimType: 'CATEGORY', begin, end }),
    listEnabledCategories()
  ])

  const [ov, orderAll, userAll, skillAll, orderCat, skillCat, cats] = settled
  const errors = []

  if (ov.status === 'fulfilled') overview.value = ov.value
  else errors.push(ov.reason)
  if (orderAll.status === 'fulfilled') orderRows.value = orderAll.value || []
  else errors.push(orderAll.reason)
  if (userAll.status === 'fulfilled') userRows.value = userAll.value || []
  else errors.push(userAll.reason)
  if (skillAll.status === 'fulfilled') skillRows.value = skillAll.value || []
  else errors.push(skillAll.reason)
  if (orderCat.status === 'fulfilled') orderCatRows.value = orderCat.value || []
  else errors.push(orderCat.reason)
  if (skillCat.status === 'fulfilled') skillCatRows.value = skillCat.value || []
  else errors.push(skillCat.reason)
  if (cats.status === 'fulfilled') {
    const map = new Map()
    ;(cats.value || []).forEach((c) => map.set(c.id, c.categoryName))
    categoryMap.value = map
  }

  loading.value = false

  if (errors.length) {
    toastError(errors[0], '部分统计接口加载失败')
  }
}

function categoryName(id) {
  // 已禁用的类目不会出现在 /service/category/list 里，用 id 兜底而不是显示空白
  return categoryMap.value.get(id) || `类目 #${id}`
}

/* ==================================================================
 * 指标卡
 * ================================================================== */
function num(v) {
  if (v === null || v === undefined || v === '') return '-'
  const n = Number(v)
  return Number.isNaN(n) ? '-' : n.toLocaleString('zh-CN')
}

const metrics = computed(() => {
  const o = overview.value || {}
  return [
    {
      key: 'user',
      label: '累计用户',
      value: num(o.totalUserCount),
      sub: `当日新增 ${num(o.newUserCount)}`
    },
    {
      key: 'provider',
      label: '累计服务商',
      value: num(o.totalProviderCount),
      sub: `当日新增 ${num(o.newProviderCount)}`
    },
    {
      key: 'skill',
      label: '技能（在架 / 总数）',
      value: `${num(o.onSaleSkillCount)} / ${num(o.totalSkillCount)}`,
      sub: `当日新增 ${num(o.newSkillCount)}`
    },
    {
      key: 'order',
      label: '累计订单',
      value: num(o.totalOrderCount),
      sub: `当日新建 ${num(o.orderCount)}`
    },
    {
      key: 'gmv',
      label: '累计成交额',
      value: formatPrice(o.totalGmv),
      sub: `当日 ${formatPrice(o.gmv)}`
    }
  ]
})

/* ==================================================================
 * 五张图的 option（构造逻辑在 utils/statCharts.js，这里是取数与聚合）
 * ================================================================== */
const orderSeries = computed(() => ({
  dates: dateAxis.value,
  count: alignSeries(orderRows.value, dateAxis.value, (r) => Number(r.count || 0)),
  amount: alignSeries(orderRows.value, dateAxis.value, (r) => Number(r.amount || 0))
}))

const hasOrderData = computed(() => orderSeries.value.count.some((v) => v !== null && v > 0))
const orderOption = computed(() => buildOrderOption(orderSeries.value))

const userSeries = computed(() =>
  alignSeries(userRows.value, dateAxis.value, (r) => Number(r.count || 0))
)
const hasUserData = computed(() => userSeries.value.some((v) => v !== null && v > 0))
const userOption = computed(() => buildUserOption({ dates: dateAxis.value, values: userSeries.value }))

const skillPie = computed(() => {
  const total = Number(overview.value?.totalSkillCount || 0)
  const onSale = Number(overview.value?.onSaleSkillCount || 0)
  return { total, onSale, offSale: Math.max(total - onSale, 0) }
})
const hasSkillPie = computed(() => skillPie.value.total > 0)
const skillPieOption = computed(() => buildSkillPieOption(skillPie.value))

/** 类目成交额排行：把区间内每天每个类目的金额累加，取前 8 */
const categoryRank = computed(() => {
  const sum = new Map()
  orderCatRows.value.forEach((r) => {
    if (r.collectStatus === 2) return
    sum.set(r.dimId, (sum.get(r.dimId) || 0) + Number(r.amount || 0))
  })
  return [...sum.entries()]
    .map(([dimId, value]) => ({ dimId, name: categoryName(dimId), value: Number(value.toFixed(2)) }))
    .filter((row) => row.value > 0)
    .sort((a, b) => b.value - a.value)
    .slice(0, 8)
})
const categoryBarOption = computed(() => buildCategoryBarOption({ rows: categoryRank.value }))

/** 各类目新增技能：按区间内累计新增量取前 5 个类目 */
const skillTrend = computed(() => {
  const total = new Map()
  skillCatRows.value.forEach((r) => {
    if (r.collectStatus === 2) return
    total.set(r.dimId, (total.get(r.dimId) || 0) + Number(r.count || 0))
  })

  const topIds = [...total.entries()]
    .filter(([, v]) => v > 0)
    .sort((a, b) => b[1] - a[1])
    .slice(0, 5)
    .map(([id]) => id)

  return {
    dates: dateAxis.value,
    series: topIds.map((id) => ({
      dimId: id,
      name: categoryName(id),
      data: alignSeries(
        skillCatRows.value.filter((r) => r.dimId === id),
        dateAxis.value,
        (r) => Number(r.count || 0)
      )
    }))
  }
})
const skillTrendOption = computed(() => buildSkillTrendOption(skillTrend.value))

/** 日明细表：给导出的 PDF 报表用，缺失日期保留「—」 */
const reportTable = computed(() => {
  const skillNew = alignSeries(skillRows.value, dateAxis.value, (r) => Number(r.count || 0))
  return dateAxis.value.map((d, i) => ({
    date: d,
    users: userSeries.value[i],
    orders: orderSeries.value.count[i],
    amount: orderSeries.value.amount[i],
    skills: skillNew[i]
  }))
})

/* ==================================================================
 * 手动补采
 * ================================================================== */
async function doCollect() {
  const { begin, end } = range.value
  collecting.value = true
  collectedHint.value = ''
  try {
    const results = await collectStat({ begin, end })
    const list = results || []
    const okDays = list.filter((r) => r.success).length
    const totalRows = list.reduce((s, r) => s + (r.rowCount || 0), 0)
    collectedHint.value = `补采 ${list.length} 天 / 成功 ${okDays} 天 / ${totalRows} 行`
    if (okDays === list.length) {
      toast.success(`补采完成：${list.length} 天，共写入 ${totalRows} 行`)
    } else {
      toast.warn(`有 ${list.length - okDays} 天部分来源失败，详见后端日志`)
    }
    await loadAll()
  } catch (e) {
    toastError(e, '补采失败')
  } finally {
    collecting.value = false
  }
}

onMounted(loadAll)

/* ==================================================================
 * 导出 PDF
 * ==================================================================
 * 不再「把当前页面直接打印」，而是渲染一份独立的 A4 报表（StatReport.vue）：
 *   1. 报表有固定模板：抬头 → 核心指标表 → 图表 → 日明细表 → 脚注；
 *   2. 报表结构是真实 DOM，打印出来是矢量文字与排版，不是页面截图；
 *   3. 屏幕上先作为 A4 预览展示，用户确认后在打印窗口选「另存为 PDF」。
 *
 * 顺序上必须：先把报表挂出来 → 等布局稳定 → resizeAllCharts() → 再 print()，
 * 否则 ECharts 会按 0 宽画布初始化，纸上就是空白。
 */
const PRINT_CLASS_HOLD_MS = 30_000
let printFinished = false

function nextFrame() {
  return new Promise((resolve) => requestAnimationFrame(() => resolve()))
}

/** 收尾：撤掉打印样式、卸载报表、把图表恢复到屏幕尺寸 */
function finishPrint() {
  if (printFinished) return
  printFinished = true
  window.removeEventListener('afterprint', finishPrint)
  document.body.classList.remove('reporting')
  reporting.value = false
  exporting.value = false
  nextFrame().then(() => resizeAllCharts())
}

async function exportPdf() {
  if (exporting.value || loading.value) return
  exporting.value = true
  printFinished = false
  generatedAt.value = new Date().toLocaleString('zh-CN', { hour12: false })
  window.addEventListener('afterprint', finishPrint)

  document.body.classList.add('reporting')
  reporting.value = true

  try {
    // 等两帧让 Teleport 内容与 ECharts 容器完成布局，再多等一帧给 ResizeObserver
    await nextFrame()
    await nextFrame()
    resizeAllCharts()
    await nextFrame()
    window.print()
  } catch (e) {
    toastError(e, '导出失败，请改用 Ctrl+P')
    finishPrint()
    return
  }

  // 个别浏览器/弹窗被拦截时 afterprint 可能不派发，用较长兜底恢复页面
  setTimeout(finishPrint, PRINT_CLASS_HOLD_MS)
}

onBeforeUnmount(() => {
  // 路由切走时若还挂着报表样式，会污染下一次进入的页面
  document.body.classList.remove('reporting')
})

/**
 * 区间切换后重新取数。
 * 用 watch 而不是给 select 挂 @change：以后若再加「自定义起止日期」，
 * 只要写的是同一个 rangeDays，这里就会自动跟着刷新，不会漏。
 */
watch(rangeDays, () => {
  collectedHint.value = ''
  loadAll()
})
</script>

<style scoped>
.metric {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 16px 18px;
}

.metric__label {
  color: var(--ink-mute);
  font-size: 12.5px;
}

.metric__value {
  font-size: 26px;
  font-weight: 700;
  letter-spacing: -0.5px;
  color: var(--ink);
  line-height: 1.25;
}

.metric__sub {
  color: var(--ink-soft);
  font-size: 12px;
}
</style>
