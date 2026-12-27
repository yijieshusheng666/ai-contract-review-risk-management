<template>
  <div ref="root">
    <div v-if="errorMessage" role="alert" class="error-box">
      <div>{{ errorMessage }}</div>
      <ul v-if="allIssues.length" class="issue-list">
        <li v-for="(issue, index) in allIssues" :key="index">{{ issue.field }}：{{ issue.message }}</li>
      </ul>
    </div>

    <Teleport to="#page-actions" :disabled="mode !== 'create'">
      <div class="inline draft-actions">
        <button class="btn" :disabled="submitting" @click="$emit('cancel')">取消</button>
        <button class="btn btn-primary" :disabled="submitting" @click="submit">
          <span class="icon" v-html="ICONS.check"></span>{{ submitting ? '保存中…' : '保存草稿' }}
        </button>
      </div>
    </Teleport>
    <div class="draft-layout">
      <section ref="previewPane" class="sheet draft-preview">
        <header class="toolbar">
          <h2>{{ source === 'TEXT' ? '合同正文' : selectedTemplate ? '正文预览' : '选择起草模板' }}</h2>
          <div v-if="source === 'TEXT' || selectedTemplate" class="inline muted">
            {{ previewText.length }} 字
            <button class="link-btn mobile-jump" @click="goToForm">返回要素</button>
          </div>
          <router-link v-else-if="hasPerm('template:read')" class="link-btn inline" to="/templates"
            >模板库<span class="icon" v-html="ICONS.next"></span
          ></router-link>
        </header>
        <div v-if="source === 'TEXT'" class="padded draft-scroll">
          <textarea
            v-model="content"
            class="textarea"
            aria-label="合同正文"
            placeholder="粘贴或输入合同正文，保留原文分段"
          ></textarea>
          <div v-if="errorOf('content')" class="field-error">{{ errorOf('content') }}</div>
        </div>
        <template v-else-if="selectedTemplate">
          <div :key="templateId" class="paper-tray draft-scroll">
            <TemplatePaper :text="previewText" />
          </div>
          <div class="draft-tip">
            高亮处为待填要素。合同编号、签订日期、甲方名称和相对方联系人由系统补充。
          </div>
        </template>
        <div v-else class="draft-scroll template-picker">
          <div v-if="loadingTemplates" class="empty">正在加载模板…</div>
          <div v-else-if="templateError" role="alert" class="empty">
            {{ templateError }} <button class="link-btn" @click="loadTemplates">重试</button>
          </div>
          <div v-else-if="!templateOptions.length" class="empty">暂无可用模板，可以切换至粘贴正文。</div>
          <button
            v-for="item in templateOptions"
            :key="item.id"
            class="picker-row"
            @click="choose(item, true)"
          >
            <span class="file-symbol"><span class="icon" v-html="ICONS.templates"></span></span>
            <span class="picker-text">
              <strong
                >{{ item.name }} <small>v{{ item.version }}</small></strong
              >
              <span class="muted"
                >{{ item.applicableScope || labelOf(CONTRACT_TYPES, item.category) }} ·
                {{ parseJsonField(item.placeholders, []).length }} 个要素</span
              >
            </span>
            <span class="icon muted" v-html="ICONS.next"></span>
          </button>
        </div>
      </section>
      <section ref="formPane" class="sheet draft-form">
        <header class="toolbar">
          <h2>合同要素</h2>
          <div class="switcher segment">
            <button
              v-for="(label, key) in { TEMPLATE: '选择模板', TEXT: '粘贴正文' }"
              :key="key"
              :class="{ on: source === key }"
              :aria-pressed="source === key"
              @click="source = key"
            >
              {{ label }}
            </button>
          </div>
        </header>
        <div class="draft-scroll padded">
          <button
            v-if="source === 'TEXT' || selectedTemplate"
            class="link-btn mobile-jump"
            @click="goToPreview"
          >
            {{ source === 'TEXT' ? '填写合同正文' : '查看正文预览' }}
            <span class="icon" v-html="ICONS.next"></span>
          </button>
          <div v-if="source === 'TEMPLATE'" class="form-item">
            <label class="form-label" for="draft-templateId">合同模板</label>
            <select id="draft-templateId" v-model="templateId" class="select" @change="onTemplateChange">
              <option value="">请选择模板</option>
              <option v-for="item in templateOptions" :key="item.id" :value="item.id">
                {{ item.name }}（v{{ item.version }}{{ item.status === 'ENABLED' ? '' : '，已停用' }}）
              </option>
            </select>
          </div>

          <div class="form-item">
            <label class="form-label" for="draft-title">合同标题</label>
            <input id="draft-title" v-model.trim="title" placeholder="输入合同标题" class="input" />
            <div v-if="errorOf('title')" class="field-error">{{ errorOf('title') }}</div>
          </div>

          <div class="grid-2">
            <div class="form-item">
              <label class="form-label" for="draft-type">合同类型</label>
              <select
                id="draft-type"
                v-model="type"
                class="select"
                :disabled="source === 'TEMPLATE' && !!selectedTemplate"
              >
                <option value="">请选择</option>
                <option v-for="item in CONTRACT_TYPES" :key="item.value" :value="item.value">
                  {{ item.label }}
                </option>
              </select>
              <div v-if="errorOf('type')" class="field-error">{{ errorOf('type') }}</div>
            </div>
            <div class="form-item">
              <label class="form-label" for="draft-amount">合同金额（元）</label>
              <input
                id="draft-amount"
                v-model="amount"
                placeholder="0.00"
                class="input"
                type="number"
                min="0"
                step="0.01"
              />
              <div v-if="errorOf('amount')" class="field-error">{{ errorOf('amount') }}</div>
            </div>
          </div>

          <div class="form-item">
            <label class="form-label" for="draft-partyId">相对方</label>
            <select id="draft-partyId" v-model="partyId" class="select" aria-label="相对方">
              <option value="">请选择相对方</option>
              <option
                v-for="item in partyOptions"
                :key="item.id"
                :value="item.id"
                :disabled="item.blacklisted"
              >
                {{ item.name }}{{ item.blacklisted ? '（已列入黑名单）' : '' }}
              </option>
            </select>
            <div v-if="partyError" class="field-error" role="alert">
              {{ partyError }} <button class="btn btn-sm" @click="loadParties">重试</button>
            </div>
            <div v-if="errorOf('partyId')" class="field-error">{{ errorOf('partyId') }}</div>
          </div>

          <div class="grid-2">
            <div class="form-item">
              <label class="form-label" for="draft-startDate">履行起始日</label>
              <input id="draft-startDate" v-model="startDate" class="input" type="date" />
              <div v-if="errorOf('startDate')" class="field-error">{{ errorOf('startDate') }}</div>
            </div>
            <div class="form-item">
              <label class="form-label" for="draft-expireDate">履行终止日</label>
              <input id="draft-expireDate" v-model="expireDate" class="input" type="date" />
              <div v-if="errorOf('expireDate')" class="field-error">{{ errorOf('expireDate') }}</div>
            </div>
          </div>

          <!-- 自由文本要素 -->
          <div v-if="extraKeys.length" class="draft-group">
            <h3>模板要素</h3>
            <div v-for="key in extraKeys" :key="key" class="form-item">
              <label class="form-label" :for="'draft-extra-' + key">{{ key }}</label>
              <input :id="'draft-extra-' + key" v-model="extra[key]" class="input" />
              <div v-if="errorOf('elements.' + key)" class="field-error">
                {{ errorOf('elements.' + key) }}
              </div>
            </div>
          </div>

          <!-- 付款计划 -->
          <div v-if="showPayment" class="draft-group">
            <h3>
              付款计划
              <small :class="{ cool: paymentTotal === 100 }">已分配 {{ paymentTotal }}% / 100%</small>
            </h3>
            <div v-for="(row, index) in paymentPlan" :key="'p' + index" class="plan-row payment">
              <input
                v-model="row.ratio"
                class="input"
                type="number"
                min="0"
                step="0.01"
                placeholder="比例 %"
              />
              <input
                :aria-label="'第' + (index + 1) + '个付款节点日期'"
                v-model="row.dueDate"
                class="input"
                type="date"
              />
              <input v-model="row.condition" class="input" placeholder="付款条件" />
              <button
                class="text-btn muted"
                :aria-label="'删除第' + (index + 1) + '个付款节点'"
                @click="paymentPlan.splice(index, 1)"
              >
                删除
              </button>
              <div v-if="errorOf('paymentPlan[' + index + '].ratio')" class="field-error">
                {{ errorOf('paymentPlan[' + index + '].ratio') }}
              </div>
              <div v-if="errorOf('paymentPlan[' + index + '].dueDate')" class="field-error">
                {{ errorOf('paymentPlan[' + index + '].dueDate') }}
              </div>
            </div>
            <div class="row">
              <button class="btn btn-sm" @click="addPayment">
                <span class="icon" v-html="ICONS.plus"></span>添加付款节点
              </button>
            </div>
            <div v-if="errorOf('paymentPlan')" class="field-error">{{ errorOf('paymentPlan') }}</div>
          </div>

          <!-- 交付计划 -->
          <div v-if="showDelivery" class="draft-group">
            <h3>交付计划</h3>
            <div v-for="(row, index) in deliveryPlan" :key="'d' + index" class="plan-row delivery">
              <input v-model="row.batch" class="input" placeholder="交付批次" />
              <input
                :aria-label="'第' + (index + 1) + '个交付节点日期'"
                v-model="row.dueDate"
                class="input"
                type="date"
              />
              <button
                class="text-btn muted"
                :aria-label="'删除第' + (index + 1) + '个交付节点'"
                @click="deliveryPlan.splice(index, 1)"
              >
                删除
              </button>
              <div v-if="errorOf('deliveryPlan[' + index + '].dueDate')" class="field-error">
                {{ errorOf('deliveryPlan[' + index + '].dueDate') }}
              </div>
            </div>
            <button class="btn btn-sm" @click="addDelivery">
              <span class="icon" v-html="ICONS.plus"></span>添加交付批次
            </button>
          </div>

          <!-- 验收计划 -->
          <div v-if="showAcceptance" class="draft-group">
            <h3>验收计划</h3>
            <div v-for="(row, index) in acceptancePlan" :key="'a' + index" class="plan-row acceptance">
              <input v-model="row.standard" class="input" placeholder="验收标准" />
              <input
                :aria-label="'第' + (index + 1) + '个验收节点日期'"
                v-model="row.dueDate"
                class="input"
                type="date"
              />
              <button
                class="text-btn muted"
                :aria-label="'删除第' + (index + 1) + '个验收节点'"
                @click="acceptancePlan.splice(index, 1)"
              >
                删除
              </button>
              <div v-if="errorOf('acceptancePlan[' + index + '].dueDate')" class="field-error">
                {{ errorOf('acceptancePlan[' + index + '].dueDate') }}
              </div>
            </div>
            <button class="btn btn-sm" @click="addAcceptance">
              <span class="icon" v-html="ICONS.plus"></span>添加验收节点
            </button>
          </div>
        </div>
        <div class="draft-tip">保存后可继续编辑草稿，在合同详情页提交预审。</div>
      </section>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { api } from '../api'
