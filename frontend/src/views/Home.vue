<template>
  <div class="home-sections">
    <!-- 统计概览 -->
    <section v-if="visible('overview')" class="panel" :style="{ order: orderOf('overview') }">
      <div class="panel-head">
        <span class="panel-title">统计概览（全部合同）</span>
        <router-link class="btn btn-sm" to="/reports">查看报表</router-link>
      </div>
      <div class="panel-body">
        <div v-if="errors.overview" class="error-box">{{ errors.overview }}</div>
        <div class="stat-row" style="margin-bottom: 0">
          <div class="stat-card">
            <div class="stat-label">合同总数</div>
            <div class="stat-value">{{ summary.totalContracts }}</div>
          </div>
          <div class="stat-card">
            <div class="stat-label">合同总金额（元）</div>
            <div class="stat-value">{{ formatAmount(summary.totalAmount) }}</div>
          </div>
          <div class="stat-card">
            <div class="stat-label">履约异常合同</div>
            <div class="stat-value">{{ summary.abnormalContracts }}</div>
          </div>
        </div>
      </div>
    </section>

    <!-- 待我审批 -->
    <section v-if="visible('approvals')" class="panel" :style="{ order: orderOf('approvals') }">
      <div class="panel-head">
        <span class="panel-title">待我审批（{{ approvals.total }}）</span>
        <button class="btn btn-sm" @click="loadApprovals">刷新</button>
      </div>
      <div class="panel-body tight">
        <div v-if="errors.approvals" class="error-box" style="margin: 12px">{{ errors.approvals }}</div>
        <div v-else-if="!approvals.list.length" class="empty">暂无待办审批</div>
        <div v-else class="table-wrap">
          <table class="table">
            <thead>
              <tr>
                <th>合同编号</th>
                <th>合同标题</th>
                <th>类型</th>
                <th class="num">金额（元）</th>
                <th>风险等级</th>
                <th>当前节点</th>
                <th>发起时间</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in approvals.list" :key="item.nodeId">
                <td class="nowrap">{{ item.contractNo }}</td>
                <td>{{ item.title }}</td>
                <td class="nowrap">{{ labelOf(CONTRACT_TYPES, item.type) }}</td>
                <td class="num">{{ formatAmount(item.amount) }}</td>
                <td class="nowrap">
                  <span class="tag" :class="{ 'tag-danger': item.riskLevel === 'HIGH' }">
                    {{ labelOf(RISK_LEVELS, item.riskLevel) }}
                  </span>
                </td>
                <td class="nowrap">{{ item.nodeName }}</td>
                <td class="nowrap">{{ item.startedAt }}</td>
                <td class="nowrap">
                  <router-link class="btn btn-sm" :to="'/contracts/' + item.contractId + '?tab=approval'">去处理</router-link>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </section>

    <!-- 法务待复核队列 -->
    <section v-if="visible('reviewQueue')" class="panel" :style="{ order: orderOf('reviewQueue') }">
      <div class="panel-head">
        <span class="panel-title">待复核队列（{{ reviewQueue.total }}）</span>
        <button class="btn btn-sm" @click="loadReviewQueue">刷新</button>
      </div>
      <div class="panel-body tight">
        <div v-if="errors.reviewQueue" class="error-box" style="margin: 12px">{{ errors.reviewQueue }}</div>
        <div v-else-if="!reviewQueue.list.length" class="empty">暂无待复核合同</div>
        <div v-else class="table-wrap">
          <table class="table">
            <thead>
              <tr>
                <th>合同编号</th>
                <th>合同标题</th>
                <th>类型</th>
                <th class="num">金额（元）</th>
                <th>风险等级</th>
                <th class="num">未复核项</th>
                <th class="num">高风险项</th>
                <th>经办人</th>
                <th>更新时间</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in reviewQueue.list" :key="item.contractId">
                <td class="nowrap">{{ item.contractNo }}</td>
                <td>{{ item.title }}</td>
                <td class="nowrap">{{ labelOf(CONTRACT_TYPES, item.type) }}</td>
                <td class="num">{{ formatAmount(item.amount) }}</td>
                <td class="nowrap">
                  <span class="tag" :class="{ 'tag-danger': item.riskLevel === 'HIGH' }">
                    {{ labelOf(RISK_LEVELS, item.riskLevel) }}
                  </span>
                </td>
                <td class="num">{{ item.unreviewedCount }}</td>
                <td class="num">{{ item.highRiskCount }}</td>
                <td class="nowrap">{{ item.ownerName }}</td>
                <td class="nowrap">{{ item.updatedAt }}</td>
                <td class="nowrap">
                  <router-link class="btn btn-sm" :to="'/contracts/' + item.contractId + '?tab=review'">去复核</router-link>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </section>

    <!-- 风险分布 -->
    <section v-if="visible('riskDist')" class="panel" :style="{ order: orderOf('riskDist') }">
      <div class="panel-head">
        <span class="panel-title">风险等级分布</span>
        <span class="muted">点击条目查看明细</span>
      </div>
      <div class="panel-body">
        <div v-if="errors.riskDist" class="error-box">{{ errors.riskDist }}</div>
        <div v-else-if="!riskBars.length" class="empty">暂无数据</div>
        <div v-else class="bar-list">
          <div
            v-for="bar in riskBars"
            :key="bar.value"
            class="bar-row"
            @click="drillRisk(bar.value)"
          >
            <span>{{ bar.label }}</span>
            <div class="bar-track"><div class="bar-fill" :style="{ width: bar.percent + '%' }"></div></div>
            <span class="bar-value">{{ bar.count }} 份</span>
          </div>
        </div>
      </div>
    </section>

    <!-- 合同进度 -->
    <section v-if="visible('contracts')" class="panel" :style="{ order: orderOf('contracts') }">
      <div class="panel-head">
        <span class="panel-title">{{ contractsTitle }}（{{ contracts.total }}）</span>
        <div class="row">
          <router-link class="btn btn-sm" to="/contracts">全部合同</router-link>
          <button class="btn btn-sm" @click="loadContracts">刷新</button>
        </div>
      </div>
      <div class="panel-body tight">
        <div v-if="errors.contracts" class="error-box" style="margin: 12px">{{ errors.contracts }}</div>
        <div v-else-if="!contracts.list.length" class="empty">暂无合同</div>
        <div v-else class="table-wrap">
          <table class="table">
            <thead>
              <tr>
                <th>合同编号</th>
                <th>合同标题</th>
                <th>类型</th>
                <th>相对方</th>
                <th class="num">金额（元）</th>
                <th>状态</th>
                <th>风险等级</th>
                <th>签署日期</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in contracts.list" :key="item.id">
                <td class="nowrap">{{ item.contractNo }}</td>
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
                <td class="nowrap">{{ item.signDate || '-' }}</td>
                <td class="nowrap">
                  <router-link class="btn btn-sm" :to="'/contracts/' + item.id">查看</router-link>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </section>

    <!-- 履约待办 -->
    <section v-if="visible('performance')" class="panel" :style="{ order: orderOf('performance') }">
      <div class="panel-head">
        <span class="panel-title">履约待办节点（{{ performance.total }}）</span>
        <div class="row">
          <router-link class="btn btn-sm" to="/performance">进入台账</router-link>
          <button class="btn btn-sm" @click="loadPerformance">刷新</button>
        </div>
      </div>
      <div class="panel-body tight">
        <div v-if="errors.performance" class="error-box" style="margin: 12px">{{ errors.performance }}</div>
        <div v-else-if="!performance.list.length" class="empty">暂无待处理节点</div>
        <div v-else class="table-wrap">
          <table class="table">
            <thead>
              <tr>
                <th>合同编号</th>
                <th>节点</th>
                <th>类型</th>
                <th>到期日</th>
                <th class="num">剩余天数</th>
                <th>责任人</th>
                <th>标识</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr
                v-for="node in performance.list"
                :key="node.id"
                :class="{ 'row-marked': isOverdue(node) || node.abnormal === 1 }"
              >
                <td class="nowrap">{{ node.contractNo }}</td>
                <td>{{ node.nodeName }}</td>
                <td class="nowrap">{{ labelOf(NODE_TYPES, node.nodeType) }}</td>
                <td class="nowrap">{{ node.dueDate }}</td>
                <td class="num">{{ node.daysUntilDue }}</td>
                <td class="nowrap">{{ node.ownerName }}</td>
                <td class="nowrap">
                  <span v-if="isOverdue(node)" class="tag tag-strong">已逾期</span>
                  <span v-if="node.abnormal === 1" class="tag tag-strong">履约异常</span>
                  <span v-if="!isOverdue(node) && node.abnormal !== 1" class="muted">-</span>
                </td>
                <td class="nowrap">
                  <router-link v-if="hasPerm('contract:read')" class="btn btn-sm" :to="'/contracts/' + node.contractId">查看</router-link>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </section>

    <!-- 未读消息 -->
    <section v-if="visible('messages')" class="panel" :style="{ order: orderOf('messages') }">
      <div class="panel-head">
        <span class="panel-title">未读消息（{{ messages.total }}）</span>
        <div class="row">
          <router-link class="btn btn-sm" to="/messages">全部消息</router-link>
          <button class="btn btn-sm" @click="loadMessages">刷新</button>
        </div>
      </div>
      <div class="panel-body tight">
        <div v-if="errors.messages" class="error-box" style="margin: 12px">{{ errors.messages }}</div>
        <div v-else-if="!messages.list.length" class="empty">暂无未读消息</div>
        <div v-else class="table-wrap">
          <table class="table">
            <thead>
              <tr>
                <th>类型</th>
                <th>标题</th>
                <th>内容</th>
                <th>时间</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in messages.list" :key="item.id">
                <td class="nowrap">{{ labelOf(NOTIFY_TYPES, item.type) }}</td>
                <td class="nowrap">{{ item.title }}</td>
                <td>{{ item.content }}</td>
                <td class="nowrap">{{ item.createdAt }}</td>
                <td class="nowrap">
                  <button class="btn btn-sm" @click="markRead(item)">标记已读</button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { api } from '../api'
