<template>
  <div class="chat-layout">
    <!-- 左侧：会话列表 -->
    <aside class="chat-side">
      <div class="chat-side-head">
        <span class="chat-side-title">分析会话</span>
        <button class="btn btn-primary btn-sm" :disabled="creating" @click="createSession">
          {{ creating ? '创建中…' : '+ 新会话' }}
        </button>
      </div>

      <div class="chat-session-list">
        <div v-if="loadingSessions" class="chat-side-empty">加载中…</div>
        <div v-else-if="!sessions.length" class="chat-side-empty">
          还没有会话<br />上传一份合同开始分析
        </div>
        <div
          v-for="item in sessions"
          :key="item.id"
          class="chat-session"
          :class="{ active: currentId === item.id }"
          @click="openSession(item.id)"
        >
          <div class="chat-session-title">{{ item.title }}</div>
          <div class="chat-session-meta">
            <span>{{ item.messageCount }} 条</span>
            <span>{{ shortTime(item.updatedAt) }}</span>
          </div>
          <div v-if="item.lastMessage" class="chat-session-last">{{ item.lastMessage }}</div>
          <button class="chat-session-del" title="删除会话" @click.stop="removeSession(item)">×</button>
        </div>
      </div>

      <div class="chat-side-foot">
        <div class="chat-foot-tip">
          会话仅自己可见，分析结果不写入正式合同数据。<br />
          需要正式审查报告请走合同登记 → 提交预审。
        </div>
      </div>
    </aside>

    <!-- 右侧：消息流 -->
    <section class="chat-main">
      <header class="chat-head">
        <div>
          <div class="chat-head-title">{{ current ? current.session.title : '合同智能分析' }}</div>
          <div class="chat-head-sub">
            <template v-if="current">
              共 {{ current.messages.length }} 条消息 ·
              创建于 {{ current.session.createdAt || '-' }}
            </template>
            <template v-else>
              上传 PDF / Word / 文本，就地跑规则库并给出风险清单
            </template>
          </div>
        </div>
        <div class="row">
          <button class="btn btn-sm" :disabled="!currentId" @click="reloadCurrent">刷新</button>
        </div>
      </header>

      <div
        ref="scrollBox"
        class="chat-body"
        :class="{ dragging }"
        @dragover.prevent="onDragOver"
        @dragleave.prevent="onDragLeave"
        @drop.prevent="onDrop"
      >
        <!-- 空态：大号拖拽区 -->
        <div v-if="!currentId" class="chat-empty">
          <div class="chat-empty-icon">📄</div>
          <div class="chat-empty-title">把合同拖到这里，或点击选择文件</div>
          <div class="chat-empty-desc">
            支持 PDF、DOCX、DOC、TXT、MD 及常见图片格式，单份不超过 50MB。
          </div>
          <button class="btn btn-primary" :disabled="uploading" @click="pickFile">
            {{ uploading ? '解析中…' : '选择合同文件' }}
          </button>
          <div class="chat-empty-note">
            图片与扫描件需要 OCR 服务；未配置时会明确提示无法识别文字，不会给出空结果。
          </div>
        </div>

        <template v-else>
          <div v-if="!current || !current.messages.length" class="chat-empty">
            <div class="chat-empty-icon">📎</div>
            <div class="chat-empty-title">这个会话还没有内容</div>
            <div class="chat-empty-desc">上传一份合同，或直接在下方输入问题。</div>
          </div>

          <div v-for="msg in messages" :key="msg.id" class="chat-msg" :class="'role-' + msg.role.toLowerCase()">
            <div class="chat-avatar">{{ msg.role === 'USER' ? '我' : 'AI' }}</div>
            <div class="chat-bubble-wrap">
              <!-- 用户文本 / 上传提示 -->
              <div v-if="msg.msgType === 'TEXT'" class="chat-bubble">
                <div class="chat-text">{{ msg.content }}</div>
                <div v-if="msg.attachment" class="chat-attach">
                  <span class="chat-attach-name">{{ msg.attachment.fileName }}</span>
                  <span class="tag" :class="statusClass(msg.attachment.extractStatus)">
                    {{ msg.attachment.extractStatusLabel }}
                  </span>
                  <span class="muted">
                    {{ formatSize(msg.attachment.fileSize) }}
                    <template v-if="msg.attachment.charCount">
                      · 抽取 {{ msg.attachment.charCount }} 字
                    </template>
                  </span>
                </div>
              </div>

              <!-- 分析结果 -->
              <div v-else-if="msg.msgType === 'ANALYSIS'" class="chat-bubble chat-bubble-analysis">
                <AnalysisCard :data="parseAnalysis(msg.content)" />
              </div>

              <!-- 解析失败 / 系统提示 -->
              <div v-else-if="msg.msgType === 'ERROR'" class="chat-bubble chat-bubble-error">
                <div class="chat-error-title">未能完成分析</div>
                <div class="chat-text">{{ msg.content }}</div>
                <div class="chat-error-tip">
                  可尝试：另存为可复制文本的 PDF、或转为 DOCX 后重新上传。
                </div>
              </div>

              <div v-else class="chat-bubble chat-bubble-notice">
                <div class="chat-text">{{ msg.content }}</div>
              </div>

              <div class="chat-time">{{ shortTime(msg.createdAt) }}</div>
            </div>
          </div>

          <div v-if="uploading" class="chat-msg role-assistant">
            <div class="chat-avatar">AI</div>
            <div class="chat-bubble-wrap">
              <div class="chat-bubble chat-bubble-pending">
                <span class="chat-dot"></span><span class="chat-dot"></span><span class="chat-dot"></span>
                正在解析并比对规则库…
              </div>
            </div>
          </div>
        </template>
      </div>

      <!-- 底部输入区 -->
      <footer class="chat-foot" :class="{ 'is-empty': !currentId }">
        <div class="chat-composer">
          <textarea
            v-model="draft"
            class="chat-input"
            :disabled="!currentId || sending"
            :placeholder="currentId ? '输入问题，例如：这份合同违约金比例是否过高？' : '先新建或选择一个会话'"
            rows="2"
            @keydown.ctrl.enter.prevent="sendText"
            @keydown.meta.enter.prevent="sendText"
          ></textarea>
        </div>
        <div class="chat-foot-bar">
          <span class="chat-foot-note">
            Ctrl / ⌘ + Enter 发送 · 拖拽文件到上方区域可直接上传
          </span>
          <div class="chat-actions">
            <button class="btn btn-sm" :disabled="!currentId || uploading" @click="pickFile">
              上传合同
            </button>
            <button
              class="btn btn-primary btn-sm"
              :disabled="!currentId || !draft.trim() || sending"
              @click="sendText"
            >
              {{ sending ? '发送中…' : '发送' }}
            </button>
          </div>
        </div>
      </footer>

      <input ref="fileInput" type="file" class="chat-file-input" :accept="ACCEPT" @change="onFileChange" />
    </section>
  </div>
