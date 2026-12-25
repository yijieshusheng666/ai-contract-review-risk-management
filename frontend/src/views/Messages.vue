<template>
  <div>
    <div class="panel">
      <div class="panel-head">
        <span class="panel-title">站内消息（{{ total }}）</span>
        <label class="checkbox">
          <input v-model="unreadOnly" type="checkbox" @change="reload" />
          仅看未读
        </label>
      </div>
      <div class="panel-body tight">
        <div v-if="errorMessage" class="error-box" style="margin: 12px">{{ errorMessage }}</div>
        <div v-else-if="loading" class="empty">加载中…</div>
        <div v-else-if="!list.length" class="empty">暂无消息</div>
        <div v-else class="msg-list">
          <div v-for="item in list" :key="item.id" class="msg-item" :class="{ unread: !item.readAt }">
            <div class="msg-head">
              <span class="tag">{{ labelOf(NOTIFY_TYPES, item.type) }}</span>
              <span class="msg-title">{{ item.title }}</span>
              <span class="muted nowrap">{{ item.createdAt }}</span>
            </div>
            <div class="msg-content">{{ item.content }}</div>
            <div class="msg-actions">
              <button v-if="item.targetType === 'CONTRACT' && item.targetId" class="btn btn-sm" @click="openTarget(item)">
                查看合同
              </button>
              <button v-if="!item.readAt" class="btn btn-sm" @click="markRead(item)">标记已读</button>
              <span v-else class="muted">已读 {{ item.readAt }}</span>
            </div>
          </div>
        </div>
        <Pager :page="page" :size="size" :total="total" @change="onPageChange" @size="onSizeChange" />
      </div>
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import Pager from '../components/Pager.vue'
import { api } from '../api'
import { NOTIFY_TYPES, labelOf } from '../constants'
import { toast } from '../ui'

const router = useRouter()

const list = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const unreadOnly = ref(false)
const loading = ref(false)
const errorMessage = ref('')

async function load() {
  loading.value = true
  errorMessage.value = ''
  try {
    const data = await api.notifications.list(page.value, size.value, unreadOnly.value)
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

function reload() {
  page.value = 1
  load()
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

function openTarget(item) {
  router.push('/contracts/' + item.targetId)
}

async function markRead(item) {
  try {
    await api.notifications.markRead(item.id)
    item.readAt = new Date().toLocaleString('zh-CN', { hour12: false }).replace(/\//g, '-')
    toast('已标记为已读', 'success')
  } catch (e) {
    toast(e.message, 'error')
  }
}

onMounted(load)
</script>
