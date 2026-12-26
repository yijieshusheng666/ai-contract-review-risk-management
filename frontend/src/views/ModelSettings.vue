<template>
  <div>
    <!-- 概览条 -->
    <div class="panel">
      <div class="panel-head">
        <span class="panel-title">我的模型配置</span>
        <div class="row">
          <button class="btn btn-sm" @click="load">刷新</button>
          <button class="btn btn-primary btn-sm" @click="openCreate">添加模型</button>
        </div>
      </div>
      <div class="panel-body">
        <div class="llm-status" :class="activeConfig ? 'is-on' : 'is-off'">
          <div class="llm-status-dot"></div>
          <div class="llm-status-text">
            <template v-if="activeConfig">
              <strong>你的语义审查已启用</strong>
              <span class="muted">
                · 当前模型 {{ activeConfig.model }}（{{ activeConfig.name }}）
                <template v-if="activeConfig.verifyStatus === 'SUCCESS'">· 连接正常</template>
                <template v-else-if="activeConfig.verifyStatus === 'FAILED'">· 最近一次连接失败</template>
                <template v-else>· 尚未验证连接</template>
              </span>
            </template>
            <template v-else>
              <strong>你还没有启用模型</strong>
              <span class="muted">
                · 配置后你用 AI 审查合同时才会调用模型；未配置时降级为规则审查，报告会标注「审查模型：未启用（规则审查）」
              </span>
            </template>
          </div>
        </div>
        <div class="muted llm-note">
          <div>
            <strong>配置只属于你自己。</strong>每位用户各自维护自己的 API Key，互相不可见，也不会影响他人。
            审查任务由谁触发，就用谁的模型配置执行。
          </div>
          <div style="margin-top: 6px">
            接口需兼容 OpenAI 协议（<code>POST {地址}/chat/completions</code>）。
            API Key 仅保存在服务端并用于发起请求，界面与接口返回一律脱敏。
          </div>
        </div>
      </div>
    </div>

    <!-- 配置列表 -->
    <div class="panel">
      <div class="panel-head">
        <span class="panel-title">已配置模型（{{ configs.length }}）</span>
      </div>
      <div class="panel-body tight">
        <div v-if="loading" class="empty">加载中…</div>
        <div v-else-if="!configs.length" class="empty">
          还没有配置模型。点击右上角「添加模型」，填入接口地址、API Key 与模型名称即可启用 AI 审查。
        </div>
        <div v-else class="llm-list">
          <div v-for="item in configs" :key="item.id" class="llm-card" :class="{ 'is-active': item.enabled }">
            <div class="llm-card-head">
              <div class="llm-card-title">
                <span class="llm-card-name">{{ item.name }}</span>
                <span v-if="item.enabled" class="tag tag-strong">生效中</span>
                <span class="tag" :class="verifyClass(item.verifyStatus)">{{ item.verifyStatusLabel }}</span>
              </div>
              <div class="row">
                <button class="btn btn-sm" :disabled="busyId === item.id" @click="testConnection(item)">
                  {{ busyId === item.id ? '测试中…' : '测试连接' }}
                </button>
                <button v-if="!item.enabled" class="btn btn-sm btn-primary" @click="enable(item)">
                  设为启用
                </button>
                <button v-else class="btn btn-sm" @click="disable(item)">停用</button>
                <button class="btn btn-sm" @click="openEdit(item)">编辑</button>
                <button class="btn btn-sm btn-plain" :disabled="item.enabled" @click="remove(item)">
                  删除
                </button>
              </div>
            </div>

            <div class="llm-card-body">
              <div class="llm-field">
                <span class="llm-label">供应商</span>
                <span>{{ item.providerLabel }}</span>
              </div>
              <div class="llm-field">
                <span class="llm-label">模型名称</span>
                <code>{{ item.model }}</code>
              </div>
              <div class="llm-field llm-field-wide">
                <span class="llm-label">接口地址</span>
                <code class="llm-url">{{ item.baseUrl }}</code>
              </div>
              <div class="llm-field">
                <span class="llm-label">API Key</span>
                <code>{{ item.apiKeyMasked || '未配置' }}</code>
              </div>
              <div class="llm-field">
                <span class="llm-label">高级参数</span>
                <span class="muted">
                  温度 {{ item.temperature }} · 最大 {{ item.maxTokens }} tokens · 超时
                  {{ Math.round(item.timeoutMs / 1000) }}s
                  <template v-if="!item.jsonMode"> · JSON 模式关</template>
                </span>
              </div>
            </div>

            <div v-if="item.verifyNote" class="llm-verify" :class="verifyClass(item.verifyStatus)">
              <span class="llm-verify-label">最近验证</span>
              <span>{{ item.verifyNote }}</span>
              <span v-if="item.verifiedAt" class="muted">（{{ item.verifiedAt }}）</span>
            </div>
          </div>
        </div>
      </div>
    </div>

    <!-- 添加 / 编辑弹窗 -->
    <Modal :visible="dialogVisible" :title="form.id ? '编辑模型' : '添加模型'" width="620px" @close="closeDialog">
      <div class="form-item">
        <label class="form-label">供应商（仅支持 OpenAI 兼容协议 API）</label>
        <select v-model="form.provider" class="select" @change="onProviderChange">
          <option v-for="p in providers" :key="p.code" :value="p.code">{{ p.label }}</option>
        </select>
        <div v-if="currentProvider && currentProvider.hint" class="form-hint">
          {{ currentProvider.hint }}
        </div>
      </div>

      <div class="form-item">
        <label class="form-label">接口地址</label>
        <input
          v-model.trim="form.baseUrl"
          class="input"
          placeholder="https://api.example.com/v1/chat/completions"
        />
        <div class="form-hint">可填到 <code>/v1</code>，也可填完整的 <code>/chat/completions</code>，系统会自动补全。</div>
      </div>

      <div class="form-item">
        <label class="form-label">API Key</label>
        <div class="llm-key-row">
          <input
            v-model.trim="form.apiKey"
            class="input"
            :type="showKey ? 'text' : 'password'"
            :placeholder="form.id ? '留空表示不修改现有 Key' : '输入你的 API Key'"
            autocomplete="off"
          />
          <button class="btn btn-sm" type="button" @click="showKey = !showKey">
            {{ showKey ? '隐藏' : '显示' }}
          </button>
        </div>
        <div v-if="form.id" class="form-hint">接口地址不变时可留空沿用已保存的 Key。变更地址须重新输入。</div>
      </div>

      <div class="form-item">
        <label class="form-label">模型名称</label>
        <input v-model.trim="form.model" class="input" placeholder="输入模型参数值，例如 gpt-4o 或 openai/gpt-4o" />
      </div>

      <div class="form-item">
        <label class="form-label">配置名称<span class="form-optional">选填</span></label>
        <input v-model.trim="form.name" class="input" placeholder="用于区分环境，例如 生产环境-GPT4o" />
        <div class="form-hint">不填则默认用模型名称。</div>
      </div>

      <!-- 高级配置 -->
      <div class="llm-advanced">
        <button class="llm-advanced-toggle" type="button" @click="advancedOpen = !advancedOpen">
          <span>{{ advancedOpen ? '▾' : '▸' }}</span> 高级配置
        </button>
        <div v-if="advancedOpen" class="llm-advanced-body">
          <div class="grid-3">
            <div class="form-item">
              <label class="form-label">温度</label>
              <input v-model.number="form.temperature" class="input" type="number" step="0.1" min="0" max="2" />
              <div class="form-hint">审查场景建议 0，保证结果可复现</div>
            </div>
            <div class="form-item">
              <label class="form-label">最大 tokens</label>
              <input v-model.number="form.maxTokens" class="input" type="number" min="64" step="64" />
            </div>
            <div class="form-item">
              <label class="form-label">超时（毫秒）</label>
              <input v-model.number="form.timeoutMs" class="input" type="number" min="3000" step="1000" />
            </div>
          </div>
          <label class="checkbox">
            <input v-model="form.jsonMode" type="checkbox" />
            发送 <code>response_format: {"type":"json_object"}</code>
          </label>
          <div class="form-hint">
            部分兼容实现不支持该参数，接口报 400 时可尝试关闭；关闭后仍会按 JSON 解析模型输出。
          </div>
        </div>
      </div>

      <div v-if="testResult" class="llm-test-result" :class="testResult.success ? 'ok' : 'fail'">
        <div class="llm-test-head">
          <strong>{{ testResult.success ? '连接成功' : '连接失败' }}</strong>
          <span class="muted">耗时 {{ testResult.latencyMs }}ms</span>
        </div>
        <div class="llm-test-msg">{{ testResult.message }}</div>
      </div>

      <template #footer>
        <button class="btn btn-plain" @click="closeDialog">取消</button>
        <button class="btn" :disabled="testing" @click="testDraft">
          {{ testing ? '测试中…' : '测试连接' }}
        </button>
        <button class="btn btn-primary" :disabled="saving" @click="save">
          {{ saving ? '保存中…' : '保存' }}
        </button>
      </template>
    </Modal>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { api } from '../api'