</template>

<script setup>
import { computed, defineComponent, h, nextTick, onMounted, ref } from 'vue'
import { api, ApiError } from '../api'
import { toast } from '../ui'

const ACCEPT = '.pdf,.docx,.doc,.txt,.md,.markdown,.png,.jpg,.jpeg,.bmp,.gif,.webp,.tif,.tiff'

/* ---------- 分析结果卡片 ---------- */

const AnalysisCard = defineComponent({
  props: { data: { type: Object, default: null } },
  setup(props) {
    return () => {
      const d = props.data
      if (!d) {
        return h('div', { class: 'chat-text' }, '分析结果格式异常')
      }
      const levelClass = (level) =>
        level === 'HIGH' ? 'tag-danger' : level === 'MEDIUM' ? 'tag-warn' : 'tag-muted'
      const children = [
        h('div', { class: 'chat-analysis-head' }, [
          h('span', { class: 'chat-analysis-title' }, d.fileName),
          h(
            'span',
            {
              class: 'tag',
              style: { marginLeft: '8px' }
            },
            '规则分析'
          )
        ]),
        h('div', { class: 'chat-analysis-stats' }, [
          statItem('条款', d.clauseCount),
          statItem('风险', d.total, d.total > 0 ? 'is-danger' : ''),
          statItem('高', d.highCount, d.highCount > 0 ? 'is-high' : ''),
          statItem('中', d.mediumCount, d.mediumCount > 0 ? 'is-medium' : ''),
          statItem('低', d.lowCount, d.lowCount > 0 ? 'is-low' : '')
        ]),
        h('div', { class: 'chat-analysis-conclusion' }, d.conclusion)
      ]

      if (d.risks && d.risks.length) {
        children.push(
          h(
            'div',
            { class: 'chat-risk-list' },
            d.risks.map((risk) =>
              h('div', { class: 'chat-risk' }, [
                h('div', { class: 'chat-risk-head' }, [
                  h('span', { class: 'tag ' + levelClass(risk.riskLevel) }, risk.riskLevelLabel),
                  h('span', { class: 'chat-risk-clause' }, risk.clauseNo || '全文'),
                  h('span', { class: 'chat-risk-name' }, risk.ruleName)
                ]),
                risk.riskDesc ? h('div', { class: 'chat-risk-desc' }, risk.riskDesc) : null,
                risk.clauseText
                  ? h('div', { class: 'chat-risk-quote' }, '「' + truncate(risk.clauseText, 180) + '」')
                  : null,
                risk.suggestion
                  ? h('div', { class: 'chat-risk-suggest' }, [
                      h('span', { class: 'chat-risk-label' }, '修改建议'),
                      h('span', {}, risk.suggestion)
                    ])
                  : null,
                risk.legalBasis
                  ? h('div', { class: 'chat-risk-basis' }, [
                      h('span', { class: 'chat-risk-label' }, '法律依据'),
                      risk.basisUrl
                        ? h(
                            'a',
                            { href: risk.basisUrl, target: '_blank', rel: 'noopener' },
                            risk.legalBasis
                          )
                        : h('span', {}, risk.legalBasis)
                    ])
                  : null
              ])
            )
          )
        )
      }

      if (d.elements && d.elements.length) {
        children.push(
          h('div', { class: 'chat-elements' }, [
            h('div', { class: 'chat-risk-label', style: { marginBottom: '4px' } }, '关键要素'),
            ...d.elements.map((el) =>
              h('div', { class: 'chat-element' }, [
                h('span', { class: 'muted' }, el.clauseNo + ' · ' + el.elementType + '：'),
                h('span', {}, el.elementValue)
              ])
            )
          ])
        )
      }

      if (d.notices && d.notices.length) {
        children.push(
          h(
            'div',
            { class: 'chat-notices' },
            d.notices.map((n) => h('div', { class: 'chat-notice-item' }, '· ' + n))
          )
        )
      }

      return h('div', {}, children)
    }
  }
})

