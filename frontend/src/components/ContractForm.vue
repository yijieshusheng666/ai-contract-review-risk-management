<template>
  <div ref="root">
    <div v-if="errorMessage" role="alert" class="error-box">
      <div>{{ errorMessage }}</div>
      <ul v-if="allIssues.length" class="issue-list">
        <li v-for="(issue, index) in allIssues" :key="index">
          {{ issue.field }}：{{ issue.message }}
        </li>
      </ul>
    </div>

    <div class="draft-layout">
      <!-- 左侧：正文 -->
      <div class="panel">
        <div class="panel-head">
          <span class="panel-title">{{ source === 'TEMPLATE' ? '合同正文预览' : '合同正文' }}</span>
          <span class="muted">
            {{ source === 'TEMPLATE' ? '右侧填写要素后实时替换占位符' : '粘贴或录入合同正文文本' }}
          </span>
        </div>
        <div class="panel-body">
          <div v-if="source === 'TEMPLATE'" class="notice-box">
            合同编号、签订日期、甲方名称、相对方联系人由系统在保存草稿时自动生成，预览中保留占位符。
          </div>
          <div v-if="source === 'TEMPLATE'" class="doc-view" style="max-height: 620px">
            {{ previewText || '请选择模板' }}
          </div>
          <textarea
            v-else
            v-model="content"
            class="textarea"
            style="min-height: 620px"
            placeholder="请粘贴合同正文文本"
          ></textarea>
          <div v-if="errorOf('content')" class="field-error">{{ errorOf('content') }}</div>
        </div>
      </div>

      <!-- 右侧：要素表单 -->
      <div class="panel">
        <div class="panel-head">
          <span class="panel-title">合同要素</span>
          <div class="row">
            <label class="checkbox">
              <input type="radio" value="TEMPLATE" v-model="source" /> 选择模板
            </label>
            <label class="checkbox">
              <input type="radio" value="TEXT" v-model="source" /> 粘贴正文
            </label>
          </div>
        </div>
        <div class="panel-body">
          <div v-if="source === 'TEMPLATE'" class="form-item">
            <label class="form-label">合同模板</label>
            <select v-model="templateId" class="select" @change="onTemplateChange">
              <option value="">请选择模板</option>
              <option v-for="item in templateOptions" :key="item.id" :value="item.id">
                {{ item.name }}（v{{ item.version }}{{ item.status === 'ENABLED' ? '' : '，已停用' }}）
              </option>
            </select>
          </div>

          <div class="form-item">
            <label class="form-label">合同标题</label>
            <input v-model.trim="title" class="input" />
            <div v-if="errorOf('title')" class="field-error">{{ errorOf('title') }}</div>
          </div>

          <div class="grid-2">
            <div class="form-item">
              <label class="form-label">合同类型</label>
              <select v-model="type" class="select" :disabled="source === 'TEMPLATE' && !!selectedTemplate">
                <option value="">请选择</option>
                <option v-for="item in CONTRACT_TYPES" :key="item.value" :value="item.value">
                  {{ item.label }}
                </option>
              </select>
              <div v-if="errorOf('type')" class="field-error">{{ errorOf('type') }}</div>
            </div>
            <div class="form-item">
              <label class="form-label">合同金额（元）</label>
              <input v-model="amount" class="input" type="number" min="0" step="0.01" />
              <div v-if="errorOf('amount')" class="field-error">{{ errorOf('amount') }}</div>
            </div>
          </div>

          <div class="form-item">
            <label class="form-label">相对方</label>
            <select v-model="partyId" class="select" aria-label="相对方">
              <option value="">请选择相对方</option>
              <option v-for="item in partyOptions" :key="item.id" :value="item.id" :disabled="item.blacklisted">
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
              <label class="form-label">履行起始日</label>
              <input v-model="startDate" class="input" type="date" />
              <div v-if="errorOf('startDate')" class="field-error">{{ errorOf('startDate') }}</div>
            </div>
            <div class="form-item">
              <label class="form-label">履行终止日</label>
              <input v-model="expireDate" class="input" type="date" />
              <div v-if="errorOf('expireDate')" class="field-error">{{ errorOf('expireDate') }}</div>
            </div>
          </div>

          <!-- 自由文本要素 -->
          <div v-if="extraKeys.length" class="form-item">
            <label class="form-label">模板要素</label>
            <div v-for="key in extraKeys" :key="key" class="form-item" style="margin-bottom: 6px">
              <label class="form-label">{{ key }}</label>
              <input v-model="extra[key]" class="input" />
              <div v-if="errorOf('elements.' + key)" class="field-error">
                {{ errorOf('elements.' + key) }}
              </div>
            </div>
          </div>

          <!-- 付款计划 -->
          <div v-if="showPayment" class="form-item">
            <label class="form-label">付款计划（比例合计应为 100%）</label>
            <div
              v-for="(row, index) in paymentPlan"
              :key="'p' + index"
              class="plan-row payment"
            >
              <input
                v-model="row.ratio"
                class="input"
                type="number"
                min="0"
                step="0.01"
                placeholder="比例 %"
              />
              <input v-model="row.dueDate" class="input" type="date" />
              <input v-model="row.condition" class="input" placeholder="付款条件" />
              <button class="btn btn-sm" @click="paymentPlan.splice(index, 1)">删除</button>
              <div v-if="errorOf('paymentPlan[' + index + '].ratio')" class="field-error">
                {{ errorOf('paymentPlan[' + index + '].ratio') }}
              </div>
              <div v-if="errorOf('paymentPlan[' + index + '].dueDate')" class="field-error">
                {{ errorOf('paymentPlan[' + index + '].dueDate') }}
              </div>
            </div>
            <div class="row">
              <button class="btn btn-sm" @click="addPayment">添加付款节点</button>
              <span class="muted">当前合计：{{ paymentTotal }}%</span>
            </div>
            <div v-if="errorOf('paymentPlan')" class="field-error">{{ errorOf('paymentPlan') }}</div>
          </div>

          <!-- 交付计划 -->
          <div v-if="showDelivery" class="form-item">
            <label class="form-label">交付计划</label>
            <div
              v-for="(row, index) in deliveryPlan"
              :key="'d' + index"
              class="plan-row delivery"
            >
              <input v-model="row.batch" class="input" placeholder="交付批次" />
              <input v-model="row.dueDate" class="input" type="date" />
              <button class="btn btn-sm" @click="deliveryPlan.splice(index, 1)">删除</button>
              <div v-if="errorOf('deliveryPlan[' + index + '].dueDate')" class="field-error">
                {{ errorOf('deliveryPlan[' + index + '].dueDate') }}
              </div>
            </div>
            <button class="btn btn-sm" @click="addDelivery">添加交付批次</button>
          </div>

          <!-- 验收计划 -->
          <div v-if="showAcceptance" class="form-item">
            <label class="form-label">验收计划</label>
            <div
              v-for="(row, index) in acceptancePlan"
              :key="'a' + index"
              class="plan-row acceptance"
            >
              <input v-model="row.standard" class="input" placeholder="验收标准" />
              <input v-model="row.dueDate" class="input" type="date" />
              <button class="btn btn-sm" @click="acceptancePlan.splice(index, 1)">删除</button>
              <div v-if="errorOf('acceptancePlan[' + index + '].dueDate')" class="field-error">
                {{ errorOf('acceptancePlan[' + index + '].dueDate') }}
              </div>
            </div>
            <button class="btn btn-sm" @click="addAcceptance">添加验收节点</button>
          </div>

          <div class="row-end" style="margin-top: 12px">
            <button class="btn" @click="$emit('cancel')">取消</button>
            <button class="btn btn-primary" :disabled="submitting" @click="submit">
              {{ submitting ? '保存中…' : '保存草稿' }}
            </button>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { api } from '../api'