import { toast } from '../ui'
import Modal from '../components/Modal.vue'

const configs = ref([])
const providers = ref([])
const loading = ref(false)
const busyId = ref(null)

const dialogVisible = ref(false)
const advancedOpen = ref(false)
const showKey = ref(false)
const saving = ref(false)
const testing = ref(false)
const testResult = ref(null)

function emptyForm() {
  return {
    id: null,
    name: '',
    provider: 'custom',
    baseUrl: '',
    apiKey: '',
    model: '',
    temperature: 0,
    maxTokens: 2048,
    timeoutMs: 60000,
    jsonMode: true
  }
}

const form = ref(emptyForm())

const activeConfig = computed(() => configs.value.find((c) => c.enabled) || null)
const currentProvider = computed(() => providers.value.find((p) => p.code === form.value.provider) || null)

async function load() {
  loading.value = true
  try {
    const [list, provs] = await Promise.all([api.llmConfigs.list(), api.llmConfigs.providers()])
    configs.value = list || []
    providers.value = provs || []
  } catch (e) {
    toast(e.message, 'error')
  } finally {
    loading.value = false
  }
}

function openCreate() {
  form.value = emptyForm()
  // 默认选中"自定义"，若已有配置则沿用上次的供应商方便复用
  const last = configs.value[0]
  if (last) {
    form.value.provider = last.provider
  }
  advancedOpen.value = false
  showKey.value = false
  testResult.value = null
  dialogVisible.value = true
}

