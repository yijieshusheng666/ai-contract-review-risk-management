<template>
  <div>
    <div class="panel">
      <div class="panel-head">
        <span class="panel-title">履约台账</span>
        <div class="row">
          <button v-if="canScan" class="btn" @click="scanAlerts">手动扫描预警</button>
          <button class="btn" @click="loadNodes">刷新</button>
        </div>
      </div>
      <div class="panel-body">
        <div class="grid-4">
          <div class="form-item">
            <label class="form-label">节点状态</label>
            <select v-model="filters.status" class="select">
              <option value="">全部状态</option>
              <option v-for="item in NODE_STATUS" :key="item.value" :value="item.value">
                {{ item.label }}
              </option>
            </select>
          </div>
          <div class="form-item">
            <label class="form-label">仅看逾期</label>
            <label class="checkbox" style="height: 30px">
              <input v-model="filters.overdueOnly" type="checkbox" />
              仅看已逾期节点
            </label>
          </div>
          <div class="form-item">
            <label class="form-label">仅看履约异常</label>
            <label class="checkbox" style="height: 30px">
              <input v-model="filters.abnormalOnly" type="checkbox" />
              仅看标记异常的节点
            </label>
          </div>
          <div class="form-item">
            <label class="form-label">&nbsp;</label>
            <div class="row">
              <button class="btn btn-primary" @click="search">查询</button>
              <button class="btn btn-plain" @click="reset">重置</button>
            </div>
          </div>
        </div>
      </div>
    </div>

    <div class="panel">
      <div class="panel-head">
        <span class="panel-title">履约节点（{{ total }}）</span>
        <span class="muted">到期前 30 / 7 / 1 天与逾期自动预警</span>
      </div>
      <div class="panel-body tight">
        <div v-if="errorMessage" class="error-box" style="margin: 12px">{{ errorMessage }}</div>
        <div v-else-if="loading" class="empty">加载中…</div>
        <div v-else-if="!list.length" class="empty">暂无履约节点</div>
        <div v-else class="table-wrap">
          <table class="table">
            <thead>
              <tr>
                <th>合同编号</th>
                <th>合同标题</th>
                <th>节点</th>
                <th>类型</th>
                <th>到期日</th>
                <th class="num">剩余天数</th>
                <th class="num">金额（元）</th>
                <th>责任人</th>
                <th>状态</th>
                <th>标识</th>
                <th>完成说明</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr
                v-for="node in list"
                :key="node.id"
                :class="{ 'row-marked': isOverdue(node) || node.abnormal === 1 }"
              >
                <td class="nowrap">
                  <router-link v-if="hasPerm('contract:read')" :to="'/contracts/' + node.contractId">{{ node.contractNo }}</router-link><span v-else>{{ node.contractNo }}</span>
                </td>
                <td>{{ node.contractTitle }}</td>
                <td>{{ node.nodeName }}</td>
                <td class="nowrap">{{ labelOf(NODE_TYPES, node.nodeType) }}</td>
                <td class="nowrap">{{ node.dueDate }}</td>
                <td class="num">{{ node.daysUntilDue }}</td>
                <td class="num">{{ formatAmount(node.amount) }}</td>
                <td class="nowrap">{{ node.ownerName }}</td>
                <td class="nowrap">
                  <span class="tag">{{ labelOf(NODE_STATUS, node.status) }}</span>
                </td>
                <td class="nowrap">
                  <span v-if="isOverdue(node)" class="tag tag-strong">已逾期</span>
                  <span v-if="node.abnormal === 1" class="tag tag-strong">履约异常</span>
                  <span v-if="!isOverdue(node) && node.abnormal !== 1" class="muted">-</span>
                </td>
                <td>{{ node.finishNote || '-' }}</td>
                <td class="nowrap">
                  <button
                    v-if="node.status === 'PENDING' && canOperate(node)"
                    class="btn btn-sm"
                    @click="openUpdate(node)"
                  >
                    登记
                  </button>
                  <span v-else class="muted">-</span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <Pager :page="page" :size="size" :total="total" @change="onPageChange" @size="onSizeChange" />
      </div>
    </div>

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
                  <router-link v-if="hasPerm('contract:read')" :to="'/contracts/' + alert.contractId">{{ alert.contractNo }}</router-link><span v-else>{{ alert.contractNo }}</span>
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
          <option v-for="item in NODE_STATUS.filter(item => item.value !== 'PENDING')" :key="item.value" :value="item.value">
            {{ item.label }}
          </option>
        </select>
      </div>
      <div class="form-item">
        <label class="form-label">完成说明</label>
        <textarea v-model.trim="form.finishNote" class="textarea" placeholder="如付款凭证号、交付情况、验收结论" />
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
import { computed, onMounted, reactive, ref } from 'vue'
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
  formatAmount,
  labelOf
} from '../constants'
import { toast } from '../ui'

const canScan = computed(() => hasPerm('alert:scan'))
const currentUserId = computed(() => (session.user && session.user.id) || null)

const filters = reactive({ status: '', overdueOnly: false, abnormalOnly: false })
const list = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(20)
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

function queryParams() {
  return {
    status: filters.status,
    overdueOnly: filters.overdueOnly ? true : undefined,
    abnormalOnly: filters.abnormalOnly ? true : undefined
  }
}

async function loadNodes() {
  loading.value = true
  errorMessage.value = ''
  try {
    const data = await api.performance.ledger({ ...queryParams(), page: page.value, size: size.value })
    total.value = data.total
    list.value = data.list || []
  } catch (e) {
    errorMessage.value = e.message
    list.value = []
    total.value = 0
  } finally {
    loading.value = false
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
  page.value = 1
  loadNodes()
}

function reset() {
  filters.status = ''
  filters.overdueOnly = false
  filters.abnormalOnly = false
  page.value = 1
  loadNodes()
}

function onPageChange(next) {
  page.value = next
  loadNodes()
}

function onSizeChange(next) {
  size.value = next
  page.value = 1
  loadNodes()
}

function isOverdue(node) {
  return node.status === 'PENDING' && node.daysUntilDue !== null && node.daysUntilDue < 0
}

function canOperate(node) {
  return hasPerm('performance:write') || (currentUserId.value !== null && node.ownerId === currentUserId.value)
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