function statItem(label, value, extraClass) {
  return h('div', { class: 'chat-stat ' + (extraClass || '') }, [
    h('div', { class: 'chat-stat-value' }, String(value === undefined || value === null ? 0 : value)),
    h('div', { class: 'chat-stat-label' }, label)
  ])
}

/* ---------- 状态 ---------- */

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
  if (!content || !currentId.value || sending.value) {
    return
  }
  sending.value = true
  try {
    await api.chat.sendText(currentId.value, content)
    draft.value = ''
    await openSession(currentId.value)
    await loadSessions()
  } catch (e) {
    toast(errorMessage(e), 'error')
  } finally {
    sending.value = false
  }
}

function pickFile() {
  if (uploading.value) {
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
  if (uploading.value) {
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
    const hasError = detail.messages.some((m) => m.msgType === 'ERROR')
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

function statusClass(status) {
  if (status === 'SUCCESS') {
    return 'tag-strong'
  }
  if (status === 'FAILED' || status === 'UNSUPPORTED') {
    return 'tag-danger'
  }
  return 'tag-muted'
}

function formatSize(bytes) {
  if (!bytes) {
    return '0 KB'
  }
  if (bytes < 1024 * 1024) {
    return (bytes / 1024).toFixed(1) + ' KB'
  }
  return (bytes / 1024 / 1024).toFixed(2) + ' MB'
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

function truncate(text, max) {
  if (!text) {
    return ''
  }
  return text.length > max ? text.slice(0, max) + '…' : text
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
</script>

<style scoped>
.chat-layout {
  display: grid;
  grid-template-columns: 268px minmax(0, 1fr);
  gap: 16px;
  /* 顶栏 52 + 内容区上下 padding 20/28 = 100 */
  height: calc(100vh - 100px);
  min-height: 520px;
}

/* ---------- 左侧会话列表 ---------- */
.chat-side {
  display: flex;
  flex-direction: column;
  background: var(--panel);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-sm);
  overflow: hidden;
}

.chat-side-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 14px 12px;
  border-bottom: 1px solid var(--border);
}

.chat-side-title {
  font-weight: 600;
  color: var(--navy);
}

.chat-session-list {
  flex: 1;
  overflow-y: auto;
  padding: 8px;
}

.chat-side-empty {
  padding: 32px 12px;
  text-align: center;
  color: var(--text-muted);
  font-size: 13px;
  line-height: 1.8;
}

.chat-session {
  position: relative;
  padding: 10px 12px;
  border-radius: var(--radius);
  cursor: pointer;
  transition: background 0.15s;
  margin-bottom: 4px;
}

.chat-session:hover {
  background: var(--fill);
}

.chat-session.active {
  background: var(--accent-soft);
}

.chat-session.active::before {
  content: '';
  position: absolute;
  left: 0;
  top: 12px;
  bottom: 12px;
  width: 3px;
  border-radius: 2px;
  background: var(--accent);
}

.chat-session-title {
  font-size: 13px;
  font-weight: 500;
  color: var(--text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  padding-right: 18px;
}

.chat-session-meta {
  display: flex;
  gap: 8px;
  margin-top: 3px;
  font-size: 12px;
  color: var(--text-muted);
}

.chat-session-last {
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-muted);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.chat-session-del {
  position: absolute;
  top: 8px;
  right: 8px;
  width: 18px;
  height: 18px;
  border: none;
  border-radius: 50%;
  background: transparent;
  color: var(--text-muted);
  cursor: pointer;
  line-height: 1;
  font-size: 15px;
  opacity: 0;
  transition: opacity 0.15s;
}

.chat-session:hover .chat-session-del {
  opacity: 1;
}

.chat-session-del:hover {
  background: var(--danger-soft);
  color: var(--danger);
}

.chat-side-foot {
  padding: 10px 14px 12px;
  border-top: 1px solid var(--border);
}

.chat-foot-tip {
  font-size: 11.5px;
  line-height: 1.7;
  color: var(--text-muted);
}

/* ---------- 右侧主区 ---------- */
.chat-main {
  display: flex;
  flex-direction: column;
  background: var(--panel);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-sm);
  overflow: hidden;
  min-width: 0;
}

.chat-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  padding: 14px 18px;
  border-bottom: 1px solid var(--border);
}

.chat-head-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--navy);
}