function openEdit(item) {
  form.value = {
    id: item.id,
    name: item.name,
    provider: item.provider,
    baseUrl: item.baseUrl,
    // 编辑时不回填真实 Key，留空即表示沿用
    apiKey: '',
    model: item.model,
    temperature: item.temperature,
    maxTokens: item.maxTokens,
    timeoutMs: item.timeoutMs,
    jsonMode: item.jsonMode
  }
  advancedOpen.value = true
  showKey.value = false
  testResult.value = null
  dialogVisible.value = true
}

function closeDialog() {
  dialogVisible.value = false
  testResult.value = null
}

function onProviderChange() {
  const provider = currentProvider.value
  if (!provider) {
    return
  }
  // 切换供应商时用预设填充，避免用户手填地址出错；自定义则清空
  if (provider.code === 'custom') {
    form.value.baseUrl = ''
    form.value.model = ''
  } else {
    form.value.baseUrl = provider.defaultBaseUrl
    form.value.model = provider.defaultModel
  }
}

function payloadOf(source) {
  return {
    name: source.name,
    provider: source.provider,
    baseUrl: source.baseUrl,
    apiKey: source.apiKey,
    model: source.model,
    temperature: source.temperature,
    maxTokens: source.maxTokens,
    timeoutMs: source.timeoutMs,
    jsonMode: source.jsonMode
  }
}

