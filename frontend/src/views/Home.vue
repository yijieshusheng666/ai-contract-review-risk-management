<template>
  <div class="stack">
    <div v-if="errors.length" class="error-box">
      {{ errors.join('，') }} <button class="text-btn" @click="load">重新加载</button>
    </div>
    <div class="metrics">
      <router-link class="metric" :to="canRead ? '/contracts?status=APPROVING' : '/reports'">
        {{ canRead ? '待审批合同' : '合同总数'
        }}<b>{{ (canRead ? counts.APPROVING : summary.totalContracts) || 0 }}</b>
        <span>{{
          hasPerm('approval:write')
            ? '待我审批 ' + approvals.total + ' 份'
            : canRead
              ? '当前审批流程中'
              : '统计范围内'
        }}</span>
      </router-link>
      <router-link class="metric" :to="canRead ? '/contracts?riskLevel=HIGH' : '/reports'"
        >高风险预警<b>{{ high }}</b>
        <span :class="{ hot: high }">{{ high ? '需关注高风险合同' : '暂无高风险合同' }}</span>
      </router-link>
      <router-link class="metric" to="/reports"
        >本月签署金额<b :class="{ large: monthly.amount >= 100000000 }">{{ yuan(monthly.amount) }}</b>
        <span>{{ monthly.count }} 份合同</span>
      </router-link>
      <router-link v-if="hasPerm('performance:read')" class="metric" to="/performance?tab=fortnight"
        >即将到期节点<b>{{ due.fortnight || 0 }}</b
        ><span>未来 14 天内</span></router-link
      >
      <router-link v-else class="metric" to="/messages"
        >未读消息<b>{{ messages.total }}</b
        ><span>查看站内消息</span></router-link
      >
    </div>
    <div class="split-grid">
      <section class="sheet padded">
        <h2>
          <router-link :to="canRead ? '/contracts' : '/performance'">{{
            canRead ? '近期合同' : '近期履约节点'
          }}</router-link>
        </h2>
        <ContractTable v-if="contracts.length" :rows="contracts" compact />
        <div v-else-if="!canRead && nodes.length" class="table-wrap">
          <table class="data-table">
            <thead>
              <tr>
                <th>合同编号</th>
                <th>节点</th>
                <th>负责人</th>
                <th>计划日期</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="n in nodes" :key="n.id">
                <td>{{ n.contractNo }}</td>
                <td>{{ n.nodeName }}</td>
                <td>{{ n.ownerName }}</td>
                <td>{{ n.dueDate }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <div v-else class="empty">{{ busy ? '加载中…' : '暂无近期记录' }}</div>
      </section>
      <section class="sheet padded">
        <div class="task-head">
          <h2>风险预警与待办</h2>
          <button v-if="approvals.total > 8" class="text-btn muted" @click="nextBatch('approvals')">
            审批 {{ pages.approvals }}/{{ Math.ceil(approvals.total / 8) }} ›
          </button>
          <button v-if="reviews.total > 8" class="text-btn muted" @click="nextBatch('reviews')">
            复核 {{ pages.reviews }}/{{ Math.ceil(reviews.total / 8) }} ›
          </button>
        </div>
        <div class="tasks" ref="taskList" v-if="tasks.length">
          <router-link class="task" v-for="t in tasks" :key="t.key" :to="t.to" :class="t.level">
            <div>
              <div class="cut" :title="t.name">{{ t.name }}</div>
              <small>{{ t.date }} · {{ t.state }}</small>
            </div>
            <span class="icon" v-html="ICONS.next"></span>
          </router-link>
        </div>
        <div v-else class="empty">{{ busy ? '加载中…' : '当前没有待处理事项' }}</div>
      </section>
    </div>
  </div>
</template>
<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { api } from '../api'
import { ICONS } from '../icons'
import { hasPerm, hasAnyRole } from '../session'
import { yuan } from '../constants'
import ContractTable from '../components/ContractTable.vue'

const canRead = hasPerm('contract:read')
const contracts = ref([])
const nodes = ref([])
const approvals = ref({ list: [], total: 0 })
const reviews = ref({ list: [], total: 0 })
const messages = ref({ list: [], total: 0 })
const summary = ref({})
const due = ref({})
const counts = ref({})
const busy = ref(true)
const errors = ref([])
const high = computed(
  () => summary.value.riskLevelDistribution?.find((x) => x.riskLevel === 'HIGH')?.count || 0
)
const monthly = computed(
  () => summary.value.monthlySignAmount?.[new Date().getMonth()] || { amount: 0, count: 0 }
)
function relative(time) {
  const mins = (Date.now() - Date.parse((time || '').replace(' ', 'T'))) / 60000
  if (mins >= 0 && mins < 1) return '刚刚'
  if (mins >= 1 && mins < 60) return Math.floor(mins) + '分钟前'
  if (mins >= 60 && mins < 1440) return Math.floor(mins / 60) + '小时前'
  return time?.slice(0, 10) || '—'
}
const tasks = computed(() => [
  ...approvals.value.list.map((t) => ({
    key: 'a' + t.nodeId,
    name: t.contractNo + ' ' + t.title,
    date: relative(t.startedAt),
    state: '待审批',
    level: t.riskLevel,
    to: '/contracts/' + t.contractId + '?tab=approval'
  })),
  ...reviews.value.list.map((t) => ({
    key: 'r' + t.contractId,
    name: t.contractNo + ' ' + t.title,
    date: relative(t.updatedAt),
    state: '待复核',
    level: t.riskLevel,
    to: '/contracts/' + t.contractId + '?tab=review'
  })),
  ...nodes.value
    .filter((t) => t.daysUntilDue <= 14)
    .map((t) => ({
      key: 'n' + t.id,
      name: t.contractNo + ' ' + t.nodeName,
      date: t.dueDate,
      state: t.daysUntilDue < 0 ? '已逾期' : '即将到期',
      level: t.daysUntilDue < 0 ? 'HIGH' : 'MEDIUM',
      to: '/performance'
    })),
  ...messages.value.list.map((t) => ({
    key: 'm' + t.id,
    name: t.title,
    date: relative(t.createdAt),
    state: '未读',
    to: '/messages'
  }))
])
const pages = reactive({ approvals: 1, reviews: 1 })
const taskList = ref(null)
async function nextBatch(name) {
  const queue = name === 'approvals' ? approvals : reviews
  const page = pages[name] * 8 < queue.value.total ? pages[name] + 1 : 1
  try {
    queue.value = await api[name].pending(page, 8)
    pages[name] = page
    taskList.value?.scrollTo(0, 0)
  } catch (e) {
    errors.value = [e.message]
  }
}
async function load() {
  busy.value = true
  errors.value = []
  const take = (request, target, list = false) =>
    request
      .then((data) => {
        target.value = list ? data.list : data
      })
      .catch((e) => {
        if (!errors.value.includes(e.message)) errors.value.push(e.message)
      })
  await Promise.all([
    hasPerm('report:read') && take(api.reports.summary(), summary),
    canRead && take(api.contracts.list({ size: 5 }), contracts, true),
    canRead && take(api.contracts.counts({}), counts),
    hasPerm('approval:write') && take(api.approvals.pending(1, 8), approvals),
    hasAnyRole(['LEGAL_REVIEWER', 'LEGAL_DIRECTOR']) && take(api.reviews.pending(1, 8), reviews),
    hasPerm('notify:read') && take(api.notifications.list(1, 8, true), messages),
    hasPerm('performance:read') && take(api.performance.summary({}), due),
    hasPerm('performance:read') && take(api.performance.ledger({ size: 5, status: 'PENDING' }), nodes, true)
  ])
  busy.value = false
}
onMounted(load)
</script>
<style scoped>
h2 {
  margin-bottom: 20px;
}
.metric b.large {
  font-size: clamp(18px, 1.55vw, 26px);
}
.task-head {
  display: flex;
  align-items: baseline;
  gap: 8px;
}
.task-head h2 {
  margin-right: auto;
}
.task-head button {
  font-size: 11px;
}
.tasks {
  max-height: 276px;
  overflow-y: auto;
  scrollbar-width: thin;
}
.task {
  display: flex;
  align-items: center;
  gap: 10px;
  height: 69px;
  font-size: 12.5px;
  font-weight: 500;
  border-bottom: 1px solid var(--border);
}
.task:hover {
  background: var(--fill);
  text-decoration: none;
}
.task:last-child {
  border: none;
}
.task::before {
  content: '';
  width: 4px;
  height: 40px;
  background: #d5d5d1;
  border-radius: 3px;
}
.task.HIGH::before {
  background: #9f302e;
}
.task.MEDIUM::before {
  background: #e5b039;
}
.task > div {
  min-width: 0;
  flex: 1;
}
.task small {
  display: block;
  margin-top: 5px;
  font-size: 11px;
  color: var(--text-muted);
}
.task .icon {
  color: #777;
}
</style>