import { labelOf, CONTRACT_TYPES, STRUCTURED_PLACEHOLDERS, parseJsonField } from '../constants'
import TemplatePaper from './TemplatePaper.vue'
import { ICONS } from '../icons'
import { hasPerm } from '../session'
import { toast } from '../ui'

const props = defineProps({
  preset: String,
  mode: { type: String, default: 'create' },
  contractId: { type: Number, default: null },
  initial: { type: Object, default: null },
  issues: { type: Array, default: () => [] }
})

const emit = defineEmits(['saved', 'cancel'])

const source = ref('TEMPLATE')
const root = ref(null)
const previewPane = ref(null)
const formPane = ref(null)
function goToPreview() {
  previewPane.value?.scrollIntoView({ block: 'start' })
  previewPane.value?.querySelector('textarea')?.focus({ preventScroll: true })
}
function goToForm() {
  formPane.value?.scrollIntoView({ block: 'start' })
  formPane.value?.querySelector('select, input')?.focus({ preventScroll: true })
}
const templates = ref([])
const loadingTemplates = ref(true)
const templateError = ref('')
const templateId = ref('')
const title = ref('')
const type = ref('')
const partyId = ref('')
const partyError = ref('')
const partyOptions = ref([])
const amount = ref('')
const startDate = ref('')
const expireDate = ref('')
const extra = reactive({})
const paymentPlan = ref([])
const deliveryPlan = ref([])
const acceptancePlan = ref([])
const content = ref('')
const submitting = ref(false)
const errorMessage = ref('')
const localIssues = ref([])