import { session, hasPerm, hasAnyRole } from '../session'
import {
  CONTRACT_STATUS,
  CONTRACT_TYPES,
  NODE_TYPES,
  NOTIFY_TYPES,
  RISK_LEVELS,
  formatAmount,
  labelOf
} from '../constants'
import { toast } from '../ui'

const router = useRouter()

const errors = reactive({
  overview: '',
  approvals: '',
  reviewQueue: '',
  riskDist: '',
  contracts: '',
  performance: '',
  messages: ''
})

const summary = ref({ year: '', totalContracts: 0, totalAmount: 0, abnormalContracts: 0 })
const approvals = reactive({ total: 0, list: [] })
const reviewQueue = reactive({ total: 0, list: [] })
const contracts = reactive({ total: 0, list: [] })
const performance = reactive({ total: 0, list: [] })
const messages = reactive({ total: 0, list: [] })
const riskDistribution = ref([])

const isLegal = computed(() => hasAnyRole(['LEGAL_REVIEWER', 'LEGAL_DIRECTOR']))
const isFinance = computed(() => hasAnyRole(['FINANCE']))
const isAdmin = computed(() => hasAnyRole(['ADMIN']))
const isManager = computed(() => hasAnyRole(['DEPT_HEAD', 'LEADER']))

const sections = computed(() => {
  const list = []
  if (isLegal.value) {
    list.push('reviewQueue', 'riskDist')
  }
  if (isAdmin.value) {
    list.push('overview')
  }
  if (hasPerm('approval:write')) {
    list.push('approvals')
  }
  if (hasPerm('contract:read')) {
    list.push('contracts')
  }
  if (hasPerm('performance:read')) {
    list.push('performance')
  }
  if (hasPerm('notify:read')) {
    list.push('messages')
  }
  return list
})