function validate() {
  if (!form.value.baseUrl) {
    toast('请填写接口地址', 'error')
    return false
  }
  if (!form.value.model) {
    toast('请填写模型名称', 'error')
    return false
  }
  if (!form.value.id && !form.value.apiKey) {
    toast('请填写 API Key', 'error')
    return false
  }
  return true
}

async function save() {
  if (!validate() || saving.value) {
    return
  }
  saving.value = true
  try {
    if (form.value.id) {
      await api.llmConfigs.update(form.value.id, payloadOf(form.value))
    } else {
      await api.llmConfigs.create(payloadOf(form.value))
    }
    toast('模型配置已保存', 'success')
    closeDialog()
    await load()
  } catch (e) {
    toast(e.message, 'error')
  } finally {
    saving.value = false
  }
}

/** 弹窗内测试：先保存再测试，未保存的配置也能验证（新增时用临时保存的策略） */
async function testDraft() {
  if (!validate() || testing.value) {
    return
  }
  testing.value = true
  testResult.value = null
  try {
    let id = form.value.id
    if (!id) {
      const created = await api.llmConfigs.create(payloadOf(form.value))
      id = created.id
      form.value.id = id
      await load()
    } else {
      await api.llmConfigs.update(id, payloadOf(form.value))
    }
    testResult.value = await api.llmConfigs.test(id)
    await load()
    toast(testResult.value.success ? '连接成功' : '连接失败，详见提示', testResult.value.success ? 'success' : 'error')
  } catch (e) {
    testResult.value = { success: false, message: e.message, latencyMs: 0 }
  } finally {
    testing.value = false
  }
}

async function testConnection(item) {
  busyId.value = item.id
  try {
    const result = await api.llmConfigs.test(item.id)
    toast(result.success ? '连接成功：' + result.message : '连接失败：' + result.message,
      result.success ? 'success' : 'error')
    await load()
  } catch (e) {
    toast(e.message, 'error')
  } finally {
    busyId.value = null
  }
}

async function enable(item) {
  try {
    await api.llmConfigs.enable(item.id)
    toast('已启用「' + item.name + '」，语义审查将使用该模型', 'success')
    await load()
  } catch (e) {
    toast(e.message, 'error')
  }
}

async function disable(item) {
  try {
    await api.llmConfigs.disable(item.id)
    toast('已停用，审查将降级为规则审查', 'success')
    await load()
  } catch (e) {
    toast(e.message, 'error')
  }
}

async function remove(item) {
  if (!window.confirm('删除配置「' + item.name + '」？此操作不可恢复。')) {
    return
  }
  try {
    await api.llmConfigs.remove(item.id)
    toast('配置已删除', 'success')
    await load()
  } catch (e) {
    toast(e.message, 'error')
  }
}

function verifyClass(status) {
  if (status === 'SUCCESS') {
    return 'tag-strong'
  }
  if (status === 'FAILED') {
    return 'tag-danger'
  }
  return 'tag-muted'
}

onMounted(load)
</script>

<style scoped>
.llm-status {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 12px 14px;
  border-radius: var(--radius);
  font-size: 13px;
  line-height: 1.7;
}

.llm-status.is-on {
  background: var(--accent-soft);
  border-left: 3px solid var(--accent);
}

.llm-status.is-off {
  background: #fffdf3;
  border-left: 3px solid #e8b53f;
}

.llm-status-dot {
  flex: 0 0 8px;
  width: 8px;
  height: 8px;
  border-radius: 50%;
  margin-top: 7px;
  background: var(--text-muted);
}