const allIssues = computed(() => [...props.issues, ...localIssues.value])

const templateOptions = computed(() =>
  props.mode === 'create' ? templates.value.filter((t) => t.status === 'ENABLED') : templates.value
)

const selectedTemplate = computed(
  () => templates.value.find((t) => String(t.id) === String(templateId.value)) || null
)

const placeholders = computed(() => parseJsonField(selectedTemplate.value?.placeholders, []))

const extraKeys = computed(() =>
  source.value === 'TEXT' ? [] : placeholders.value.filter((name) => !STRUCTURED_PLACEHOLDERS.includes(name))
)

const showPayment = computed(() => source.value === 'TEXT' || placeholders.value.includes('付款计划'))
const showDelivery = computed(() => source.value === 'TEXT' || placeholders.value.includes('交付计划'))
const showAcceptance = computed(() => source.value === 'TEXT' || placeholders.value.includes('验收计划'))

watch(
  extraKeys,
  (keys) => {
    const next = {}
    keys.forEach((key) => {
      next[key] = extra[key] ?? props.initial?.elements?.extra?.[key] ?? ''
    })
    if (source.value === 'TEXT') return
    Object.keys(extra).forEach((key) => delete extra[key])
    Object.assign(extra, next)
  },
  { immediate: true }
)

