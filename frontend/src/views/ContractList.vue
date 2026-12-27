<template>
  <div>
    <section class="sheet">
      <div class="toolbar">
        <div class="switcher">
          <button
            v-for="[status, label] in tabs"
            :key="status"
            :class="{ on: applied.status === status }"
            :aria-pressed="applied.status === status"
            @click="() => { filters.status = status; search() }"
          >
            {{ label }} <i>{{ counts[status || 'ALL'] || 0 }}</i>
          </button>
        </div>
        <form class="toolset" @submit.prevent="search">
          <label class="search-field">
            <span class="icon" v-html="ICONS.search"></span>
            <input
              id="filter-contractNo"
              type="search"
              v-model.trim="filters.keyword"
              aria-label="搜索编号、名称或相对方"
              placeholder="搜索编号、名称或相对方"
              @search="search"
              @input="queueSearch"
            />
          </label>
          <select v-model="filters.riskLevel" class="select" aria-label="风险等级" @change="search">
            <option value="">风险等级</option>
            <option v-for="item in RISK_LEVELS" :key="item.value" :value="item.value">
              {{ item.label }}风险
            </option>
          </select>
          <button
            type="button"
            class="btn icon-btn"
            title="更多筛选"
            aria-label="更多筛选"
            :aria-expanded="expanded"
            @click="expanded = !expanded"
            v-html="ICONS.filters"
          ></button>
          <button
            v-if="canExport"
            type="button"
            class="btn"
            :disabled="loading || !!errorMessage || !total"
            @click="openExport"
          >
            <span class="icon" v-html="ICONS.download"></span>导出 CSV
          </button>
        </form>
      </div>
      <form v-if="expanded" class="panel-body" @submit.prevent="search">
        <div class="grid-4">
          <div class="form-item">
            <label class="form-label" for="exact-contractNo">合同编号</label>
            <input
              id="exact-contractNo"
              v-model.trim="filters.contractNo"
              class="input"
              placeholder="支持模糊查询"
            />
          </div>
          <div class="form-item">
            <label class="form-label" for="filter-partyName">相对方名称</label>
            <input
              id="filter-partyName"
              v-model.trim="filters.partyName"
              class="input"
              placeholder="支持模糊查询"
            />
          </div>
          <div class="form-item">
            <label class="form-label" for="filter-amountMin">金额下限（元）</label>
            <input
              id="filter-amountMin"
              v-model="filters.amountMin"
              class="input"
              type="number"
              min="0"
              step="0.01"
            />
          </div>
          <div class="form-item">
            <label class="form-label" for="filter-amountMax">金额上限（元）</label>
            <input
              id="filter-amountMax"
              v-model="filters.amountMax"
              class="input"
              type="number"
              min="0"
              step="0.01"
            />
          </div>
          <div class="form-item">
            <label class="form-label" for="filter-signDateFrom">签署日期起</label>
            <input id="filter-signDateFrom" v-model="filters.signDateFrom" class="input" type="date" />
          </div>
          <div class="form-item">
            <label class="form-label" for="filter-signDateTo">签署日期止</label>
            <input id="filter-signDateTo" v-model="filters.signDateTo" class="input" type="date" />
          </div>
          <div class="form-item">
            <label class="form-label" for="filter-type">合同类型</label>
            <select id="filter-type" v-model="filters.type" class="select">
              <option value="">全部类型</option>
              <option v-for="item in CONTRACT_TYPES" :key="item.value" :value="item.value">
                {{ item.label }}
              </option>
            </select>
          </div>
          <div class="form-item">
            <label class="form-label" for="filter-status">状态</label>
            <select id="filter-status" v-model="filters.status" class="select">
              <option value="">全部状态</option>
              <option v-for="item in CONTRACT_STATUS" :key="item.value" :value="item.value">
                {{ item.label }}
              </option>
            </select>
          </div>
          <div class="row-end filter-actions">
            <button class="btn" type="button" @click="reset">重置</button>
            <button class="btn btn-primary" type="submit">查询</button>
          </div>
        </div>
      </form>
      <div class="list-pad">
        <div v-if="hasFilters && !expanded" class="inline" style="margin-bottom: 12px">
          <span class="muted"
            >已筛选 ·
            {{
              labelOf(CONTRACT_STATUS, applied.status) === '-'
                ? '全部状态'
                : labelOf(CONTRACT_STATUS, applied.status)
            }}</span
          >
          <button class="text-btn" @click="reset">重置</button>
        </div>
        <div v-if="errorMessage" class="error-box">{{ errorMessage }}</div>
        <div v-else-if="loading && !list.length" class="empty">加载中…</div>
        <div v-else-if="!list.length" class="empty">未查询到符合条件的合同</div>
        <ContractTable v-else :rows="list" :aria-busy="loading" />
        <Pager :total="total" :page="page" :size="size" @change="onPageChange" @size="onSizeChange" />
      </div>
    </section>
    <Modal :visible="exportVisible" title="导出合同列表" width="420px" @close="exportVisible = false">
      <div v-if="exportError" class="error-box">{{ exportError }}</div>
      <div class="notice-box">
        导出操作需二次确认并记录审计日志，单次导出上限 1000 条。将导出上次查询的全部 {{ total }} 条结果。
      </div>
      <div class="form-item">
        <label class="form-label">操作密码</label>
        <input
          v-model="operationPassword"
          class="input"
          type="password"
          aria-label="操作密码"
          @keyup.enter="submitExport"
        />
      </div>
      <template #footer>
        <button class="btn" @click="exportVisible = false">取消</button>
        <button class="btn btn-primary" :disabled="exporting" @click="submitExport">
          {{ exporting ? '导出中…' : '确认导出' }}
        </button>
      </template>
    </Modal>
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import Modal from '../components/Modal.vue'
import ContractTable from '../components/ContractTable.vue'
import { ICONS } from '../icons'
import Pager from '../components/Pager.vue'
import { api } from '../api'
import { hasPerm } from '../session'
import { CONTRACT_STATUS, CONTRACT_TYPES, RISK_LEVELS, labelOf } from '../constants'
import { toast } from '../ui'