.chat-head-sub {
  margin-top: 2px;
  font-size: 12px;
  color: var(--text-muted);
}

.chat-body {
  flex: 1;
  overflow-y: auto;
  padding: 18px;
  background: linear-gradient(180deg, #fbfefd 0%, #ffffff 120px);
  position: relative;
}

.chat-body.dragging {
  box-shadow: inset 0 0 0 2px var(--accent);
  background: var(--accent-soft);
}

/* 空态 */
.chat-empty {
  height: 100%;
  min-height: 320px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
  gap: 8px;
  padding: 24px;
}

.chat-empty-icon {
  font-size: 40px;
  line-height: 1;
  opacity: 0.85;
}

.chat-empty-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--navy);
}

.chat-empty-desc {
  font-size: 13px;
  color: var(--text-secondary);
  max-width: 420px;
}

.chat-empty-note {
  margin-top: 6px;
  font-size: 12px;
  color: var(--text-muted);
  max-width: 420px;
  line-height: 1.7;
}

/* 消息 */
.chat-msg {
  display: flex;
  gap: 10px;
  margin-bottom: 18px;
  align-items: flex-start;
}

.chat-msg.role-user {
  flex-direction: row-reverse;
}

.chat-avatar {
  flex: 0 0 30px;
  width: 30px;
  height: 30px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  font-weight: 600;
  background: var(--fill-strong);
  color: var(--accent-strong);
}

.chat-msg.role-user .chat-avatar {
  background: var(--navy);
  color: #fff;
}

.chat-bubble-wrap {
  max-width: min(720px, 84%);
  min-width: 0;
}

.chat-bubble {
  padding: 10px 14px;
  border-radius: var(--radius);
  background: var(--fill);
  font-size: 13.5px;
  line-height: 1.75;
  word-break: break-word;
}

.chat-msg.role-user .chat-bubble {
  background: var(--accent-soft);
}

.chat-bubble-analysis {
  background: #fff;
  border: 1px solid var(--border);
  padding: 14px 16px;
}

.chat-bubble-error {
  background: var(--danger-soft);
  border: 1px solid #f7d4d5;
}

.chat-bubble-notice {
  background: #fffdf3;
  border: 1px solid #f5ecc9;
}

.chat-bubble-pending {
  display: flex;
  align-items: center;
  gap: 5px;
  color: var(--text-secondary);
  font-size: 13px;
}

.chat-dot {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: var(--accent);
  animation: chat-blink 1.2s infinite ease-in-out;
}

.chat-dot:nth-child(2) {
  animation-delay: 0.18s;
}

.chat-dot:nth-child(3) {
  animation-delay: 0.36s;
  margin-right: 4px;
}

@keyframes chat-blink {
  0%,
  80%,
  100% {
    opacity: 0.25;
    transform: translateY(0);
  }
  40% {
    opacity: 1;
    transform: translateY(-2px);
  }
}

.chat-text {
  white-space: pre-wrap;
}

.chat-time {
  margin-top: 4px;
  font-size: 11.5px;
  color: var(--text-muted);
}

