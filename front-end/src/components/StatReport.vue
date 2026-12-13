<template>
  <Teleport to="body">
    <div class="report-overlay">
      <div class="report-sheet">
        <button class="report-close no-print" type="button" @click="$emit('close')">关闭预览</button>

        <!-- 报表抬头 -->
        <header class="report-head">
          <p class="report-head__kicker">SKILL HELPER · 平台运营数据</p>
          <h1 class="report-head__title">平台运营数据报告</h1>
          <p class="report-head__meta">
            统计区间 {{ rangeLabel }}
            <span class="dot">·</span>
            数据截止 {{ statDate || '暂无采集数据' }}
            <span class="dot">·</span>
            生成时间 {{ generatedAt }}
          </p>
        </header>

        <!-- 01 核心指标 -->
        <section class="report-section">
          <h2 class="report-section__title"><span>01</span>核心指标</h2>
          <table class="report-table report-table--metrics">
            <thead>
              <tr>
                <th>指标</th>
                <th class="num">当前值</th>
                <th>补充说明</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="m in metrics" :key="m.label">
                <td>{{ m.label }}</td>
                <td class="num strong">{{ m.value }}</td>
                <td class="muted">{{ m.sub }}</td>
              </tr>
            </tbody>
          </table>
        </section>

        <!-- 02 订单量与成交额 -->
        <section class="report-section">
          <h2 class="report-section__title"><span>02</span>订单量与成交额</h2>
          <p class="report-section__desc">
            柱：当日新建订单数　线：当日成交额（按买家确认完成归集）
          </p>
          <EChart v-if="hasOrderData" :option="orderOption" height="210px" />
          <p v-else class="report-empty">区间内没有订单数据</p>
        </section>

        <!-- 03 每日新增用户 -->
        <section class="report-section">
          <h2 class="report-section__title"><span>03</span>每日新增用户</h2>
          <EChart v-if="hasUserData" :option="userOption" height="180px" />
          <p v-else class="report-empty">区间内没有新增用户</p>
        </section>

        <!-- 04 技能构成与类目排行 -->
        <section class="report-section">
          <h2 class="report-section__title"><span>04</span>技能构成与类目表现</h2>
          <div class="report-grid">
            <div class="report-grid__cell">
              <h3 class="report-subtitle">技能上架构成</h3>
              <EChart v-if="hasSkillPie" :option="skillPieOption" height="200px" />
              <p v-else class="report-empty">还没有已发布的技能</p>
            </div>
            <div class="report-grid__cell">
              <h3 class="report-subtitle">类目成交额排行</h3>
              <EChart v-if="categoryRank.length" :option="categoryBarOption" height="200px" />
              <p v-else class="report-empty">区间内没有带类目快照的成交</p>
            </div>
          </div>
        </section>

        <!-- 05 类目新增技能趋势 -->
        <section class="report-section">
          <h2 class="report-section__title"><span>05</span>类目新增技能趋势</h2>
          <p class="report-section__desc">取区间内新增量前 5 的类目</p>
          <EChart v-if="skillTrend.series.length" :option="skillTrendOption" height="200px" />
          <p v-else class="report-empty">区间内没有新建技能</p>
        </section>

        <!-- 06 明细数据 -->
        <section class="report-section">
          <h2 class="report-section__title"><span>06</span>日明细数据</h2>
          <table class="report-table report-table--daily">
            <thead>
              <tr>
                <th>日期</th>
                <th class="num">新增用户</th>
                <th class="num">新建订单</th>
                <th class="num">成交额（元）</th>
                <th class="num">新增技能</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="row in tableRows" :key="row.date">
                <td>{{ row.date }}</td>
                <td class="num">{{ fmtNum(row.users) }}</td>
                <td class="num">{{ fmtNum(row.orders) }}</td>
                <td class="num">{{ fmtMoney(row.amount) }}</td>
                <td class="num">{{ fmtNum(row.skills) }}</td>
              </tr>
            </tbody>
          </table>
        </section>

        <!-- 报表脚注 -->
        <footer class="report-foot">
          <p>
            数据口径：用户 / 订单 / 技能三个域按日汇总自 <code>t_stat_daily</code>；
            缺失日期以「—」表示，未采集不等于业务量为 0。
          </p>
          <p>本报表由 Skill Helper 后台自动生成，仅供内部运营分析使用。</p>
        </footer>
      </div>
    </div>
  </Teleport>
</template>

<script setup>
import EChart from './EChart.vue'
import { formatPrice } from '../utils/format'