.llm-status.is-on .llm-status-dot {
  background: var(--accent);
  box-shadow: 0 0 0 3px rgba(22, 194, 161, 0.18);
}

.llm-status.is-off .llm-status-dot {
  background: #e8b53f;
  box-shadow: 0 0 0 3px rgba(232, 181, 63, 0.18);
}

.llm-note {
  margin-top: 10px;
  padding: 10px 14px;
  font-size: 12.5px;
  line-height: 1.8;
  background: var(--fill);
  border-radius: var(--radius);
}

.llm-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 12px;
}

.llm-card {
  border: 1px solid var(--border);
  border-radius: var(--radius);
  padding: 14px 16px;
  background: #fdfefe;
  transition: border-color 0.15s, box-shadow 0.15s;
}

.llm-card:hover {
  border-color: var(--border-strong);
  box-shadow: var(--shadow-sm);
}

.llm-card.is-active {
  border-color: var(--accent);
  background: #fbfefd;
}

.llm-card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 10px;
}

.llm-card-title {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.llm-card-name {
  font-weight: 600;
  color: var(--navy);
  font-size: 14px;
}

.llm-card-body {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 6px 20px;
  font-size: 12.5px;
}

.llm-field {
  display: flex;
  gap: 6px;
  align-items: baseline;
  min-width: 0;
}

.llm-field-wide {
  grid-column: 1 / -1;
}

.llm-label {
  flex: 0 0 62px;
  color: var(--text-muted);
  font-size: 12px;
}

.llm-field code,
.llm-url {
  background: var(--fill);
  padding: 1px 6px;
  border-radius: 4px;
  font-size: 12px;
  word-break: break-all;
  color: var(--text-secondary);
}

.llm-verify {
  margin-top: 10px;
  padding: 7px 10px;
  border-radius: 6px;
  font-size: 12px;
  line-height: 1.7;
  background: var(--fill);
  color: var(--text-secondary);
}

.llm-verify.tag-danger,
.llm-verify.tag-strong {
  /* 覆盖 tag 的胶囊样式，验证条需要整块底色 */
  border: none;
  background: var(--danger-soft);
  color: #a32a2e;
  white-space: normal;
  line-height: 1.7;
  padding: 7px 10px;
}

.llm-verify.tag-strong {
  background: var(--accent-soft);
  color: var(--accent-strong);
}

.llm-verify-label {
  font-weight: 600;
  margin-right: 6px;
}

.llm-key-row {
  display: flex;
  gap: 8px;
}

.llm-key-row .input {
  flex: 1;
}

.llm-advanced {
  margin-top: 4px;
  padding-top: 10px;
  border-top: 1px dashed var(--border-strong);
}

.llm-advanced-toggle {
  border: none;
  background: transparent;
  color: var(--accent-strong);
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  padding: 0;
  font-family: inherit;
}

.llm-advanced-body {
  margin-top: 10px;
}

.form-hint {
  margin-top: 4px;
  font-size: 11.5px;
  color: var(--text-muted);
  line-height: 1.6;
}

.form-optional {
  margin-left: 6px;
  font-size: 11px;
  font-weight: 400;
  color: var(--text-muted);
}

.llm-test-result {
  margin-top: 12px;
  padding: 10px 12px;
  border-radius: var(--radius);
  font-size: 12.5px;
  line-height: 1.7;
}

.llm-test-result.ok {
  background: var(--accent-soft);
  border-left: 3px solid var(--accent);
}

.llm-test-result.fail {
  background: var(--danger-soft);
  border-left: 3px solid var(--danger);
}

.llm-test-head {
  display: flex;
  gap: 8px;
  align-items: baseline;
  margin-bottom: 3px;
}

.llm-test-msg {
  color: var(--text-secondary);
  word-break: break-word;
}
</style>
