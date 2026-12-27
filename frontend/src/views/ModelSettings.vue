<template>
  <div class="stack model-page">
    <Teleport to="#page-actions">
      <button class="btn btn-primary" :disabled="locked || !!loadError" @click="openCreate()">
        <span class="icon" v-html="ICONS.plus"></span>添加模型
      </button>
    </Teleport>
    <div v-if="loadError" role="alert" class="sheet empty">
      {{ loadError }} <button class="link-btn" @click="load">重试</button>
    </div>
    <div v-else-if="loading && !providers.length" class="sheet empty">正在加载模型配置…</div>
    <template v-else>
      <section class="sheet padded model-summary">
        <span class="model-symbol"><span class="icon" v-html="ICONS.model"></span></span>
        <div>
          <div class="inline">
            <h2>{{ activeConfig ? activeConfig.name : '规则审查' }}</h2>
            <span v-if="activeConfig" class="pill valid">已启用语义审查</span>
            <span v-else class="pill">未启用模型</span>
          </div>
          <div class="muted">
            {{
              activeConfig
                ? activeConfig.providerLabel +
                  ' · ' +
                  activeConfig.model +
                  ' · ' +
                  activeConfig.verifyStatusLabel
                : '当前仅使用企业规则库。启用模型后，你发起的审查将增加语义分析。'
            }}
          </div>
        </div>
        <button class="btn" :disabled="locked" @click="load">
          <span class="icon" v-html="ICONS.refresh"></span>刷新
        </button>
      </section>

      <div class="model-grid">
        <section class="sheet saved-models">
          <header class="toolbar">
            <h2 class="inline">
              已配置模型 <i class="count">{{ configs.length }}</i>
            </h2>
            <span class="muted">仅当前账号可见</span>
          </header>
          <div v-if="!configs.length" class="model-empty">
            <span class="icon" v-html="ICONS.model"></span>
            <h2>还没有模型配置</h2>
            <span class="muted"
              >选择供应商预设，或添加兼容 OpenAI 协议的接口。<br />保存后可测试连接并启用模型。</span
            >
            <button class="btn" :disabled="locked" @click="openCreate()">
              <span class="icon" v-html="ICONS.plus"></span>自定义接口
            </button>
          </div>
          <article v-for="item in configs" :key="item.id" class="padded model-entry">
            <div class="entry-head">
              <div class="inline">
                <h3>{{ item.name }}</h3>
                <span class="pill" :class="verifyClass(item.verifyStatus)">{{ item.verifyStatusLabel }}</span>
              </div>
              <button
                role="switch"
                class="model-switch"
                :aria-checked="item.enabled"
                :aria-label="'启用模型 ' + item.name"
                :disabled="locked"
                @click="changeEnabled(item)"
              >
                {{ item.enabled ? '已启用' : '已停用' }}<i></i>
              </button>
            </div>
            <dl>
              <dt>供应商</dt>
              <dd>{{ item.providerLabel }}</dd>
              <dt>模型名称</dt>
              <dd>{{ item.model }}</dd>
              <dt>接口地址</dt>
              <dd>{{ item.baseUrl }}</dd>
              <dt>API Key</dt>
              <dd>{{ item.apiKeyMasked || '未配置' }}</dd>
              <dt>高级参数</dt>
              <dd>
                温度 {{ item.temperature }} · 上限 {{ item.maxTokens }} tokens · 超时
                {{ item.timeoutMs / 1000 }} 秒 · JSON 模式{{ item.jsonMode ? '开启' : '关闭' }}
              </dd>
              <template v-if="item.verifyNote"
                ><dt>最近验证</dt>
                <dd>
                  {{ item.verifyNote }} <span class="muted">{{ item.verifiedAt }}</span>
                </dd></template
              >
            </dl>
            <div class="inline">
              <button class="btn btn-sm" :disabled="locked" @click="testConnection(item)">
                {{ busyId === item.id ? '测试中…' : '测试连接' }}
              </button>
              <button class="btn btn-sm" :disabled="locked" @click="openEdit(item)">编辑</button>
              <button
                class="text-btn remove"
                :disabled="locked || item.enabled"
                :title="item.enabled ? '请先停用模型' : '删除配置'"
                @click="remove(item)"
              >
                删除
              </button>
            </div>
          </article>
          <div class="safety-note">
            一次只能启用一个模型。启用后，审查内容将发送至所选接口，请确认该接口获准处理合同数据。
          </div>
        </section>
        <aside class="sheet">
          <header class="toolbar"><h2>供应商预设</h2></header>
          <button
            v-for="p in providers"
            :key="p.code"
            class="provider"
            :disabled="locked"
            @click="openCreate(p.code)"
          >
            <span
              ><strong>{{ p.label }}</strong
              ><span class="muted">{{ p.defaultModel || 'OpenAI 兼容接口' }}</span></span
            >
            <span class="icon" v-html="ICONS.next"></span>
          </button>
        </aside>
      </div>
    </template>
    <!-- 添加 / 编辑弹窗 -->
    <Modal
      :visible="dialogVisible"
      :title="form.id ? '编辑模型' : '添加模型'"
      width="620px"
      @close="closeDialog"
    >
      <fieldset class="model-fields" :disabled="saving || testing" @input="testResult = null">
        <div class="form-item">
          <label class="form-label" for="model-provider">供应商（OpenAI 兼容协议）</label>
          <select id="model-provider" v-model="form.provider" class="select" @change="onProviderChange">
            <option v-for="p in providers" :key="p.code" :value="p.code">{{ p.label }}</option>
          </select>
          <div v-if="currentProvider && currentProvider.hint" class="form-hint">
            {{ currentProvider.hint }}
          </div>
        </div>

        <div class="form-item">
          <label class="form-label" for="model-baseUrl">接口地址</label>
          <input
            id="model-baseUrl"
            v-model.trim="form.baseUrl"
            class="input"
            placeholder="https://api.example.com/v1/chat/completions"
          />
          <div class="form-hint">
            可填到 <code>/v1</code>，也可填完整的 <code>/chat/completions</code>，系统会自动补全。
          </div>
        </div>

        <div class="form-item">
          <label class="form-label" for="model-api-key">API Key</label>
          <div class="llm-key-row">
            <input
              id="model-api-key"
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
          <div v-if="form.id" class="form-hint">
            接口地址不变时可留空沿用已保存的 Key。变更地址须重新输入。
          </div>
        </div>

        <div class="form-item">
          <label class="form-label" for="model-model">模型名称</label>
          <input
            id="model-model"
            v-model.trim="form.model"
            class="input"
            placeholder="输入模型参数值，例如 gpt-4o 或 openai/gpt-4o"
          />
        </div>

        <div class="form-item">
          <label class="form-label" for="model-name">配置名称（选填）</label>
          <input
            id="model-name"
            v-model.trim="form.name"
            class="input"
            placeholder="用于区分环境，例如 生产环境-GPT4o"
          />
          <div class="form-hint">不填则默认用模型名称。</div>
        </div>

        <!-- 高级配置 -->
        <div class="llm-advanced">
          <button
            class="llm-advanced-toggle"
            :aria-expanded="advancedOpen"
            type="button"
            @click="advancedOpen = !advancedOpen"
          >
            <span class="icon" v-html="ICONS.next"></span> 高级配置
          </button>
          <div v-if="advancedOpen" class="llm-advanced-body">
            <div class="grid-3">
              <div class="form-item">
                <label class="form-label" for="model-temperature">温度</label>
                <input
                  id="model-temperature"
                  v-model.number="form.temperature"
                  class="input"
                  type="number"
                  step="0.1"
                  min="0"
                  max="2"
                />
                <div class="form-hint">审查场景建议设为 0</div>
              </div>
              <div class="form-item">
                <label class="form-label" for="model-maxTokens">最大 tokens</label>
                <input
                  id="model-maxTokens"
                  v-model.number="form.maxTokens"
                  class="input"
                  type="number"
                  min="64"
                  step="64"
                />
              </div>
              <div class="form-item">
                <label class="form-label" for="model-timeoutMs">超时（毫秒）</label>
                <input
                  id="model-timeoutMs"
                  v-model.number="form.timeoutMs"
                  class="input"
                  type="number"
                  min="3000"
                  step="1000"
                />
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
      </fieldset>
      <div
        v-if="testResult"
        role="status"
        class="llm-test-result"
        :class="testResult.success ? 'ok' : 'fail'"
      >
        <div class="llm-test-head">
          <strong>{{ testResult.success ? '连接成功' : '连接失败' }}</strong>
          <span class="muted">耗时 {{ testResult.latencyMs }}ms</span>
        </div>
        <div class="llm-test-msg">{{ testResult.message }}</div>
      </div>

      <template #footer>
        <button class="btn btn-plain" :disabled="saving || testing" @click="closeDialog">取消</button>
        <button class="btn" :disabled="saving || testing" @click="testDraft">
          {{ testing ? '测试中…' : '保存并测试' }}
        </button>
        <button class="btn btn-primary" :disabled="saving || testing" @click="save">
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
import { ICONS } from '../icons'
import Modal from '../components/Modal.vue'

