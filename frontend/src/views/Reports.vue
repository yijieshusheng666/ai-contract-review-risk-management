<template>
  <div class="stack print-report">
    <Teleport to="#page-actions">
      <div class="switcher segment">
        <button
          v-for="[v, label] in [
            ['month', '近30天'],
            ['quarter', '本季度']
          ]"
          :key="v"
          :class="{ on: mode === v }"
          @click="mode = v"
        >
          {{ label }}
        </button>
        <select
          v-model.number="year"
          aria-label="选择年度"
          :class="{ on: mode === 'year' }"
          @click="mode = 'year'"
          @change="mode = 'year'"
        >
          <option v-for="n in 10" :key="n" :value="currentYear - n + 1">{{ currentYear - n + 1 }}年度</option>
        </select>
      </div>
      <button class="btn" :disabled="busy || !!error" @click="print">
        <span class="icon" v-html="ICONS.download"></span>导出报告 PDF
      </button>
    </Teleport>
    <div v-if="error" class="error-box">{{ error }} <button class="text-btn" @click="load">重试</button></div>
    <div v-else-if="busy" class="empty">正在汇总签署合同…</div>
    <template v-else>
      <h1 class="print-title">合同与风险统计报表　{{ range.from }} 至 {{ range.to }}</h1>
      <div class="metrics">
        <div class="metric">
          {{ mode === 'year' ? '年度' : mode === 'quarter' ? '本季度' : '近30天' }}合同总额
          <b :title="yuan(data.totalAmount)">{{ money(data.totalAmount) }}</b>
          <span>{{ mode === 'year' ? '同比' : '环比' }} {{ change }} · {{ data.totalContracts }} 份合同</span>
        </div>
        <div class="metric" title="首次预审开始至最近一次进入审批，含退回修改时间">
          平均审查耗时 <b>{{ duration(data.reviewHours) }}</b
          ><span>{{ data.reviewHours == null ? '暂无完整审查记录' : '预审至提交审批' }}</span>
        </div>
        <div class="metric" title="已签合同中曾检出高风险且签署时风险已降级的占比">
          高风险化解率 <b>{{ pct(data.highResolved, data.highDetected) }}</b
          ><span>累计预警 {{ data.highDetected }} 份</span>
        </div>
        <div class="metric" title="已到期且未作废的节点中，按期完成的比例">
          按期履约率 <b>{{ pct(data.onTimeNodes, data.dueNodes) }}</b
          ><span>共 {{ data.dueNodes }} 个到期节点</span>
        </div>
      </div>
      <div class="split-grid">
        <div class="sheet padded">
          <div class="inline graph-title">
            <h2>月度合同签署金额趋势</h2>
            <span class="legend"
              ><i></i>{{ mode === 'year' ? year : '本期' }}<i></i
              >{{ mode === 'year' ? year - 1 : '上期' }}</span
            >
          </div>
          <div class="plot">
            <div class="scale">
              <span v-for="n in 5" :key="n">{{ unit((ceiling * (5 - n)) / 4) }}</span>
            </div>
            <div class="bars">
              <div v-for="(bar, i) in bars" :key="bar.month" class="pair">
                <button
                  v-for="(b, k) in [bar, priorBars[i]]"
                  :key="k"
                  :disabled="!b || !b.count || !canRead"
                  :style="{ height: ((b?.amount || 0) / ceiling) * 100 + '%' }"
                  @click="monthLink(b, k)"
                  :aria-label="tip(b)"
                  :title="tip(b)"
                ></button>
                <span>{{ Number(bar.month.slice(-2)) }}月</span>
              </div>
            </div>
          </div>
        </div>
        <div class="sheet padded">
          <h2>风险等级分布</h2>
          <button
            v-for="r in risks"
            :key="r.value"
            class="risk-line"
            :class="r.value"
            :disabled="!canRead"
            @click="drill({ riskLevel: r.value })"
          >
            <span
              >{{ r.value === 'NONE' ? '未评级或无风险' : r.label + '风险' }}　{{
                pct(r.count, data.totalContracts)
              }}</span
            >
            <span>{{ r.count }} 份</span>
            <div><i :style="{ width: (100 * r.count) / (data.totalContracts || 1) + '%' }"></i></div>
          </button>
        </div>
      </div>
      <div class="sheet padded">
        <h2>各部门合同与审查效率</h2>
        <div class="table-wrap">
          <table class="data-table">
            <thead>
              <tr>
                <th>部门</th>
                <th class="num">合同数量</th>
                <th class="num">涉及金额</th>
                <th class="num">高风险占比</th>
                <th class="num">平均审查时长</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="d in data.departments" :key="d.name">
                <td>{{ d.name }}</td>
                <td class="num">{{ d.count }}</td>
                <td class="num">{{ yuan(d.amount) }}</td>
                <td class="num">{{ pct(d.highCount, d.count) }}</td>
                <td class="num">{{ duration(d.reviewHours) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <div v-if="!data.departments?.length" class="empty">所选期间暂无签署合同</div>
      </div>
      <div class="grid-2">
        <div v-for="item in breakdown" :key="item.name" class="sheet padded">
          <h2>{{ item.name }}</h2>
          <div class="table-wrap">
            <table class="data-table">
              <thead>
                <tr>
                  <th>{{ item.label }}</th>
                  <th class="num">合同数</th>
                  <th class="num">签署金额</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="r in item.rows" :key="r.type || r.partyId">
                  <td>
                    <button
                      class="text-btn"
                      :disabled="!canRead"
                      @click="drill({ [item.field]: r[item.field] })"
                    >
                      {{ r.partyName || labelOf(CONTRACT_TYPES, r.type) }}
                    </button>
                  </td>
                  <td class="num">{{ r.count }}</td>
                  <td class="num">{{ yuan(r.amount) }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      </div>
      <div class="muted">
        {{ range.from }} 至 {{ range.to }} 签署 · 履约异常 {{ data.abnormalContracts }} 份 ·
        高风险化解率按曾检出高风险的合同中签署时已降级的比例计算。
      </div>
    </template>
  </div>
</template>
<script setup>
import { ref, computed, watch } from 'vue'
import { useRouter } from 'vue-router'
import { api } from '../api'
import { hasPerm } from '../session'
import { ICONS } from '../icons'
import { CONTRACT_TYPES, RISK_LEVELS, labelOf, localDay, yuan } from '../constants'

const router = useRouter()
const canRead = hasPerm('contract:read')
const today = new Date()
const currentYear = today.getFullYear()
const year = ref(currentYear)
const mode = ref('year')
const busy = ref(true)
const error = ref('')
const data = ref({})
const prior = ref({})
function period(prev) {
  const y = year.value - (prev ? 1 : 0)
  const m = Math.floor(today.getMonth() / 3) * 3 - (prev ? 3 : 0)
  const date = (offset) => new Date(currentYear, today.getMonth(), today.getDate() + offset)
  const [a, b] =
    mode.value === 'month'
      ? [date(prev ? -59 : -29), date(prev ? -30 : 0)]
      : mode.value === 'quarter'
        ? [new Date(currentYear, m, 1), new Date(currentYear, m + 3, 0)]
        : [new Date(y, 0, 1), new Date(y, 11, 31)]
  return { from: localDay(a), to: localDay(b) }
}
const range = computed(() => period(false))
const prevRange = computed(() => period(true))
const pct = (a, b) => (b ? Number(((100 * a) / b).toFixed(1)) + '%' : '—')
const duration = (hours) =>
  hours == null
    ? '—'
    : hours >= 24
      ? (hours / 24).toFixed(1) + ' 天'
      : hours >= 1
        ? hours.toFixed(1) + ' 小时'
        : hours < 1 / 60
          ? '< 1 分钟'
          : Math.round(hours * 60) + ' 分钟'
const change = computed(() =>
  !prior.value.totalAmount
    ? '—'
    : (data.value.totalAmount > prior.value.totalAmount ? '+' : '') +
      pct(data.value.totalAmount - prior.value.totalAmount, prior.value.totalAmount)
)
const money = (v) => (v >= 1e6 ? '¥' + (v / 1e6).toFixed(1) + 'M' : yuan(v))
const unit = (v) =>
  v >= 1e6 ? +(v / 1e6).toFixed(1) + 'M' : v >= 1e3 ? +(v / 1e3).toFixed(1) + 'K' : +v.toFixed(2)
const tip = (b) => (b ? b.month + ' · ' + yuan(b.amount) + ' · ' + b.count + ' 份' : '')
function months(d, r) {
  return (d.monthlySignAmount || []).filter(
    (x) => x.month >= r.from.slice(0, 7) && x.month <= r.to.slice(0, 7)
  )
}
const bars = computed(() => months(data.value, range.value))
const priorBars = computed(() => months(prior.value, prevRange.value))
const ceiling = computed(() => {
  const peak = Math.max(1, ...[...bars.value, ...priorBars.value].map((b) => b.amount))
  const step = Math.pow(10, Math.floor(Math.log10(peak / 4)))
  return Math.ceil(peak / (step * 4)) * step * 4
})
const risks = computed(() =>
  RISK_LEVELS.map((r) => ({
    ...r,
    count: data.value.riskLevelDistribution?.find((v) => v.riskLevel === r.value)?.count || 0
  })).filter((r) => r.value !== 'NONE' || r.count)
)
const breakdown = computed(() => [
  { name: '合同类型分布', label: '合同类型', field: 'type', rows: data.value.typeDistribution },
  { name: '相对方集中度 · 前十名', label: '相对方', field: 'partyName', rows: data.value.partyConcentration }
])
function drill(query) {
  if (canRead)
    router.push({
      path: '/contracts',
      query: { signDateFrom: range.value.from, signDateTo: range.value.to, ...query }
    })
}
function monthLink(b, k) {
  if (!b) return
  const r = k ? prevRange.value : range.value
  const [y, m] = b.month.split('-').map(Number)
  drill({
    signDateFrom: [r.from, b.month + '-01'].sort()[1],
    signDateTo: [r.to, localDay(new Date(y, m, 0))].sort()[0]
  })
}
let seq = 0
async function load() {
  const token = ++seq
  busy.value = true
  error.value = ''
  try {
    const rows = await Promise.all(
      [range.value, prevRange.value].map((r) => api.reports.summary(undefined, r))
    )
    if (seq === token) [data.value, prior.value] = rows
  } catch (e) {
    if (seq === token) error.value = e.message
  } finally {
    if (seq === token) busy.value = false
  }
}
function print() {
  window.print()
}
watch([mode, year], load, { immediate: true })
</script>
<style scoped>
.print-title {
  display: none;
}
h2 {
  margin-bottom: 20px;
}
.graph-title {
  justify-content: space-between;
}
.graph-title h2 {
  margin: 0;
}
.legend {
  display: flex;
  align-items: center;
  gap: 5px;
  font-size: 11px;
  color: #555;
}
.legend i {
  width: 11px;
  height: 11px;
  margin-left: 8px;
  border-radius: 3px;
  background: var(--ink);
}
.plot {
  display: flex;
  height: 110px;
  margin: 25px 0 24px;
  font-size: 11px;
  color: #62625e;
}
.scale {
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  margin: -9px 10px -8px 0;
}
.bars {
  flex: 1;
  display: flex;
  border-bottom: 1px solid var(--line);
  background: repeating-linear-gradient(to bottom, var(--line) 0 1px, transparent 1px 25%);
}
.pair {
  position: relative;
  flex: 1;
  display: flex;
  align-items: end;
  justify-content: center;
  gap: 2px;
}
.pair button {
  background: var(--ink);
  border: none;
  border-radius: 3px 3px 0 0;
  width: 29%;
  max-width: 24px;
  padding: 0;
}
.pair button:nth-child(2),
.legend i:last-child {
  background: #d5d5cf;
}
.pair span {
  position: absolute;
  top: calc(100% + 6px);
}
.risk-line {
  width: 100%;
  display: flex;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 5px;
  padding: 0;
  margin-top: 12px;
  font-size: 12.5px;
  border: none;
  background: none;
  --color: #999;
}
.risk-line div {
  width: 100%;
  background: #e8e8e5;
  height: 11px;
  border-radius: 7px;
  overflow: hidden;
}
.risk-line i {
  height: 100%;
  background: var(--color);
  display: block;
  border-radius: 7px;
}
.HIGH {
  --color: #ca7b77;
}
.MEDIUM {
  --color: #d9a276;
}
.LOW {
  --color: #80bc9c;
}
.data-table td {
  height: 35px;
}
@media (max-width: 600px) {
  .plot {
    font-size: 9px;
  }
  .pair span {
    white-space: nowrap;
  }
}
@media print {
  :global(.sidebar),
  :global(.topbar),
  :global(.toast-stack) {
    display: none !important;
  }
  :global(.app-shell),
  :global(.main),
  :global(.content) {
    height: auto;
    overflow: visible;
    display: block;
    padding: 0;
  }
  .print-title {
    display: block;
    font-size: 17px;
  }
  .print-report {
    print-color-adjust: exact;
  }
  .sheet,
  .metric {
    break-inside: avoid;
    box-shadow: none;
  }
}
</style>