function errorOf(field) {
  const issue = allIssues.value.find((item) => item.field === field)
  return issue ? issue.message : ''
}

function filledRows(rows) {
  return rows.filter((row) =>
    Object.values(row).some((value) => value !== '' && value !== null && value !== undefined)
  )
}

function renderPaymentPlan() {
  const rows = filledRows(paymentPlan.value)
  if (!rows.length) {
    return ''
  }
  return rows
    .map((row, index) => {
      let text = '第' + (index + 1) + '期 ' + (row.ratio === '' ? '' : String(row.ratio)) + '%'
      if (row.dueDate) {
        text += '（' + row.dueDate + '）'
      }
      if (row.condition) {
        text += '，条件：' + row.condition
      }
      return text + '；'
    })
    .join('')
}

function renderDeliveryPlan() {
  const rows = filledRows(deliveryPlan.value)
  if (!rows.length) {
    return ''
  }
  return rows
    .map((row, index) => {
      let text = '第' + (index + 1) + '批 '
      if (row.batch) {
        text += row.batch + ' '
      }
      if (row.dueDate) {
        text += row.dueDate
      }
      return text + '；'
    })
    .join('')
}

function renderAcceptancePlan() {
  const rows = filledRows(acceptancePlan.value)
  if (!rows.length) {
    return ''
  }
  return rows
    .map((row) => {
      let text = row.standard || ''
      if (row.dueDate) {
        text += '（' + row.dueDate + '）'
      }
      return text + '；'
    })
    .join('')
}

const paymentTotal = computed(() => {
  const total = filledRows(paymentPlan.value).reduce((sum, row) => {
    const value = Number(row.ratio)
    return Number.isNaN(value) ? sum : sum + value
  }, 0)
  return Math.round(total * 100) / 100
})

const renderMap = computed(() => {
  const map = {}
  extraKeys.value.forEach((key) => {
    map[key] = extra[key]
  })
  const party = partyOptions.value.find((item) => String(item.id) === String(partyId.value))
  map['相对方名称'] = party ? party.name : ''
  map['合同金额'] = amount.value === '' ? '' : String(amount.value)
  map['履行起始日'] = startDate.value
  map['履行终止日'] = expireDate.value
  map['付款计划'] = renderPaymentPlan()
  map['交付计划'] = renderDeliveryPlan()
  map['验收计划'] = renderAcceptancePlan()
  return map
})

const previewText = computed(() => {
  if (source.value === 'TEXT') {
    return content.value
  }
  const template = selectedTemplate.value
  if (!template) {
    return ''
  }
  let text = template.content || ''
  Object.keys(renderMap.value).forEach((key) => {
    const value = renderMap.value[key]
    if (value !== null && value !== undefined && String(value).trim() !== '') {
      text = text.split('{{' + key + '}}').join(String(value))
    }
  })
  return text
})

function addPayment() {
  paymentPlan.value.push({ ratio: '', dueDate: '', condition: '' })
}

function addDelivery() {
  deliveryPlan.value.push({ batch: '', dueDate: '' })
}

function addAcceptance() {
  acceptancePlan.value.push({ standard: '', dueDate: '' })
}

function choose(item, fromPicker = false) {
  templateId.value = item.id
  onTemplateChange()
  if (fromPicker) goToForm()
}

function onTemplateChange() {
  const template = selectedTemplate.value
  if (template) {
    type.value = template.category
  }
}