/** 按角色定制首页顺序：经办人先看本人合同进度，法务先看待复核队列与风险分布 */
const order = computed(() => {
  if (isLegal.value) {
    return ['reviewQueue', 'riskDist', 'approvals', 'contracts', 'performance', 'messages', 'overview']
  }
  if (isFinance.value) {
    return ['performance', 'contracts', 'messages', 'approvals', 'overview']
  }
  if (isAdmin.value) {
    return ['overview', 'performance', 'messages', 'approvals', 'contracts']
  }
  if (isManager.value) {
    return ['approvals', 'contracts', 'performance', 'messages', 'overview']
  }
  return ['contracts', 'approvals', 'performance', 'messages', 'overview']
})

const contractsTitle = computed(() => {
  const scope = session.user && session.user.dataScope
  if (scope === 'ALL') {
    return '合同进度（全公司）'
  }
  if (scope === 'DEPT') {
    return '合同进度（本部门）'
  }
  return '本人合同进度'
})

const riskBars = computed(() => {
  const list = riskDistribution.value || []
  const max = list.reduce((acc, item) => Math.max(acc, Number(item.count) || 0), 0)
  return list.map((item) => ({
    value: item.riskLevel,
    label: labelOf(RISK_LEVELS, item.riskLevel) + '风险',
    count: item.count,
    percent: max > 0 ? Math.round((Number(item.count) / max) * 100) : 0
  }))
})