import {
  CONTRACT_TYPES,
  STRUCTURED_PLACEHOLDERS,
  parseJsonField
} from '../constants'
import { toast } from '../ui'

const props = defineProps({
  mode: { type: String, default: 'create' },
  contractId: { type: Number, default: null },
  initial: { type: Object, default: null },
  issues: { type: Array, default: () => [] }
})

const emit = defineEmits(['saved', 'cancel'])

const source = ref('TEMPLATE')
const root = ref(null)
const templates = ref([])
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
  placeholders.value.filter((name) => !STRUCTURED_PLACEHOLDERS.includes(name))
)

const showPayment = computed(
  () => source.value === 'TEXT' || placeholders.value.includes('付款计划')
)
const showDelivery = computed(
  () => source.value === 'TEXT' || placeholders.value.includes('交付计划')
)
const showAcceptance = computed(
  () => source.value === 'TEXT' || placeholders.value.includes('验收计划')
)

watch(
  extraKeys,
  (keys) => {
    const next = {}
    keys.forEach((key) => {
      next[key] = extra[key] ?? props.initial?.elements?.extra?.[key] ?? ''
    })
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
  try {
    templates.value = await api.templates.list({})
  } catch (e) {
    templates.value = []
    errorMessage.value = e.message
  }
}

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
    const invalid = root.value?.querySelector('.field-error')?.closest('.form-item')?.querySelector('input, select, textarea')
    invalid?.focus()
  }
})
</script>