.chat-msg.role-user .chat-time {
  text-align: right;
}

/* 附件条 */
.chat-attach {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-top: 8px;
  padding-top: 8px;
  border-top: 1px dashed var(--border-strong);
  font-size: 12.5px;
}

.chat-attach-name {
  font-weight: 500;
}

/* 分析卡片 */
.chat-analysis-head {
  display: flex;
  align-items: center;
  margin-bottom: 10px;
}

.chat-analysis-title {
  font-weight: 600;
  color: var(--navy);
  font-size: 14px;
  word-break: break-all;
}

.chat-analysis-stats {
  display: flex;
  gap: 8px;
  margin-bottom: 12px;
  flex-wrap: wrap;
}

.chat-stat {
  flex: 1 1 60px;
  min-width: 62px;
  padding: 8px 10px;
  border-radius: var(--radius);
  background: var(--fill);
  text-align: center;
}

.chat-stat.is-danger {
  background: var(--danger-soft);
}

.chat-stat.is-high {
  background: #fdeeee;
}

.chat-stat.is-medium {
  background: #fff7e8;
}

.chat-stat.is-low {
  background: #eef5ff;
}

.chat-stat-value {
  font-size: 17px;
  font-weight: 700;
  color: var(--navy);
  line-height: 1.2;
}

.chat-stat-label {
  font-size: 11.5px;
  color: var(--text-muted);
}

.chat-analysis-conclusion {
  padding: 9px 12px;
  border-radius: var(--radius);
  background: var(--accent-soft);
  border-left: 3px solid var(--accent);
  font-size: 13px;
  color: var(--text);
  margin-bottom: 12px;
}

.chat-risk-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.chat-risk {
  padding: 10px 12px;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: #fcfefe;
}

.chat-risk-head {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  margin-bottom: 6px;
}

.chat-risk-clause {
  font-size: 12.5px;
  font-weight: 600;
  color: var(--navy);
}

.chat-risk-name {
  font-size: 13px;
  color: var(--text);
}

.chat-risk-desc {
  font-size: 13px;
  color: var(--text-secondary);
  margin-bottom: 5px;
}

.chat-risk-quote {
  font-size: 12.5px;
  color: var(--text-muted);
  padding: 6px 10px;
  background: var(--fill);
  border-radius: 6px;
  margin-bottom: 6px;
}

.chat-risk-label {
  display: inline-block;
  font-size: 11.5px;
  font-weight: 600;
  color: var(--accent-strong);
  margin-right: 6px;
}

.chat-risk-suggest,
.chat-risk-basis {
  font-size: 12.5px;
  color: var(--text-secondary);
  margin-top: 3px;
}

.chat-elements {
  margin-top: 12px;
  padding-top: 10px;
  border-top: 1px dashed var(--border-strong);
}

.chat-element {
  font-size: 12.5px;
  margin-bottom: 2px;
}

.chat-notices {
  margin-top: 12px;
  padding-top: 10px;
  border-top: 1px dashed var(--border-strong);
}

.chat-notice-item {
  font-size: 12px;
  color: var(--text-muted);
  line-height: 1.75;
}

.chat-error-title {
  font-weight: 600;
  color: var(--danger);
  margin-bottom: 4px;
}

.chat-error-tip {
  margin-top: 6px;
  font-size: 12px;
  color: var(--text-secondary);
}

/* ---------- 底部输入 ---------- */
.chat-foot {
  padding: 12px 18px 14px;
  border-top: 1px solid var(--border);
}

.chat-composer {
  display: flex;
  gap: 10px;
}

.chat-input {
  flex: 1;
  resize: none;
  padding: 10px 12px;
  border: 1px solid var(--border-strong);
  border-radius: var(--radius);
  font-family: inherit;
  font-size: 13.5px;
  line-height: 1.6;
  color: var(--text);
  background: #fff;
  outline: none;
  transition: border-color 0.15s, box-shadow 0.15s;
}

.chat-input:focus {
  border-color: var(--accent);
  box-shadow: 0 0 0 3px rgba(22, 194, 161, 0.12);
}

.chat-input:disabled {
  background: var(--fill);
  color: var(--text-muted);
}

/* 底部工具条：提示语在左，按钮在右，避免按钮竖排挤压输入框 */
.chat-foot-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 8px;
}

.chat-actions {
  display: flex;
  gap: 8px;
  flex: 0 0 auto;
}

.chat-foot-note {
  font-size: 11.5px;
  color: var(--text-muted);
}

.chat-file-input {
  display: none;
}
</style>
