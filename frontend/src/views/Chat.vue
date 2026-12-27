<template>
  <div
    class="stack analyzer"
    :class="{ dragging }"
    @dragover.prevent="onDragOver"
    @dragleave.self="onDragLeave"
    @drop.prevent="onDrop"
  >
    <Teleport to="#page-actions">
      <router-link class="engine" to="/model-settings">分析方式　企业规则库</router-link>
      <button v-if="writable" class="btn btn-primary" :disabled="uploading" @click="pickFile">
        <span class="icon" v-html="ICONS.upload"></span>{{ uploading ? '解析中…' : '上传合同' }}
      </button>
    </Teleport>
    <input ref="fileInput" hidden type="file" :accept="ACCEPT" @change="onFileChange" />
    <div class="sheet toolbar docbar">
      <div class="inline">
        <span class="icon" v-html="ICONS.contracts"></span>
        <b class="cut" :title="filename">{{ filename }}</b>
        <span class="muted" v-if="analysis"
          >{{ analysis.clauseCount }} 条 · {{ analysis.charCount }} 字 · 已完成解析</span
        >
        <span v-else-if="attachment" class="muted"
          >{{ attachment.extractStatusLabel }} · {{ formatBytes(attachment.fileSize) }}</span
        >
      </div>
      <div class="inline">
        <button class="btn" @click="drawer = true" :disabled="uploading || sending">切换文档</button>
        <button class="btn" v-if="analysis" @click="revision = true">生成修订清单</button>
      </div>
    </div>
    <div class="sheet dropzone" v-if="uploading || loadingSessions || (!currentId && !sessions.length)">
      <span class="icon" v-html="ICONS.contracts"></span>
      <h2>{{ uploading ? '正在提取合同条款…' : loadingSessions ? '正在加载文档…' : '将合同拖到这里' }}</h2>
      <template v-if="!uploading && !loadingSessions">
        <p class="muted">支持 PDF、Word、TXT 和 Markdown，单个文件不超过 50 MB。</p>
        <button v-if="writable" class="btn btn-primary" @click="pickFile">选择文件</button>
      </template>
    </div>
    <div v-else class="analysis-grid">
      <section class="sheet padded risk-table">
        <div class="inline">
          <h2>风险识别清单</h2>
          <span class="count">{{ risks.length }} 项风险</span>
        </div>
        <div class="inline chips">
          <button
            v-for="l in levels"
            :key="l.value"
            :class="[l.value, 'pill', { active: l.value === level }]"
            @click="level = l.value"
          >
            {{ l.label }}　{{ l.n }}
          </button>
        </div>
        <div v-if="!analysis" class="empty">
          <p>{{ attachment?.extractNote || '上传合同后可查看结构化风险清单' }}</p>
          <button v-if="writable" class="btn" @click="pickFile">选择文件</button>
        </div>
        <div v-else-if="!risks.length" class="empty">{{ analysis.conclusion }}</div>
        <div v-else class="table-wrap">
          <table class="data-table">
            <thead>
              <tr>
                <th>条款位置</th>
                <th>风险类型</th>
                <th>风险等级</th>
                <th>法律依据</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="r in visible" :key="r.index" :class="{ focus: selected === r.index }">
                <td>{{ r.clauseNo || '全文' }}</td>
                <td :title="r.ruleName">
                  <button class="text-btn" @click="choose(r)">{{ r.ruleName }}</button>
                </td>
                <td>
                  <span class="pill" :class="r.riskLevel">{{ riskText(r.riskLevel) }}</span>
                </td>
                <td :title="r.legalBasis">{{ r.legalBasis || '—' }}</td>
                <td>
                  <button
                    class="text-btn"
                    @click="() => { choose(r); preview = true }"
                  >
                    定位原文
                  </button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <details v-if="analysis">
          <summary>分析结论与提取要素</summary>
          <p>{{ analysis.conclusion }}</p>
          <p v-for="(item, i) in analysis.elements" :key="i">
            {{ item.clauseNo }} · {{ item.elementType }}　{{ item.elementValue }}
          </p>
          <p v-for="note in analysis.notices" :key="note" class="muted">{{ note }}</p>
        </details>
      </section>
      <section class="sheet discussion">
        <header>
          <h2>条文追问与核查</h2>
          <span class="muted">当前针对 · {{ selectedRisk?.clauseNo || '全文' }}</span>
        </header>
        <div ref="scrollBox" class="thread">
          <div v-for="m in thread" :key="m.id" class="bubble">
            <small>{{ m.role === 'USER' ? '用户提问' : '审查分析' }} · {{ shortTime(m.createdAt) }}</small>
            <div>{{ m.content }}</div>
          </div>
          <div v-if="selectedRisk" class="bubble finding">
            <small>审查分析 · 规则库匹配结果</small>
            <div class="inline">
              <span>{{ selectedRisk.clauseNo }}</span>
              <span v-if="selectedRisk.legalBasis">{{ selectedRisk.legalBasis }}</span>
            </div>
            <p>原文约定　{{ selectedRisk.clauseText || '未找到对应条款' }}</p>
            <b>风险说明</b>
            <p>{{ selectedRisk.riskDesc }}</p>
            <b>修订建议</b>
            <p>{{ selectedRisk.suggestion }}</p>
            <a
              v-if="/^https?:\/\//i.test(selectedRisk.basisUrl)"
              :href="selectedRisk.basisUrl"
              target="_blank"
              rel="noopener"
              >查看依据 ↗</a
            >
          </div>
          <div v-else class="muted">
            {{
              unmatched
                ? '当前文档的风险清单中未找到相关条款，请改用条款号或风险关键词。'
                : analysis?.conclusion || '暂未生成条款分析。'
            }}
          </div>
        </div>
        <form v-if="writable" @submit.prevent="sendText">
          <div class="search-field">
            <input
              aria-label="条文追问"
              placeholder="输入条款号或风险关键词，例如：违约金"
              v-model="draft"
              :disabled="!currentId || sending"
            />
            <button
              class="icon text-btn"
              aria-label="发送"
              :disabled="!draft.trim() || sending || !currentId"
              v-html="ICONS.send"
            ></button>
          </div>
        </form>
      </section>
    </div>
    <Modal :visible="drawer" title="切换文档" width="560px" @close="drawer = false">
      <div v-for="s in sessions" :key="s.id" class="doc-row">
        <button class="text-btn" @click="changeSession(s.id)">
          {{ s.title }}<br /><small class="muted">{{ shortTime(s.updatedAt) }}</small>
        </button>
        <button v-if="writable" class="text-btn hot" @click="removeSession(s)">删除</button>
      </div>
      <div v-if="!sessions.length" class="empty">暂无分析会话</div>
      <div v-if="documents.length > 1">
        <h3>本会话中的上传记录</h3>
        <button
          class="doc-row text-btn"
          v-for="d in documents"
          :key="d.id"
          @click="() => { docId = d.id; drawer = false }"
        >
          {{ d.attachment.fileName }}　{{ shortTime(d.createdAt) }}
        </button>
      </div>
      <template #footer>
        <button
          class="btn"
          @click="() => { loadSessions(); reloadCurrent() }"
        >
          刷新
        </button>
        <button
          v-if="writable"
          class="btn btn-primary"
          :disabled="creating"
          @click="() => { createSession(); drawer = false }"
        >
          新建会话
        </button>
      </template>
    </Modal>
    <Modal :visible="revision" title="修订清单" @close="revision = false">
      <div class="excerpt">{{ checklist }}</div>
      <template #footer><button class="btn btn-primary" @click="saveList">下载清单</button></template>
    </Modal>
    <Modal :visible="preview" :title="filename" @close="preview = false">
      <h3>{{ selectedRisk?.clauseNo }} · {{ selectedRisk?.ruleName }}</h3>
      <p class="excerpt">{{ selectedRisk?.clauseText || '缺失类风险没有可定位的条款原文。' }}</p>
      <details v-if="attachment?.preview">
        <summary>文件开头摘录</summary>
        {{ attachment.preview }}
      </details>
    </Modal>
  </div>
