<template>
  <div>
    <div class="panel">
      <div class="panel-head">
        <span class="panel-title">统计报表</span>
        <div class="row">
          <select v-model.number="year" class="select select-sm" @change="load">
            <option v-for="y in years" :key="y" :value="y">{{ y }} 年</option>
          </select>
          <button class="btn btn-sm" @click="load">刷新</button>
        </div>
      </div>
      <div class="panel-body">
        <div v-if="errorMessage" class="error-box">{{ errorMessage }}</div>
        <div class="stat-row" style="margin-bottom: 0">
          <div class="stat-card">
            <div class="stat-label">签署合同数（{{ summary.year || year }} 年）</div>
            <div class="stat-value">{{ summary.totalContracts }}</div>
          </div>
          <div class="stat-card">
            <div class="stat-label">签署合同总金额（元）</div>
            <div class="stat-value">{{ formatAmount(summary.totalAmount) }}</div>
          </div>
          <div class="stat-card">
            <div class="stat-label">履约异常合同</div>
            <div class="stat-value">{{ summary.abnormalContracts }}</div>
          </div>
        </div>
      </div>
    </div>

    <div class="panel">
      <div class="panel-head">
        <span class="panel-title">月度签约金额趋势</span>
        <span class="muted">点击月份查看当月合同</span>
      </div>
      <div class="panel-body">
        <div v-if="!monthly.length" class="empty">暂无数据</div>
        <div v-else class="bar-list">
          <div v-for="item in monthly" :key="item.month" class="bar-row" @click="drillMonth(item.month)">
            <span>{{ item.month }}</span>
            <div class="bar-track">
              <div class="bar-fill" :style="{ width: item.percent + '%' }"></div>
            </div>
            <span class="bar-value">{{ formatAmount(item.amount) }} 元 / {{ item.count }} 份</span>
          </div>
        </div>
      </div>
    </div>

    <div class="grid-2">
      <div class="panel">
        <div class="panel-head">
          <span class="panel-title">合同类型分布</span>
          <span class="muted">点击类型查看合同</span>
        </div>
        <div class="panel-body tight">
          <div v-if="!types.length" class="empty">暂无数据</div>
          <div v-else class="table-wrap">
            <table class="table">
              <thead>
                <tr>
                  <th>类型</th>
                  <th class="num">份数</th>
                  <th class="num">金额（元）</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in types" :key="item.type" style="cursor: pointer" @click="drillType(item.type)">
                  <td class="nowrap">{{ labelOf(CONTRACT_TYPES, item.type) }}</td>
                  <td class="num">{{ item.count }}</td>
                  <td class="num">{{ formatAmount(item.amount) }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      </div>

      <div class="panel">
        <div class="panel-head">
          <span class="panel-title">风险等级分布</span>
          <span class="muted">点击等级查看合同</span>
        </div>
        <div class="panel-body tight">
          <div v-if="!risks.length" class="empty">暂无数据</div>
          <div v-else class="table-wrap">
            <table class="table">
              <thead>
                <tr>
                  <th>风险等级</th>
                  <th class="num">份数</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in risks" :key="item.riskLevel" style="cursor: pointer" @click="drillRisk(item.riskLevel)">
                  <td class="nowrap">{{ labelOf(RISK_LEVELS, item.riskLevel) }}</td>
                  <td class="num">{{ item.count }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      </div>
    </div>

    <div class="panel">
      <div class="panel-head">
        <span class="panel-title">相对方签约集中度</span>
        <span class="muted">点击相对方查看其合同</span>
      </div>
      <div class="panel-body tight">
        <div v-if="!parties.length" class="empty">暂无数据</div>
        <div v-else class="table-wrap">
          <table class="table">
            <thead>
              <tr>
                <th>相对方</th>
                <th class="num">合同份数</th>
                <th class="num">签约金额（元）</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in parties" :key="item.partyId" style="cursor: pointer" @click="drillParty(item.partyName)">
                <td>{{ item.partyName }}</td>
                <td class="num">{{ item.count }}</td>
                <td class="num">{{ formatAmount(item.amount) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { hasPerm } from '../session'
import { useRouter } from 'vue-router'
import { api } from '../api'
import { CONTRACT_TYPES, RISK_LEVELS, formatAmount, labelOf, monthRange } from '../constants'

const router = useRouter()

const currentYear = new Date().getFullYear()
const years = []
for (let i = 0; i < 5; i += 1) {
  years.push(currentYear - i)
}

const year = ref(currentYear)
const summary = ref({ year: currentYear, totalContracts: 0, totalAmount: 0, abnormalContracts: 0 })
const errorMessage = ref('')

const monthly = computed(() => {
  const source = summary.value.monthlySignAmount || []
  const max = source.reduce((acc, item) => Math.max(acc, Number(item.amount) || 0), 0)
  return source.map((item) => ({
    month: item.month,
    amount: item.amount,
    count: item.count,
    percent: max > 0 ? Math.max(1, Math.round((Number(item.amount) / max) * 100)) : 0
  }))
})

const types = computed(() => summary.value.typeDistribution || [])
const parties = computed(() => summary.value.partyConcentration || [])
const risks = computed(() => summary.value.riskLevelDistribution || [])

async function load() {
  errorMessage.value = ''
  try {
    summary.value = await api.reports.summary(year.value)
  } catch (e) {
    errorMessage.value = e.message
  }
}

function drillAnnual(filters) {
  if (!hasPerm('contract:read')) return
  router.push({ path: '/contracts', query: {
    signDateFrom: summary.value.year + '-01-01', signDateTo: summary.value.year + '-12-31', ...filters
  } })
}

function drillMonth(month) {
  const range = monthRange(month)
  drillAnnual({ signDateFrom: range.from, signDateTo: range.to })
}

function drillType(type) {
  drillAnnual({ type })
}

function drillRisk(level) {
  drillAnnual({ riskLevel: level })
}

function drillParty(partyName) {
  drillAnnual({ partyName })
}

onMounted(load)
</script>