function visible(name) {
  return sections.value.includes(name)
}

function orderOf(name) {
  const index = order.value.indexOf(name)
  return index < 0 ? 99 : index
}

function isOverdue(node) {
  return node.status === 'PENDING' && node.daysUntilDue !== null && node.daysUntilDue < 0
}

async function loadOverview() {
  if (!hasPerm('report:read')) {
    return
  }
  errors.overview = ''
  errors.riskDist = ''
  try {
    const data = await api.reports.summary()
    summary.value = data
    riskDistribution.value = data.riskLevelDistribution || []
  } catch (e) {
    errors.overview = e.message
    errors.riskDist = e.message
  }
}

async function loadApprovals() {
  if (!hasPerm('approval:write')) {
    return
  }
  errors.approvals = ''
  try {
    const data = await api.approvals.pending(1, 8)
    approvals.total = data.total
    approvals.list = data.list || []
  } catch (e) {
    errors.approvals = e.message
  }
}

async function loadReviewQueue() {
  if (!isLegal.value || !hasPerm('review:read')) {
    return
  }
  errors.reviewQueue = ''
  try {
    const data = await api.reviews.pending(1, 8)
    reviewQueue.total = data.total
    reviewQueue.list = data.list || []
  } catch (e) {
    errors.reviewQueue = e.message
  }
}

async function loadContracts() {
  if (!hasPerm('contract:read')) {
    return
  }
  errors.contracts = ''
  try {
    const data = await api.contracts.list({ page: 1, size: 8 })
    contracts.total = data.total
    contracts.list = data.list || []
  } catch (e) {
    errors.contracts = e.message
  }
}

async function loadPerformance() {
  if (!hasPerm('performance:read')) {
    return
  }
  errors.performance = ''
  try {
    const data = await api.performance.ledger({ page: 1, size: 8, status: 'PENDING' })
    performance.total = data.total
    performance.list = data.list || []
  } catch (e) {
    errors.performance = e.message
  }
}

async function loadMessages() {
  if (!hasPerm('notify:read')) {
    return
  }
  errors.messages = ''
  try {
    const data = await api.notifications.list(1, 8, true)
    messages.total = data.total
    messages.list = data.list || []
  } catch (e) {
    errors.messages = e.message
  }
}

async function markRead(item) {
  try {
    await api.notifications.markRead(item.id)
    toast('已标记为已读', 'success')
    loadMessages()
  } catch (e) {
    toast(e.message, 'error')
  }
}

function drillRisk(level) {
  router.push({ path: '/contracts', query: { riskLevel: level } })
}

onMounted(() => {
  loadOverview()
  loadApprovals()
  loadReviewQueue()
  loadContracts()
  loadPerformance()
  loadMessages()
})
</script>

<style scoped>
.home-sections {
  display: flex;
  flex-direction: column;
}
</style>