const route = useRoute()

const counts = ref({})
const tabs = [
  ['', '全部'],
  ['LEGAL_REVIEW', '待复核'],
  ['APPROVING', '审批中'],
  ['PERFORMING', '履约中'],
  ['ARCHIVED', '已归档']
]
const expanded = ref(false)
const hasFilters = computed(() =>
  Object.entries(applied.value).some(
    ([k, v]) => v !== '' && (k !== 'status' || !tabs.some((t) => t[0] === v))
  )
)
let timer
function queueSearch() {
  clearTimeout(timer)
  timer = setTimeout(search, 300)
}
onUnmounted(() => clearTimeout(timer))
const canExport = computed(() => hasPerm('export:write'))

const filters = reactive({
  keyword: '',
  contractNo: '',
  partyName: '',
  amountMin: '',
  amountMax: '',
  signDateFrom: '',
  signDateTo: '',
  type: '',
  status: '',
  riskLevel: ''
})

const list = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(8)
const loading = ref(false)
const errorMessage = ref('')

const exportVisible = ref(false)
const exportError = ref('')
const exporting = ref(false)
const operationPassword = ref('')

let sequence = 0
const applied = ref({})
async function load() {
  const requestId = ++sequence
  loading.value = true
  errorMessage.value = ''
  try {
    const data = await api.contracts.list({ ...applied.value, page: page.value, size: size.value })
    if (sequence !== requestId) return
    total.value = data.total
    list.value = data.list || []
  } catch (e) {
    if (sequence !== requestId) return
    errorMessage.value = e.message
    list.value = []
    total.value = 0
  } finally {
    if (sequence === requestId) loading.value = false
  }
}

function search() {
  clearTimeout(timer)
  const query = { ...filters }
  applied.value = query
  const current = applied.value
  api.contracts
    .counts(query)
    .then((res) => {
      if (current === applied.value) counts.value = res
    })
    .catch(() => {
      if (current === applied.value) counts.value = {}
    })
  page.value = 1
  load()
}

function reset() {
  Object.keys(filters).forEach((key) => {
    filters[key] = ''
  })
  search()
}

function onPageChange(next) {
  page.value = next
  load()
}

function onSizeChange(next) {
  size.value = next
  page.value = 1
  load()
}

function openExport() {
  exportError.value = ''
  operationPassword.value = ''
  exportVisible.value = true
}

async function submitExport() {
  if (exporting.value) return
  if (!operationPassword.value) {
    exportError.value = '请填写操作密码'
    return
  }
  exportError.value = ''
  exporting.value = true
  try {
    await api.contracts.exportCsv(applied.value, operationPassword.value)
    toast('导出完成', 'success')
    exportVisible.value = false
  } catch (e) {
    exportError.value = e.message
  } finally {
    exporting.value = false
  }
}

/** 报表钻取：复用合同列表筛选条件 */
function applyRouteQuery() {
  Object.keys(filters).forEach((key) => {
    const value = route.query[key]
    filters[key] = typeof value === 'string' ? value : ''
  })
  page.value = 1
}

watch(
  () => route.query,
  () => {
    applyRouteQuery()
    search()
  }
)

onMounted(() => {
  applyRouteQuery()
  search()
})
</script>
