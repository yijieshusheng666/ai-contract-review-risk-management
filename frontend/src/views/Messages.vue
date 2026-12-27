<template>
  <div class="inbox stack">
    <Teleport to="#page-actions">
      <button class="btn" :disabled="busy" @click="load()">
        <span class="icon" v-html="ICONS.refresh"></span>刷新消息
      </button>
    </Teleport>
    <section class="sheet toolbar">
      <div class="switcher segment">
        <button
          v-for="(name, i) in ['全部消息', '未读']"
          :key="name"
          :class="{ on: unreadOnly === !!i }"
          :aria-pressed="unreadOnly === !!i"
          :disabled="busy"
          @click="filter(!!i)"
        >
          {{ name }}<i>{{ i ? unread : all }}</i>
        </button>
      </div>
      <Pager
        v-if="total"
        :page="page"
        :size="size"
        :total="total"
        @change="paginate"
        @size="paginate(1, $event)"
      />
    </section>
    <div v-if="errorMessage" class="sheet empty" role="alert">
      {{ errorMessage }} <button class="link-btn" @click="load()">重试</button>
    </div>
    <div v-else-if="!current" class="sheet inbox-empty" role="status">
      <span class="icon" v-html="ICONS.messages"></span>
      <h2>{{ loading ? '正在加载消息…' : unreadOnly ? '没有未读消息' : '暂无站内消息' }}</h2>
      <button v-if="unreadOnly && !loading" class="link-btn" @click="filter(false)">查看全部消息</button>
      <span v-else-if="!loading" class="muted">审批通知、履约预警和周度通报将显示在这里。</span>
    </div>
    <ReaderSplit
      v-else
      ref="reader"
      list-label="消息列表"
      detail-label="消息详情"
      :reset-key="page + '-' + unreadOnly + '-' + size"
      :aria-busy="busy"
    >
      <template #rows>
        <button
          v-for="item in list"
          :key="item.id"
          class="reader-row"
          :aria-current="item.id === current.id"
          @click="select(item)"
        >
          <span class="inline muted">
            <span v-if="!item.readAt" class="unread-dot" aria-label="未读"></span>
            {{ labelOf(NOTIFY_TYPES, item.type) }}
            <time>{{ item.createdAt?.slice(5, 16) }}</time>
          </span>
          <strong :class="{ seen: item.readAt }">{{ item.title }}</strong>
          <span class="muted snippet">{{ item.content }}</span>
        </button>
      </template>
      <article :key="current.id" class="letter">
        <header>
          <div class="inline">
            <span class="pill" :class="tone">{{ labelOf(NOTIFY_TYPES, current.type) }}</span>
            <span class="muted">{{ current.createdAt }}</span>
          </div>
          <h2>{{ current.title }}</h2>
        </header>
        <div class="letter-text">{{ current.content }}</div>
        <footer class="inline">
          <span v-if="current.readAt" class="inline muted"
            ><span class="icon" v-html="ICONS.check"></span>已读 {{ current.readAt }}</span
          >
          <button v-else class="btn" :disabled="busy" @click="markRead(current)">
            <span class="icon" v-html="ICONS.check"></span>标记已读
          </button>
          <router-link v-if="target" class="btn btn-primary" :to="target.path"
            >{{ target.label }}<span class="icon" v-html="ICONS.next"></span
          ></router-link>
        </footer>
      </article>
    </ReaderSplit>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import ReaderSplit from '../components/ReaderSplit.vue'
import Pager from '../components/Pager.vue'
import { ICONS } from '../icons'
import { hasPerm } from '../session'
import { api } from '../api'
import { NOTIFY_TYPES, labelOf } from '../constants'
import { toast } from '../ui'

const list = ref([])
const all = ref(0)
const unread = ref(0)
const page = ref(1)
const size = ref(10)
const unreadOnly = ref(false)
const loading = ref(true)
const marking = ref(false)
const errorMessage = ref('')
const selectedId = ref(null)
const reader = ref(null)
const busy = computed(() => marking.value || loading.value)
const total = computed(() => (unreadOnly.value ? unread.value : all.value))
const current = computed(() => list.value.find((item) => item.id === selectedId.value) || list.value[0])
const tone = computed(
  () =>
    ({
      APPROVAL_TIMEOUT: 'HIGH',
      APPROVAL_REJECTED: 'HIGH',
      ALERT: 'MEDIUM',
      APPROVAL_ESCALATE: 'MEDIUM',
      ARCHIVE_READY: 'valid'
    })[current.value?.type] || 'status'
)
const target = computed(() => {
  const item = current.value
  const type = item?.targetType?.toLowerCase()
  if (type === 'contract' && item.targetId && hasPerm('contract:read')) {
    return { path: '/contracts/' + item.targetId, label: '查看合同' }
  }
  if (type === 'performance_node' && hasPerm('performance:read')) {
    return { path: '/performance', label: '前往履约台账' }
  }
  return null
})

async function load() {
  loading.value = true
  errorMessage.value = ''
  try {
    const [data, other] = await Promise.all([
      api.notifications.list(page.value, size.value, unreadOnly.value),
      api.notifications.list(1, 1, !unreadOnly.value)
    ])
    all.value = unreadOnly.value ? other.total : data.total
    unread.value = unreadOnly.value ? data.total : other.total
    const last = Math.max(1, Math.ceil(data.total / size.value))
    if (page.value > last) {
      page.value = last
      return await load()
    }
    list.value = data.list || []
  } catch (e) {
    errorMessage.value = e.message
  } finally {
    loading.value = false
  }
}

function select(item) {
  selectedId.value = item.id
  reader.value.open()
}
function filter(only) {
  if (busy.value || only === unreadOnly.value) return
  unreadOnly.value = only
  paginate(1)
}
function paginate(next, perPage = size.value) {
  if (busy.value) return
  selectedId.value = null
  size.value = perPage
  page.value = next
  load()
}
async function markRead(item) {
  if (busy.value) return
  marking.value = true
  try {
    await api.notifications.markRead(item.id)
    await load()
    if (unreadOnly.value && selectedId.value === item.id) reader.value?.back()
    toast('已标记为已读', 'success')
  } catch (e) {
    toast(e.message, 'error')
  } finally {
    marking.value = false
  }
}
onMounted(load)
</script>

<style scoped>
.inbox {
  height: max(490px, calc(100dvh - var(--head) - 2 * var(--inset)));
}
.inbox .page-line {
  min-height: auto;
  padding: 0;
  gap: 7px;
}
.inbox-empty {
  display: grid;
  justify-items: center;
  align-content: center;
  gap: 10px;
  min-height: 270px;
  text-align: center;
  padding: var(--gap);
}
.inbox-empty .icon {
  width: 28px;
  height: 28px;
  color: var(--text-muted);
}
.unread-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--ink);
}
time {
  margin-left: auto;
  font-variant-numeric: tabular-nums;
}
.reader-row strong.seen {
  font-weight: 400;
}
.snippet {
  white-space: nowrap;
  text-overflow: ellipsis;
  overflow: hidden;
}
.letter {
  overflow: auto;
  padding: var(--inset);
  overflow-wrap: anywhere;
}
.letter h2 {
  margin: 14px 0 20px;
  font-size: 20px;
}
.letter header .inline,
.letter footer span {
  font-size: 12px;
  gap: 8px;
}
.letter-text {
  border-block: 1px solid var(--line);
  padding: 24px 0;
  white-space: pre-wrap;
  font-size: 14px;
  line-height: 1.95;
}
.letter footer {
  margin-top: var(--gap);
  justify-content: space-between;
}
</style>