</template>
<script setup>
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { api, ApiError } from '../api'
import { toast } from '../ui'
import { hasPerm } from '../session'
import { ICONS } from '../icons'
import { formatBytes, RISK_LEVELS, riskText } from '../constants'
import Modal from '../components/Modal.vue'

const ACCEPT = '.pdf,.docx,.doc,.txt,.md,.markdown,.png,.jpg,.jpeg,.bmp,.gif,.webp,.tif,.tiff'
const writable = hasPerm('chat:write')
const drawer = ref(false),
  preview = ref(false),
  revision = ref(false),
  docId = ref(null)
const selected = ref(0),
  level = ref(''),
  unmatched = ref(false)
const documents = computed(() => messages.value.filter((m) => m.attachment))
const doc = computed(() => documents.value.find((m) => m.id === docId.value) || documents.value.at(-1))
const attachment = computed(() => doc.value?.attachment)
const filename = computed(() => attachment.value?.fileName || current.value?.session.title || '未选择文档')
const related = computed(() => {
  const start = doc.value ? messages.value.indexOf(doc.value) + 1 : 0
  const end = messages.value.findIndex((m, i) => i >= start && m.attachment)
  return messages.value.slice(start, end < 0 ? undefined : end)
})
const analysis = computed(() => parseAnalysis(related.value.find((m) => m.msgType === 'ANALYSIS')?.content))
const thread = computed(() => related.value.filter((m) => m.msgType !== 'ANALYSIS'))
const risks = computed(() => (analysis.value?.risks || []).map((r, index) => ({ ...r, index })))
const levels = computed(() => [
  { value: '', label: '全部', n: risks.value.length },
  ...RISK_LEVELS.map((l) => ({
    value: l.value,
    label: l.label + '风险',
    n: risks.value.filter((r) => r.riskLevel === l.value).length
  })).filter((l) => l.n)
])
const visible = computed(() => risks.value.filter((r) => !level.value || r.riskLevel === level.value))
const selectedRisk = computed(() => risks.value[selected.value])
const checklist = computed(() =>
  [
    filename.value,
    ...risks.value.map(
      (r, i) =>
        i +
        1 +
        '. ' +
        r.clauseNo +
        ' · ' +
        r.ruleName +
        '（' +
        riskText(r.riskLevel) +
        '）\n' +
        r.riskDesc +
        '\n修订建议　' +
        r.suggestion +
        '\n' +
        (r.legalBasis || '')
    ),
    ...(analysis.value?.notices || [])
  ].join('\n\n')
)
function saveList() {
  const url = URL.createObjectURL(new Blob([checklist.value], { type: 'text/plain;charset=utf-8' }))
  const a = document.createElement('a')
  a.href = url
  a.download = filename.value + '-修订清单.txt'
  a.click()
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}
function choose(r) {
  unmatched.value = false
  selected.value = r.index
  scrollToBottom()
}
function matchQuestion(text) {
  const words = text.replace(/\s/g, '').match(/.{2}/gu) || []
  const terms = [...words, ...(text.slice(1).match(/.{2}/gu) || [])]
  const ranked = risks.value
    .map((r) => {
      const source = [r.ruleName, r.clauseText, r.riskDesc, r.legalBasis].join(' ')
      const exact = r.clauseNo && text.includes(r.clauseNo) ? 1000 : 0
      return { r, score: exact + terms.filter((w) => source.includes(w)).length }
    })
    .sort((a, b) => b.score - a.score)
  selected.value = ranked[0]?.score ? ranked[0].r.index : -1
  unmatched.value = selected.value === -1
  level.value = ''
}
async function changeSession(id) {
  drawer.value = false
  docId.value = null
  draft.value = ''
  await openSession(id)
}
const sessions = ref([])
const current = ref(null)
const currentId = computed(() => (current.value ? current.value.session.id : null))
const messages = computed(() => (current.value ? current.value.messages : []))

