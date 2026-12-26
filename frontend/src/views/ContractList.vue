<template>
  <div>
    <form class="panel" @submit.prevent="search">
      <div class="panel-head">
        <span class="panel-title">合同筛选</span>
        <div class="row">
          <router-link v-if="canDraft" class="btn btn-primary" to="/contracts/new">新建合同</router-link>
          <button v-if="canExport" type="button" class="btn" :disabled="loading || !!errorMessage || !total" @click="openExport">导出 CSV</button>
        </div>
      </div>
      <div class="panel-body">
        <div class="grid-4">
          <div class="form-item">
            <label class="form-label" for="filter-contractNo">合同编号</label>
            <input id="filter-contractNo" v-model.trim="filters.contractNo" class="input" placeholder="支持模糊查询" />
          </div>
          <div class="form-item">
            <label class="form-label" for="filter-partyName">相对方名称</label>
            <input id="filter-partyName" v-model.trim="filters.partyName" class="input" placeholder="支持模糊查询" />
          </div>
          <div class="form-item">
            <label class="form-label" for="filter-amountMin">金额下限（元）</label>
            <input id="filter-amountMin" v-model="filters.amountMin" class="input" type="number" min="0" step="0.01" />
          </div>
          <div class="form-item">
            <label class="form-label" for="filter-amountMax">金额上限（元）</label>
            <input id="filter-amountMax" v-model="filters.amountMax" class="input" type="number" min="0" step="0.01" />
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
          <div class="form-item">
            <label class="form-label" for="filter-riskLevel">风险等级</label>
            <select id="filter-riskLevel" v-model="filters.riskLevel" class="select">
              <option value="">全部等级</option>
              <option v-for="item in RISK_LEVELS" :key="item.value" :value="item.value">
                {{ item.label }}
              </option>
            </select>
          </div>
          <div class="row-end filter-actions">
            <button class="btn btn-plain" type="button" @click="reset">重置</button>
            <button class="btn btn-primary" type="submit" :disabled="loading">查询</button>
          </div>
        </div>
      </div>
    </form>

    <div class="panel">
      <div class="panel-head">
        <span class="panel-title">合同列表</span>
        <span class="muted">共 {{ total }} 份合同</span>
      </div>
      <div class="panel-body tight">
        <div v-if="errorMessage" class="error-box" style="margin: 12px">{{ errorMessage }}</div>
        <div v-else-if="loading" class="empty">加载中…</div>
        <div v-else-if="!list.length" class="empty">未查询到符合条件的合同</div>
        <div v-else class="table-wrap">
          <table class="table contract-table">
            <thead>
              <tr>
                <th>合同编号</th>
                <th>合同标题</th>
                <th>类型</th>
                <th>相对方</th>
                <th class="num">金额（元）</th>
                <th>状态</th>
                <th>风险等级</th>
                <th>经办人</th>
                <th>所属部门</th>
                <th>签署日期</th>
                <th>履行终止日</th>
                <th>履约异常</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr
                v-for="item in list"
                :key="item.id"
                :class="{ 'row-marked': item.performanceAbnormal === 1 }"
              >
                <td class="nowrap">
                  <router-link :to="'/contracts/' + item.id">{{ item.contractNo }}</router-link>
                </td>
                <td>{{ item.title }}</td>
                <td class="nowrap">{{ labelOf(CONTRACT_TYPES, item.type) }}</td>
                <td>{{ item.partyName }}</td>
                <td class="num">{{ formatAmount(item.amount) }}</td>
                <td class="nowrap">
                  <span class="tag">{{ labelOf(CONTRACT_STATUS, item.status) }}</span>
                </td>
                <td class="nowrap">
                  <span class="tag" :class="{ 'tag-danger': item.riskLevel === 'HIGH' }">
                    {{ labelOf(RISK_LEVELS, item.riskLevel) }}
                  </span>
                </td>
                <td class="nowrap">{{ item.ownerName }}</td>
                <td class="nowrap">{{ item.deptName }}</td>
                <td class="nowrap">{{ item.signDate || '-' }}</td>
                <td class="nowrap">{{ item.expireDate || '-' }}</td>
                <td class="nowrap">
                  <span v-if="item.performanceAbnormal === 1" class="tag tag-strong">履约异常</span>
                  <span v-else class="muted">否</span>
                </td>
                <td class="nowrap">
                  <router-link class="btn btn-sm" :to="'/contracts/' + item.id">查看</router-link>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <Pager
          :page="page"
          :size="size"
          :total="total"
          @change="onPageChange"
          @size="onSizeChange"
        />
      </div>
    </div>

    <!-- 导出二次确认 -->
    <Modal :visible="exportVisible" title="导出合同列表" width="420px" @close="exportVisible = false">
      <div v-if="exportError" class="error-box">{{ exportError }}</div>
      <div class="notice-box">
        导出操作需二次确认并记录审计日志，单次导出上限 1000 条。将导出上次查询的全部 {{ total }} 条结果。
      </div>
      <div class="form-item">
        <label class="form-label">操作密码</label>
        <input v-model="operationPassword" class="input" type="password" aria-label="操作密码" @keyup.enter="submitExport" />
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
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import Modal from '../components/Modal.vue'
import Pager from '../components/Pager.vue'
import { api } from '../api'
import { hasPerm } from '../session'
import { CONTRACT_STATUS, CONTRACT_TYPES, RISK_LEVELS, formatAmount, labelOf } from '../constants'
import { toast } from '../ui'

const route = useRoute()

const canDraft = computed(() => hasPerm('contract:draft:write'))
const canExport = computed(() => hasPerm('export:write'))

const filters = reactive({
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
const size = ref(20)
const loading = ref(false)
const errorMessage = ref('')

const exportVisible = ref(false)
const exportError = ref('')
const exporting = ref(false)
const operationPassword = ref('')

function queryParams() {
  return {
    contractNo: filters.contractNo,
    partyName: filters.partyName,
    amountMin: filters.amountMin,
    amountMax: filters.amountMax,
    signDateFrom: filters.signDateFrom,
    signDateTo: filters.signDateTo,
    type: filters.type,
    status: filters.status,
    riskLevel: filters.riskLevel
  }
}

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
  applied.value = queryParams()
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