const configs = ref([])
const providers = ref([])
const loading = ref(true)
const loadError = ref('')
const updating = ref(false)
const locked = computed(() => loading.value || busyId.value !== null || updating.value)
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
  loadError.value = ''
  loading.value = true
  try {
    const [list, provs] = await Promise.all([api.llmConfigs.list(), api.llmConfigs.providers()])
    configs.value = list || []
    providers.value = provs || []
  } catch (e) {
    loadError.value = e.message
  } finally {
    loading.value = false
  }
}

function openCreate(code = 'custom') {
  form.value = emptyForm()
  form.value.provider = code
  onProviderChange()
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
  if (!saving.value && !testing.value) resetDialog()
}

function resetDialog() {
  dialogVisible.value = false
  form.value.apiKey = ''
  showKey.value = false
  testResult.value = null
}

function onProviderChange() {
  form.value.apiKey = ''
  showKey.value = false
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
    resetDialog()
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
    } else {
      await api.llmConfigs.update(id, payloadOf(form.value))
    }
    form.value.apiKey = ''
    showKey.value = false
    await load()
    testResult.value = await api.llmConfigs.test(id)
    await load()
    toast(
      testResult.value.success ? '连接成功' : '连接失败，详见提示',
      testResult.value.success ? 'success' : 'error'
    )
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
    toast(
      result.success ? '连接成功：' + result.message : '连接失败：' + result.message,
      result.success ? 'success' : 'error'
    )
    await load()
  } catch (e) {
    toast(e.message, 'error')
  } finally {
    busyId.value = null
  }
}