const loadingSessions = ref(false)
const creating = ref(false)
const uploading = ref(false)
const sending = ref(false)
const dragging = ref(false)
const draft = ref('')
const scrollBox = ref(null)
const fileInput = ref(null)

/* ---------- 数据加载 ---------- */

async function loadSessions() {
  loadingSessions.value = true
  try {
    sessions.value = await api.chat.sessions()
  } catch (e) {
    toast(errorMessage(e), 'error')
  } finally {
    loadingSessions.value = false
  }
}

async function openSession(id) {
  try {
    current.value = await api.chat.session(id)
    await scrollToBottom()
  } catch (e) {
    toast(errorMessage(e), 'error')
    if (e instanceof ApiError && e.code === 40400) {
      current.value = null
      await loadSessions()
    }
  }
}

async function reloadCurrent() {
  if (!currentId.value) {
    await loadSessions()
    return
  }
  await openSession(currentId.value)
}

async function createSession() {
  creating.value = true
  try {
    const detail = await api.chat.createSession(null)
    current.value = detail
    draft.value = ''
    await loadSessions()
    await scrollToBottom()
  } catch (e) {
    toast(errorMessage(e), 'error')
  } finally {
    creating.value = false
  }
}

async function removeSession(item) {
  if (!window.confirm('删除会话「' + item.title + '」？消息与分析结果将一并清除，且不可恢复。')) {
    return
  }
  try {
    await api.chat.deleteSession(item.id)
    if (currentId.value === item.id) {
      current.value = null
      draft.value = ''
    }
    await loadSessions()
    toast('会话已删除', 'success')
  } catch (e) {
    toast(errorMessage(e), 'error')
  }
}