function initFromInitial() {
  const detail = props.initial
  if (!detail) {
    return
  }
  const contract = detail.contract || {}
  title.value = contract.title || ''
  type.value = contract.type || ''
  partyId.value = contract.partyId === null || contract.partyId === undefined ? '' : contract.partyId
  amount.value = contract.amount === null || contract.amount === undefined ? '' : String(contract.amount)
  startDate.value = contract.startDate || ''
  expireDate.value = contract.expireDate || ''
  const elements = detail.elements || {}
  Object.keys(extra).forEach((key) => delete extra[key])
  Object.keys(elements.extra || {}).forEach((key) => {
    extra[key] = elements.extra[key]
  })
  paymentPlan.value = (elements.paymentPlan || []).map((item) => ({
    ratio: item.ratio === null || item.ratio === undefined ? '' : String(item.ratio),
    dueDate: item.dueDate || '',
    condition: item.condition || ''
  }))
  deliveryPlan.value = (elements.deliveryPlan || []).map((item) => ({
    batch: item.batch || '',
    dueDate: item.dueDate || ''
  }))
  acceptancePlan.value = (elements.acceptancePlan || []).map((item) => ({
    standard: item.standard || '',
    dueDate: item.dueDate || ''
  }))
  content.value = detail.content || ''
  const current = (detail.versions || []).find((v) => v.versionNo === contract.currentVersion)
  if (current && current.templateId) {
    source.value = 'TEMPLATE'
    templateId.value = current.templateId
  } else {
    source.value = 'TEXT'
    templateId.value = ''
  }
}

async function loadTemplates() {
  loadingTemplates.value = true
  templateError.value = ''
  try {
    templates.value = await api.templates.list({})
    if (props.preset && props.mode === 'create' && !templateId.value && source.value === 'TEMPLATE') {
      const item = templateOptions.value.find((t) => String(t.id) === props.preset)
      if (item) choose(item)
      else toast('所选模板已停用或不存在，请重新选择', 'error')
    }
  } catch (e) {
    templateError.value = e.message
  } finally {
    loadingTemplates.value = false
  }
}

watch(source, (next) => {
  if (next === 'TEMPLATE') onTemplateChange()
  errorMessage.value = ''
  localIssues.value = []
})

watch(
  errorMessage,
  (value) => {
    if (value) root.value?.querySelector('[role=alert]')?.scrollIntoView({ block: 'nearest' })
  },
  { flush: 'post' }
)

async function loadParties() {
  partyError.value = ''
  try {
    partyOptions.value = await api.contracts.parties()
    if (!partyOptions.value.length) partyError.value = '暂无相对方，请先维护主数据'
  } catch (e) {
    partyError.value = e.message
  }
}

function buildPayload() {
  const extraPayload = {}
  const keys = source.value === 'TEMPLATE' ? extraKeys.value : []
  keys.forEach((key) => {
    extraPayload[key] = extra[key] === undefined ? '' : extra[key]
  })
  return {
    title: title.value,
    type: type.value,
    templateId: source.value === 'TEMPLATE' && templateId.value ? Number(templateId.value) : null,
    partyId: partyId.value === '' || partyId.value === null ? null : Number(partyId.value),
    amount: amount.value === '' ? 0 : Number(amount.value),
    startDate: startDate.value,
    expireDate: expireDate.value,
    elements: {
      extra: extraPayload,
      paymentPlan: filledRows(showPayment.value ? paymentPlan.value : []).map((row) => ({
        ratio: row.ratio === '' ? null : Number(row.ratio),
        dueDate: row.dueDate || null,
        condition: row.condition || null
      })),
      deliveryPlan: filledRows(showDelivery.value ? deliveryPlan.value : []).map((row) => ({
        batch: row.batch || null,
        dueDate: row.dueDate || null
      })),
      acceptancePlan: filledRows(showAcceptance.value ? acceptancePlan.value : []).map((row) => ({
        standard: row.standard || null,
        dueDate: row.dueDate || null
      }))
    },
    content: source.value === 'TEXT' ? content.value : null
  }
}

async function submit() {
  errorMessage.value = ''
  localIssues.value = []
  if (submitting.value) return
  if (source.value === 'TEMPLATE' && !selectedTemplate.value) {
    errorMessage.value = '请选择模板或切换至粘贴正文'
    return
  }
  if (!partyId.value) {
    localIssues.value = [{ field: 'partyId', message: '请选择相对方' }]
    errorMessage.value = '请选择相对方'
    return
  }
  submitting.value = true
  try {
    const payload = buildPayload()
    const data =
      props.mode === 'edit' && props.contractId
        ? await api.contracts.update(props.contractId, payload)
        : await api.contracts.create(payload)
    toast(props.mode === 'edit' ? '草稿已保存' : '草稿已创建', 'success')
    emit('saved', data)
  } catch (e) {
    errorMessage.value = e.message
    localIssues.value = e.issues || []
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  initFromInitial()
  await Promise.all([loadTemplates(), loadParties()])
  if (props.issues.length) {
    const invalid = root.value
      ?.querySelector('.field-error')
      ?.closest('.form-item')
      ?.querySelector('input, select, textarea')
    invalid?.focus()
  }
})
</script>

