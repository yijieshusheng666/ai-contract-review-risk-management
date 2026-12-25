<template>
  <div>
    <div class="row" style="justify-content: space-between; margin-bottom: 8px">
      <span class="form-label">附件（{{ list.length }}）</span>
      <div v-if="canUpload" class="row">
        <select v-model="category" class="select select-sm">
          <option v-for="item in ATTACHMENT_CATEGORIES" :key="item.value" :value="item.value">
            {{ item.label }}
          </option>
        </select>
        <input ref="fileInput" type="file" style="display: none" @change="onFileChange" />
        <button class="btn btn-sm" :disabled="uploading" @click="pickFile">
          {{ uploading ? '上传中…' : '上传附件' }}
        </button>
      </div>
    </div>
    <div v-if="!list.length" class="empty">暂无附件</div>
    <div v-else class="table-wrap">
      <table class="table">
        <thead>
          <tr>
            <th>类别</th>
            <th>文件名</th>
            <th class="num">大小</th>
            <th>上传时间</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in list" :key="item.id">
            <td class="nowrap">{{ labelOf(ATTACHMENT_CATEGORIES, item.category) }}</td>
            <td>{{ item.fileName }}</td>
            <td class="num">{{ formatBytes(item.fileSize) }}</td>
            <td class="nowrap">{{ item.createdAt }}</td>
            <td class="nowrap">
              <button class="btn btn-sm" @click="downloadFile(item)">下载</button>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { api } from '../api'
import { ATTACHMENT_CATEGORIES, formatBytes, labelOf } from '../constants'
import { toast } from '../ui'

const props = defineProps({
  contractId: { type: Number, required: true },
  list: { type: Array, default: () => [] },
  canUpload: { type: Boolean, default: false }
})

const emit = defineEmits(['uploaded'])

const fileInput = ref(null)
const category = ref('ATTACHMENT')
const uploading = ref(false)

function pickFile() {
  if (fileInput.value) {
    fileInput.value.click()
  }
}

async function onFileChange(event) {
  const file = event.target.files && event.target.files[0]
  event.target.value = ''
  if (!file) {
    return
  }
  uploading.value = true
  try {
    const created = await api.contracts.uploadAttachment(props.contractId, file, category.value)
    toast('附件已上传：' + created.fileName, 'success')
    emit('uploaded', created)
  } catch (e) {
    toast(e.message, 'error')
  } finally {
    uploading.value = false
  }
}

async function downloadFile(item) {
  try {
    await api.attachments.download(item.id, item.fileName)
  } catch (e) {
    toast(e.message, 'error')
  }
}
</script>