/* ---------- 发送与上传 ---------- */

async function sendText() {
  const content = draft.value.trim()
  if (doc.value && doc.value !== documents.value.at(-1)) {
    toast('旧文档仅可查看，请切换到本会话的最新文档后提问', 'error')
    return
  }
  if (!content || !currentId.value || sending.value) {
    return
  }
  sending.value = true
  try {
    const prefix = selectedRisk.value?.clauseNo === '全文' ? '' : selectedRisk.value?.clauseNo
    const question = prefix && !content.includes('第') ? prefix + ' · ' + content : content
    await api.chat.sendText(currentId.value, question)
    draft.value = ''
    await openSession(currentId.value)
    matchQuestion(question)
    await scrollToBottom()
    await loadSessions()
  } catch (e) {
    toast(errorMessage(e), 'error')
  } finally {
    sending.value = false
  }
}

function pickFile() {
  if (!writable || uploading.value) {
    return
  }
  if (fileInput.value) {
    fileInput.value.value = ''
    fileInput.value.click()
  }
}

function onFileChange(event) {
  const file = event.target.files && event.target.files[0]
  if (file) {
    upload(file)
  }
}

function onDragOver() {
  if (!uploading.value) {
    dragging.value = true
  }
}

function onDragLeave() {
  dragging.value = false
}

function onDrop(event) {
  dragging.value = false
  const file = event.dataTransfer && event.dataTransfer.files && event.dataTransfer.files[0]
  if (file) {
    upload(file)
  }
}

/**
 * 上传：没有当前会话时走"一次性分析"接口，由后端自动建会话
 * 这样用户打开页面就能直接拖文件，不需要先点新建
 */
async function upload(file) {
  if (!writable || uploading.value) {
    return
  }
  if (file.size > 50 * 1024 * 1024) {
    toast('文件超过 50MB，请压缩后重试', 'error')
    return
  }
  uploading.value = true
  try {
    const detail = currentId.value
      ? await api.chat.upload(currentId.value, file)
      : await api.chat.analyzeDirectly(file)
    current.value = detail
    await loadSessions()
    await scrollToBottom()
    docId.value = null
    const hasError = detail.messages.at(-1)?.msgType === 'ERROR'
    if (hasError) {
      toast('文件已保存，但未能解析出文本', 'error')
    } else {
      toast('分析完成', 'success')
    }
  } catch (e) {
    toast(errorMessage(e), 'error')
  } finally {
    uploading.value = false
    if (fileInput.value) {
      fileInput.value.value = ''
    }
  }
}

/* ---------- 工具 ---------- */

async function scrollToBottom() {
  await nextTick()
  const box = scrollBox.value
  if (box) {
    box.scrollTop = box.scrollHeight
  }
}

function parseAnalysis(content) {
  try {
    return JSON.parse(content)
  } catch (e) {
    return null
  }
}

function shortTime(value) {
  if (!value) {
    return ''
  }
  // 后端返回 yyyy-MM-dd HH:mm:ss，列表里只留 月-日 时:分
  const text = String(value)
  const match = text.match(/\d{4}-(\d{2})-(\d{2})[ T](\d{2}):(\d{2})/)
  if (match) {
    return match[1] + '-' + match[2] + ' ' + match[3] + ':' + match[4]
  }
  return text
}

function errorMessage(e) {
  if (e instanceof ApiError) {
    return e.message
  }
  return (e && e.message) || '操作失败'
}

onMounted(async () => {
  await loadSessions()
  if (sessions.value.length) {
    await openSession(sessions.value[0].id)
  }
})

