<template>
  <div class="stack">
    <Teleport to="#page-actions">
      <button
        v-if="hasPerm('export:write')"
        class="btn"
        :disabled="!total || loading"
        @click="() => { password = ''; exporting = true }"
      >
        <span class="icon" v-html="ICONS.download"></span>导出台账
      </button>
      <button v-if="canCreate" class="btn btn-primary" @click="openCreate">
        <span class="icon" v-html="ICONS.plus"></span>新增节点
      </button>
      <button v-if="canScan" class="btn btn-primary" @click="scanAlerts">扫描预警</button>
    </Teleport>
    <div class="metrics">
      <div class="metric">
        本月待履约节点<b>{{ stats.pendingMonth || 0 }}</b
        ><span>按计划日期统计</span>
      </div>
      <div class="metric">
        即将到期（7 天内）<b>{{ stats.soon || 0 }}</b
        ><span class="warm">需提前提醒</span>
      </div>
      <div class="metric">
        已逾期节点<b class="hot">{{ stats.overdue || 0 }}</b
        ><span class="hot">立即跟进</span>
      </div>
      <div class="metric">
        本月已完成<b>{{ stats.doneMonth || 0 }}</b
        ><span>本月计划完成率 {{ completion }}</span>
      </div>
    </div>
    <section class="sheet list-pad">
      <div class="toolbar">
        <div class="switcher segment">
          <button
            v-for="[key, title] in tabs"
            :key="key"
            :class="{ on: tab === key }"
            :aria-pressed="tab === key"
            @click="() => { tab = key; search() }"
          >
            {{ title }} <i :class="{ hot: key === 'overdue', warm: key === 'soon' }">{{ stats[key] || 0 }}</i>
          </button>
        </div>
        <div class="toolset">
          <label class="search-field"
            ><span class="icon" v-html="ICONS.search"></span>
            <input
              type="search"
              v-model.trim="keyword"
              placeholder="搜索合同编号、节点或经办人"
              aria-label="搜索履约台账"
              @input="queue"
              @keyup.enter="search"
            />
          </label>
          <select class="select" v-model="nodeType" aria-label="节点类型" @change="search">
            <option value="">节点类型</option>
            <option v-for="n in NODE_TYPES" :value="n.value" :key="n.value">{{ n.label }}</option>
          </select>
          <button
            class="btn icon-btn"
            title="其他筛选"
            aria-label="其他筛选"
            @click="more = !more"
            v-html="ICONS.filters"
          ></button>
        </div>
        <div v-if="more || abnormal || ['cancelled', 'fortnight'].includes(tab)" class="inline">
          <label><input type="checkbox" v-model="abnormal" @change="search" /> 仅履约异常</label>
          <button
            class="btn btn-sm"
            :class="{ 'btn-primary': tab === 'cancelled' }"
            @click="() => { tab = 'cancelled'; search() }"
          >
            已作废
          </button>
          <button
            class="btn btn-sm"
            :class="{ 'btn-primary': tab === 'fortnight' }"
            @click="() => { tab = 'fortnight'; search() }"
          >
            未来 14 天
          </button>
          <button
            class="text-btn"
            @click="() => { abnormal = false; keyword = ''; nodeType = ''; tab = 'total'; search() }"
          >
            重置
          </button>
        </div>
      </div>
      <div v-if="errorMessage" class="error-box">{{ errorMessage }}</div>
      <div v-else-if="!list.length" class="empty">{{ loading ? '加载中…' : '暂无匹配的履约节点' }}</div>
      <div v-else class="table-wrap">
        <table class="data-table mobile-list">
          <thead>
            <tr>
              <th>合同编号</th>
              <th>合同名称</th>
              <th>节点类型</th>
              <th>计划日期</th>
              <th>节点金额</th>
              <th>负责人</th>
              <th>状态</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="n in list" :key="n.id">
              <td>
                <router-link
                  v-if="hasPerm('contract:read')"
                  :to="'/contracts/' + n.contractId + '?tab=performance'"
                  >{{ n.contractNo }}</router-link
                >
                <span v-else>{{ n.contractNo }}</span>
              </td>
              <td class="clip" :title="n.contractTitle">{{ n.contractTitle }}</td>
              <td class="clip" :title="n.nodeName">{{ n.nodeName || labelOf(NODE_TYPES, n.nodeType) }}</td>
              <td>{{ n.dueDate }}</td>
              <td>{{ yuan(n.amount) }}</td>
              <td>{{ n.ownerName }}</td>
              <td>
                <span class="pill" :class="state(n)[0]">{{ state(n)[1] }}</span>
              </td>
              <td>
                <button
                  v-if="n.status === 'PENDING' && canOperate(n)"
                  class="link-btn"
                  @click="openUpdate(n)"
                >
                  标记完成
                </button>
                <button v-else class="link-btn" @click="selected = n">查看</button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <Pager
        :page="page"
        :size="size"
        :total="total"
        :sizes="[6, 10, 20, 50]"
        @change="
          (value) => {
            page = value
            loadNodes()
          }
        "
        @size="
          (value) => {
            size = value
            search()
          }
        "
      />
    </section>
    <details class="sheet">
      <summary class="padded">履约预警记录</summary>
      <div class="panel">
        <div class="panel-head">
          <span class="panel-title">履约预警记录</span>
          <div class="row">
            <select v-model="alertFilter" class="select select-sm" @change="loadAlerts">
              <option value="">全部状态</option>
              <option v-for="item in ALERT_STATUS" :key="item.value" :value="item.value">
                {{ item.label }}
              </option>
            </select>
            <button class="btn btn-sm" @click="loadAlerts">刷新</button>
          </div>
        </div>
        <div class="panel-body tight">
          <div v-if="alertError" class="error-box" style="margin: 12px">{{ alertError }}</div>
          <div v-else-if="!alerts.length" class="empty">暂无预警记录</div>
          <div v-else class="table-wrap">
            <table class="table">
              <thead>
                <tr>
                  <th>级别</th>
                  <th>合同编号</th>
                  <th>节点</th>
                  <th>渠道</th>
                  <th>接收人</th>
                  <th>内容</th>
                  <th>状态</th>
                  <th class="num">重试次数</th>
                  <th>发送时间</th>
                  <th>创建时间</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="alert in alerts" :key="alert.id">
                  <td class="nowrap">{{ labelOf(ALERT_LEVELS, alert.level) }}</td>
                  <td class="nowrap">
                    <router-link v-if="hasPerm('contract:read')" :to="'/contracts/' + alert.contractId">{{
                      alert.contractNo
                    }}</router-link
                    ><span v-else>{{ alert.contractNo }}</span>
                  </td>
                  <td>{{ alert.nodeName }}</td>
                  <td class="nowrap">{{ labelOf(ALERT_CHANNELS, alert.channel) }}</td>
                  <td class="nowrap">{{ alert.receiverName }}</td>
                  <td>{{ alert.content }}</td>
                  <td class="nowrap">
                    <span class="tag">{{ labelOf(ALERT_STATUS, alert.status) }}</span>
                  </td>
                  <td class="num">{{ alert.retryCount }}</td>
                  <td class="nowrap">{{ alert.sentAt || '-' }}</td>
                  <td class="nowrap">{{ alert.createdAt }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      </div>
    </details>
    <Modal :visible="!!selected" title="节点详情" @close="selected = null">
      <div v-if="selected">
        {{ selected.contractTitle }} · {{ selected.nodeName }}
        <p>{{ selected.dueDate }} · {{ selected.ownerName }} · {{ state(selected)[1] }}</p>
        <p>{{ selected.finishNote || '暂无完成说明' }}</p>
      </div>
    </Modal>
    <Modal :visible="exporting" title="导出履约台账" width="420px" @close="exporting = false">
      <label
        >操作密码<input class="input" type="password" v-model="password" @keyup.enter="exportRows"
      /></label>
      <template #footer
        ><button class="btn" @click="exporting = false">取消</button
        ><button class="btn btn-primary" :disabled="saving || !password" @click="exportRows">
          确认导出
        </button></template
      >
    </Modal>
    <Modal :visible="creating" title="新增节点" width="500px" @close="creating = false">
      <form id="new-node" class="stack" @submit.prevent="add">
        <label
          >履约中合同<select class="select" required v-model="create.id">
            <option value="">请选择合同</option>
            <option v-for="c in choices" :key="c.id" :value="c.id">{{ c.contractNo }} · {{ c.title }}</option>
          </select></label
        >
        <label
          >节点类型<select class="select" v-model="create.nodeType">
            <option v-for="n in NODE_TYPES" :value="n.value" :key="n.value">{{ n.label }}</option>
          </select></label
        >
        <label>节点名称<input class="input" v-model.trim="create.nodeName" required /></label>
        <label>计划日期<input class="input" type="date" v-model="create.dueDate" required /></label>
        <label
          >节点金额（可选）<input class="input" type="number" min="0" step=".01" v-model="create.amount"
        /></label>
      </form>
      <template #footer
        ><button class="btn" @click="creating = false">取消</button
        ><button class="btn btn-primary" form="new-node" :disabled="saving">保存</button></template
      >
    </Modal>
    <Modal :visible="updateVisible" title="登记履约节点" width="520px" @close="updateVisible = false">
      <div v-if="updateError" class="error-box">{{ updateError }}</div>
      <div class="desc" style="grid-template-columns: repeat(2, minmax(0, 1fr)); margin-bottom: 12px">
        <div class="desc-item">
          <span class="desc-label">合同编号</span>
          <span class="desc-value">{{ editing.contractNo }}</span>
        </div>
        <div class="desc-item">
          <span class="desc-label">节点</span>
          <span class="desc-value">{{ editing.nodeName }}</span>
        </div>
      </div>
      <div class="form-item">
        <label class="form-label">节点状态</label>
        <select v-model="form.status" class="select">
          <option
            v-for="item in NODE_STATUS.filter((item) => item.value !== 'PENDING')"
            :key="item.value"
            :value="item.value"
          >
            {{ item.label }}
          </option>
        </select>
      </div>
      <div class="form-item">
        <label class="form-label">完成说明</label>
        <textarea
          v-model.trim="form.finishNote"
          class="textarea"
          placeholder="如付款凭证号、交付情况、验收结论"
        />
      </div>
      <template #footer>
        <button class="btn" @click="updateVisible = false">取消</button>
        <button class="btn btn-primary" :disabled="saving" @click="submitUpdate">
          {{ saving ? '提交中…' : '确认' }}
        </button>
      </template>
    </Modal>
  </div>
</template>

<script setup>
import { ICONS } from '../icons'
import { useRoute } from 'vue-router'
import { computed, onMounted, onUnmounted, reactive, ref } from 'vue'
import Modal from '../components/Modal.vue'
import Pager from '../components/Pager.vue'
import { api } from '../api'
import { session, hasPerm } from '../session'
import {
  ALERT_CHANNELS,
  ALERT_LEVELS,
  ALERT_STATUS,
  NODE_STATUS,
  NODE_TYPES,
  yuan,
  labelOf
} from '../constants'
import { toast } from '../ui'

const canScan = computed(() => hasPerm('alert:scan'))
const currentUserId = computed(() => (session.user && session.user.id) || null)

const tabs = [
  ['total', '全部'],
  ['overdue', '已逾期'],
  ['soon', '即将到期'],
  ['pending', '待履约'],
  ['finished', '已完成']
]
const tab = ref(useRoute().query.tab === 'fortnight' ? 'fortnight' : 'total')
const stats = ref({})
const more = ref(false)
const abnormal = ref(false)
const keyword = ref('')
const nodeType = ref('')
const selected = ref(null)
const exporting = ref(false)
const creating = ref(false)
const password = ref('')
const choices = ref([])
const create = ref({})
const canCreate = hasPerm('performance:write') || hasPerm('change:write')
const completion = computed(() => {
  const total = stats.value.completedPlan + stats.value.pendingMonth
  return total ? ((stats.value.completedPlan * 100) / total).toFixed(1) + '%' : '—'
})
const state = (n) =>
  isOverdue(n)
    ? ['overdue', '已逾期']
    : n.status === 'PENDING' && n.daysUntilDue <= 7
      ? ['soon', '即将到期']
      : [n.status, n.status === 'PENDING' ? '待履约' : labelOf(NODE_STATUS, n.status)]
const list = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(6)
const loading = ref(false)
const errorMessage = ref('')

const alerts = ref([])
const alertFilter = ref('')
const alertError = ref('')

const updateVisible = ref(false)
const updateError = ref('')
const saving = ref(false)
const editing = reactive({ id: null, contractNo: '', nodeName: '' })
const form = reactive({ status: 'FINISHED', finishNote: '' })

let request = 0
let timer
let applied = {}
function queue() {
  clearTimeout(timer)
  timer = setTimeout(search, 300)
}
onUnmounted(() => clearTimeout(timer))
async function loadNodes() {
  const seq = ++request
  loading.value = true
  errorMessage.value = ''
  const flags = {
    overdue: { overdueOnly: true },
    soon: { dueIn: 7 },
    fortnight: { dueIn: 14 },
    finished: { status: 'FINISHED' },
    pending: { status: 'PENDING' },
    cancelled: { status: 'CANCELLED' }
  }
  const query = {
    keyword: keyword.value,
    nodeType: nodeType.value,
    abnormalOnly: abnormal.value,
    ...flags[tab.value]
  }
  try {
    const [data, counts] = await Promise.all([
      api.performance.ledger({ ...query, page: page.value, size: size.value }),
      api.performance.summary(query)
    ])
    if (seq !== request) return
    applied = query
    stats.value = counts
    total.value = data.total
    list.value = data.list || []
  } catch (e) {
    if (seq !== request) return
    errorMessage.value = e.message
    list.value = []
    total.value = 0
  } finally {
    if (seq === request) loading.value = false
  }
}
async function exportRows() {
  if (!password.value || saving.value) return
  saving.value = true
  try {
    await api.performance.exportCsv(applied, password.value)
    exporting.value = false
    password.value = ''
  } catch (e) {
    toast(e.message, 'error')
  } finally {
    saving.value = false
  }
}
async function openCreate() {
  try {
    const scope = { status: 'PERFORMING', size: 200 }
    const data = await api.contracts.list(scope)
    if (!data.total) return toast('暂无履约中的合同', 'error')
    const rows = [...data.list]
    for (let p = 2; p <= Math.ceil(data.total / 200); p++)
      rows.push(...(await api.contracts.list({ ...scope, page: p })).list)
    choices.value = rows
    create.value = { id: '', nodeName: '', nodeType: 'PAYMENT', dueDate: '', amount: '' }
    creating.value = true
  } catch (e) {
    toast(e.message, 'error')
  }
}
async function add() {
  if (saving.value) return
  saving.value = true
  try {
    const { id, amount, ...rest } = create.value
    await api.contracts.createNode(id, { ...rest, amount: amount === '' ? null : amount })
    creating.value = false
    toast('已新增节点', 'success')
    search()
  } catch (e) {
    toast(e.message, 'error')
  } finally {
    saving.value = false
  }
}

async function loadAlerts() {
  alertError.value = ''
  try {
    const data = await api.alerts.list({ status: alertFilter.value, page: 1, size: 50 })
    alerts.value = data.list || []
  } catch (e) {
    alertError.value = e.message
    alerts.value = []
  }
}

function search() {
  clearTimeout(timer)
  page.value = 1
  loadNodes()
}

function isOverdue(node) {
  return node.status === 'PENDING' && node.daysUntilDue !== null && node.daysUntilDue < 0
}

function canOperate(node) {
  return (
    hasPerm('performance:write') || (currentUserId.value !== null && node.ownerId === currentUserId.value)
  )
}

function openUpdate(node) {
  editing.id = node.id
  editing.contractNo = node.contractNo
  editing.nodeName = node.nodeName
  form.status = node.status === 'PENDING' ? 'FINISHED' : node.status
  form.finishNote = node.finishNote || ''
  updateError.value = ''
  updateVisible.value = true
}

async function submitUpdate() {
  updateError.value = ''
  saving.value = true
  try {
    await api.performance.updateNode(editing.id, { status: form.status, finishNote: form.finishNote })
    toast('节点已登记', 'success')
    updateVisible.value = false
    loadNodes()
  } catch (e) {
    updateError.value = e.message
  } finally {
    saving.value = false
  }
}

async function scanAlerts() {
  try {
    const data = await api.alerts.scan()
    toast('预警扫描完成，新增 ' + data.created + ' 条，重试 ' + data.retried + ' 条', 'success')
    loadAlerts()
    loadNodes()
  } catch (e) {
    toast(e.message, 'error')
  }
}

onMounted(() => {
  loadNodes()
  loadAlerts()
})
</script>

<style scoped>
.toolbar {
  border: 0;
  padding: 0 0 14px;
}
.search-field {
  width: 270px;
}
@media (min-width: 1100px) {
  .toolset {
    flex-wrap: nowrap;
  }
}
@media (max-width: 650px) {
  .search-field {
    width: 100%;
  }
  .data-table tbody tr {
    grid-template-columns: minmax(0, 1fr) auto;
  }
  .data-table td:first-child {
    grid-column: 1;
    grid-row: 1;
  }
  .data-table td:nth-child(2) {
    grid-column: 1;
    grid-row: 2;
    font-weight: 600;
  }
  .data-table td:nth-child(3) {
    grid-column: 1;
    grid-row: 3;
  }
  .data-table td:nth-child(4) {
    grid-column: 1;
    grid-row: 4;
    color: var(--text-muted);
  }
  .data-table td:nth-child(n + 5) {
    text-align: right;
    grid-column: 2;
  }
  .data-table td:nth-child(5) {
    grid-row: 2;
  }
  .data-table td:nth-child(6) {
    grid-row: 3;
  }
  .data-table td:nth-child(7) {
    grid-row: 1;
  }
  .data-table td:nth-child(8) {
    grid-row: 4;
  }
}
summary {
  cursor: pointer;
  font-size: 14px;
  font-weight: 600;
}
details:not([open]) {
  margin-bottom: 14px;
}
details > .panel {
  border: 0;
  margin-bottom: 0;
}
</style>