async function changeEnabled(item) {
  if (locked.value) return
  updating.value = true
  try {
    if (item.enabled) {
      await api.llmConfigs.disable(item.id)
      toast('已停用模型，将使用规则审查', 'success')
    } else {
      await api.llmConfigs.enable(item.id)
      toast('已启用「' + item.name + '」', 'success')
    }
    await load()
  } catch (e) {
    toast(e.message, 'error')
  } finally {
    updating.value = false
  }
}

async function remove(item) {
  if (!window.confirm('删除配置「' + item.name + '」？此操作不可恢复。')) {
    return
  }
  try {
    updating.value = true
    await api.llmConfigs.remove(item.id)
    toast('配置已删除', 'success')
    await load()
  } catch (e) {
    toast(e.message, 'error')
  } finally {
    updating.value = false
  }
}

function verifyClass(status) {
  return { SUCCESS: 'valid', FAILED: 'HIGH' }[status] || ''
}

onMounted(load)
</script>

<style scoped>
.model-page {
  overflow-wrap: anywhere;
}
.model-page .muted,
.safety-note,
.form-hint {
  color: var(--text-muted);
  font-size: 12px;
}
.model-summary,
.entry-head,
.provider,
.model-switch,
.llm-advanced-toggle,
.llm-key-row {
  display: flex;
  gap: 10px;
  align-items: center;
}
.model-summary {
  gap: 15px;
}
.model-summary .muted {
  margin-top: 4px;
}
.model-summary button,
.remove {
  margin-left: auto;
}
.model-symbol {
  border-radius: 8px;
  background: var(--fill);
  width: 43px;
  height: 43px;
  display: grid;
  place-items: center;
  flex: none;
}
.model-symbol .icon {
  width: 23px;
  height: 23px;
}
.model-grid {
  display: grid;
  gap: var(--gap);
  grid-template-columns: minmax(0, 2.06fr) minmax(255px, 1fr);
  align-items: start;
}
.saved-models {
  display: flex;
  flex-direction: column;
  min-height: 100%;
}
.model-grid .toolbar {
  min-height: 57px;
}
.model-empty {
  display: flex;
  flex-direction: column;
  text-align: center;
  gap: 11px;
  align-items: center;
  justify-content: center;
  flex: 1;
  padding: 36px var(--gap);
  min-height: 245px;
}
.model-empty .icon:not(button *) {
  width: 34px;
  height: 34px;
  color: #757571;
}
.model-empty button {
  margin-top: 7px;
}
.model-entry {
  border-bottom: 1px solid var(--line);
}
.model-entry h3 {
  font-size: 15px;
}
.entry-head,
.provider {
  justify-content: space-between;
}
.model-entry dl {
  display: grid;
  grid-template-columns: 72px minmax(0, 1fr);
  gap: 9px;
  font-size: 12.5px;
  margin: 18px 0;
}
.model-entry dt {
  color: var(--text-muted);
}
.model-entry dd {
  margin: 0;
}
.model-entry .remove:enabled {
  color: #922b28;
}
.model-switch,
.llm-advanced-toggle {
  padding: 0;
  border: none;
  background: transparent;
  white-space: nowrap;
}
.model-switch {
  font-size: 12px;
  color: var(--text-secondary);
}
.model-switch i {
  display: flex;
  padding: 3px;
  width: 32px;
  border-radius: 12px;
  background: #ccc;
}
.model-switch i::before {
  content: '';
  width: 13px;
  height: 13px;
  border-radius: 50%;
  background: white;
}
.model-switch[aria-checked='true'] i {
  background: var(--ink);
  justify-content: flex-end;
}
.provider {
  width: 100%;
  text-align: left;
  border: none;
  background: none;
  padding: 12px var(--gap);
}
.provider strong {
  font-size: 13.5px;
  font-weight: 550;
}
.provider .muted {
  display: block;
  margin-top: 1px;
}
.provider + .provider {
  border-top: 1px solid var(--line);
}
.provider:hover {
  background: var(--fill);
}
.safety-note {
  padding: 15px var(--gap);
  border-top: 1px solid var(--line);
  margin-top: auto;
}
.model-entry + .safety-note {
  border-top: 0;
}
.model-fields {
  min-width: 0;
  padding: 0;
  margin: 0;
  border: 0;
}
.model-fields input {
  min-width: 0;
}
.llm-advanced {
  padding: 12px;
  background: var(--fill);
  border-radius: 6px;
}
.llm-advanced-toggle[aria-expanded='true'] .icon {
  transform: rotate(90deg);
}
.llm-advanced-body {
  margin-top: 12px;
}
.llm-test-result {
  margin-top: 12px;
  padding: 10px;
  background: var(--fill);
  border-radius: 6px;
  overflow-wrap: anywhere;
}
.llm-test-result.ok strong {
  color: #266044;
}
.llm-test-result.fail strong {
  color: #932f2c;
}
@media (max-width: 940px) {
  .model-grid {
    grid-template-columns: minmax(0, 1fr);
  }
  .model-summary {
    display: grid;
    grid-template-columns: minmax(0, 1fr) auto;
    gap: 7px;
  }
  .model-symbol {
    display: none;
  }
  .model-summary .inline {
    gap: 5px;
  }
}
</style>