watch(
  () => doc.value?.id,
  () => {
    level.value = ''
    selected.value = 0
    unmatched.value = false
    const last = thread.value.at(-1)
    if (last?.role === 'USER') matchQuestion(last.content)
  }
)
watch(level, () => {
  if (level.value && visible.value.length) choose(visible.value[0])
})
</script>
<style scoped>
.engine {
  font-size: 11px;
  border: 1px solid var(--line);
  background: #f8f8f6;
  padding: 2px 7px;
  border-radius: 5px;
}
.analyzer {
  min-height: calc(100dvh - var(--head) - 2 * var(--inset));
}
.dragging {
  outline: 2px dashed #777;
  outline-offset: 4px;
}
.docbar {
  min-height: 62px;
  padding: 12px 17px;
}
.docbar b {
  font-size: 14px;
  max-width: 42vw;
}
.docbar .icon {
  width: 19px;
  height: 19px;
}
.dropzone {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  min-height: 340px;
  flex: 1;
  text-align: center;
  padding: 25px;
}
.dropzone .icon {
  width: 40px;
  height: 40px;
  margin-bottom: 18px;
}
.analysis-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.14fr) minmax(0, 1fr);
  gap: var(--gap);
}
.analysis-grid > .sheet {
  height: max(410px, calc(100dvh - var(--head) - 2 * var(--inset) - 62px - var(--gap)));
}
.risk-table,
.thread {
  overflow: auto;
  scrollbar-width: thin;
}
.chips {
  margin: 10px 0 14px;
  gap: 7px;
}
.chips button {
  border: 0;
  border-radius: 18px;
  padding: 3px 12px;
  font-size: 12px;
}
.chips .active {
  background: #313132;
  color: white;
}
.data-table {
  table-layout: fixed;
  min-width: 430px;
}
.data-table :is(td, th) {
  overflow: hidden;
  text-overflow: ellipsis;
  padding-inline: 7px;
}
.data-table th:nth-child(1),
.data-table th:nth-child(3),
.data-table th:nth-child(5) {
  width: 16%;
}
.data-table td button {
  max-width: 100%;
  text-overflow: ellipsis;
  overflow: hidden;
  vertical-align: middle;
}
.data-table td:nth-child(4) {
  font-size: 11.5px;
}
.focus td {
  background: #fbfbf9;
}
details {
  margin-top: 20px;
}
summary {
  cursor: pointer;
  color: var(--text-secondary);
}
.discussion {
  display: flex;
  flex-direction: column;
}
.discussion header {
  padding: var(--gap) var(--gap) 15px;
}
.thread {
  padding: 0 var(--gap);
  flex: 1;
}
.bubble {
  background: #f6f6f4;
  font-size: 12.5px;
  border-radius: 7px;
  margin-bottom: 12px;
  padding: 11px 14px;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
.bubble small {
  display: block;
  color: #636360;
  margin-bottom: 4px;
}
.bubble p {
  margin: 5px 0 11px;
}
.bubble .inline {
  gap: 6px;
}
.bubble span {
  border-radius: 4px;
  padding: 1px 6px;
  border: 1px solid #dadad6;
  font-size: 11px;
}
.discussion form {
  border-top: 1px solid var(--line);
  padding: 14px;
}
.search-field {
  width: 100%;
  height: 36px;
}
.search-field .icon {
  width: 17px;
  height: 17px;
  color: #333;
}
.doc-row {
  width: 100%;
  display: flex;
  justify-content: space-between;
  gap: 8px;
  border-bottom: 1px solid var(--line);
  padding: 10px 0;
}
.doc-row button {
  text-align: left;
  overflow-wrap: anywhere;
}
.excerpt {
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
@media (max-width: 1080px) {
  .analysis-grid {
    grid-template-columns: minmax(0, 1fr);
  }
  .analysis-grid .risk-table {
    height: auto;
    max-height: 65vh;
  }
  .analysis-grid .discussion {
    height: 510px;
  }
  .data-table {
    min-width: 0;
  }
  .data-table :is(th, td) {
    padding-inline: 4px;
    font-size: 12px;
  }
  .data-table th:nth-child(1),
  .data-table th:nth-child(3),
  .data-table th:nth-child(5) {
    width: 21%;
  }
  .data-table th:nth-child(4),
  .data-table td:nth-child(4) {
    display: none;
  }
  .docbar b {
    max-width: 65vw;
  }
}
</style>