defineProps({
  rangeLabel: { type: String, default: '' },
  statDate: { type: String, default: '' },
  generatedAt: { type: String, default: '' },
  metrics: { type: Array, default: () => [] },
  tableRows: { type: Array, default: () => [] },
  orderOption: { type: Object, default: null },
  userOption: { type: Object, default: null },
  skillPieOption: { type: Object, default: null },
  categoryBarOption: { type: Object, default: null },
  skillTrendOption: { type: Object, default: null },
  hasOrderData: { type: Boolean, default: false },
  hasUserData: { type: Boolean, default: false },
  hasSkillPie: { type: Boolean, default: false },
  categoryRank: { type: Array, default: () => [] },
  skillTrend: { type: Object, default: () => ({ series: [] }) }
})

defineEmits(['close'])

function fmtNum(v) {
  if (v === null || v === undefined) return '—'
  return Number(v).toLocaleString('zh-CN')
}

function fmtMoney(v) {
  if (v === null || v === undefined) return '—'
  return formatPrice(v)
}
</script>

<style scoped>
.report-overlay {
  position: fixed;
  inset: 0;
  z-index: 900;
  overflow: auto;
  padding: 24px;
  background: rgba(20, 23, 28, 0.55);
}

.report-sheet {
  position: relative;
  box-sizing: border-box;
  width: 210mm;
  min-height: 297mm;
  margin: 0 auto;
  padding: 16mm 14mm 14mm;
  background: #fff;
  color: #14171c;
  font-size: 12px;
  box-shadow: 0 18px 48px rgba(0, 0, 0, 0.28);
}

.report-close {
  position: absolute;
  top: 10mm;
  right: 12mm;
  padding: 6px 12px;
  font-size: 12px;
  color: #454d59;
  background: #fff;
  border: 1px solid #c9ced6;
  border-radius: 2px;
  cursor: pointer;
}

/* ---------- 抬头 ---------- */
.report-head {
  padding-bottom: 10px;
  border-bottom: 2px solid #14171c;
}

.report-head__kicker {
  margin: 0 0 6px;
  font-size: 10.5px;
  letter-spacing: 1.6px;
  color: #6b7280;
}

.report-head__title {
  margin: 0 0 8px;
  font-size: 24px;
  font-weight: 700;
  letter-spacing: -0.4px;
}

.report-head__meta {
  margin: 0;
  font-size: 11.5px;
  color: #454d59;
}

.dot {
  margin: 0 6px;
  color: #c9ced6;
}

/* ---------- 章节 ---------- */
.report-section {
  margin-top: 18px;
}

.report-section__title {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 0 0 8px;
  padding-bottom: 6px;
  font-size: 14px;
  font-weight: 600;
  border-bottom: 1px solid #dfe3e8;
}

.report-section__title span {
  font-family: ui-monospace, SFMono-Regular, Consolas, monospace;
  font-size: 11px;
  font-weight: 500;
  color: #8a919c;
}

.report-section__desc {
  margin: 0 0 6px;
  font-size: 11px;
  color: #6b7280;
}

.report-subtitle {
  margin: 0 0 4px;
  font-size: 12px;
  font-weight: 600;
  color: #454d59;
}

.report-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}

.report-empty {
  padding: 28px 0;
  text-align: center;
  color: #8a919c;
  border: 1px dashed #dfe3e8;
}

/* ---------- 表格 ---------- */
.report-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 11.5px;
}

.report-table th,
.report-table td {
  padding: 6px 8px;
  text-align: left;
  border: 1px solid #dfe3e8;
}

.report-table thead th {
  background: #f5f6f8;
  font-weight: 600;
  color: #454d59;
}

.report-table .num {
  text-align: right;
  font-variant-numeric: tabular-nums;
}

.report-table .strong {
  font-weight: 700;
}

.report-table .muted {
  color: #6b7280;
}

.report-table--metrics td:first-child {
  width: 34%;
  color: #454d59;
}

.report-table--daily tbody tr:nth-child(even) {
  background: #fafbfc;
}

/* ---------- 脚注 ---------- */
.report-foot {
  margin-top: 20px;
  padding-top: 8px;
  font-size: 10.5px;
  line-height: 1.7;
  color: #8a919c;
  border-top: 1px solid #dfe3e8;
}

.report-foot p {
  margin: 0;
}

@media print {
  .report-overlay {
    position: static;
    overflow: visible;
    padding: 0;
    background: #fff;
  }

  .report-sheet {
    width: auto;
    min-height: 0;
    margin: 0;
    padding: 0;
    box-shadow: none;
  }

  .report-section {
    break-inside: avoid;
    page-break-inside: avoid;
  }

  .report-grid {
    break-inside: avoid;
    page-break-inside: avoid;
  }

  .report-table thead {
    display: table-header-group;
  }

  .report-table tr {
    break-inside: avoid;
    page-break-inside: avoid;
  }
}
</style>