<style scoped>
.mobile-jump {
  display: none;
}
.draft-actions {
  justify-content: flex-end;
  gap: 9px;
}
.draft-actions:has(+ .draft-layout) {
  margin-bottom: 12px;
}
.draft-layout {
  display: grid;
  grid-template-columns: minmax(0, 1.17fr) minmax(410px, 1fr);
  gap: var(--gap);
  height: max(540px, calc(100dvh - var(--head) - 2 * var(--inset)));
}
.draft-layout > section {
  display: flex;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
}
.draft-layout .toolbar {
  min-height: 61px;
  flex: none;
}
.draft-scroll {
  flex: 1;
  overflow: auto;
  min-height: 0;
}
.paper-tray {
  padding: var(--gap);
  background: #fafaf8;
}
.draft-tip {
  padding: 13px var(--gap);
  border-top: 1px solid var(--line);
  font-size: 12px;
  color: var(--text-muted);
}
.template-picker {
  padding: 0 var(--gap);
}
.picker-row {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 14px;
  background: white;
  border: 0;
  border-bottom: 1px solid var(--line);
  padding: 16px 0;
  text-align: left;
}
.picker-row:hover {
  background: #fafaf8;
}
.file-symbol {
  background: var(--fill);
  border: 1px solid var(--line);
  border-radius: 7px;
  display: grid;
  place-items: center;
  width: 39px;
  height: 43px;
  flex: none;
}
.file-symbol .icon {
  width: 20px;
  height: 20px;
}
.picker-text {
  display: grid;
  gap: 4px;
  flex: 1;
  min-width: 0;
  overflow-wrap: anywhere;
}
.picker-text strong {
  font-weight: 600;
  font-size: 14px;
}
.picker-text .muted {
  font-size: 12px;
}
.draft-layout small {
  font-size: 12px;
  font-weight: 400;
  color: var(--text-muted);
  margin-left: 6px;
}
.draft-layout small.cool {
  color: #266044;
}
.draft-layout .textarea {
  min-height: 100%;
  line-height: 1.85;
  padding: 18px;
  resize: vertical;
}
.draft-layout .form-item {
  min-width: 0;
  margin-bottom: 16px;
}
.draft-layout :is(.input, .select) {
  min-width: 0;
  min-height: 35px;
}
.form-label {
  font-size: 12.5px;
  color: var(--text);
}
.draft-group {
  border-top: 1px solid var(--line);
  padding: 16px 0;
}
.draft-group h3 {
  font-size: 14px;
  margin: 0 0 12px;
}
.draft-group:last-child,
.draft-group .form-item:last-child {
  margin-bottom: 0;
  padding-bottom: 0;
}
.plan-row {
  display: grid;
  gap: 7px;
  margin: 10px 0;
  grid-template-columns: minmax(0, 1fr) 135px 34px;
}
.plan-row.payment {
  grid-template-columns: minmax(72px, 0.7fr) 134px minmax(0, 1fr) 34px;
}
.plan-row .field-error {
  grid-column: 1/-1;
}
@media (max-width: 1050px) {
  .draft-layout {
    grid-template-columns: minmax(0, 1fr);
    height: auto;
  }
  .draft-form {
    grid-row: 1;
  }
  .mobile-jump {
    display: inline-flex;
    align-items: center;
    gap: 4px;
  }
  .draft-form .mobile-jump {
    margin-bottom: 14px;
  }
  .draft-preview .draft-scroll {
    max-height: 65dvh;
    flex: auto;
  }
  .draft-layout .textarea {
    min-height: 40dvh;
  }
}
@media (max-width: 520px) {
  .draft-actions {
    gap: 5px;
  }
  .draft-actions .btn {
    padding-inline: 8px;
  }
  .draft-layout .grid-2 {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 10px;
  }
  .draft-layout .input {
    padding-inline: 6px;
  }
  .plan-row,
  .plan-row.payment {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .plan-row .text-btn {
    justify-self: end;
  }
  .draft-tip {
    font-size: 11px;
  }
}
</style>
