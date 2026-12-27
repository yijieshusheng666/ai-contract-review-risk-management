<template>
  <div class="stack template-desk">
    <Teleport v-if="canWrite" to="#page-actions">
      <button class="btn btn-primary" :disabled="submitting" @click="openCreate">
        <span class="icon" v-html="ICONS.plus"></span>新建模板
      </button>
    </Teleport>
    <div class="sheet toolbar">
      <div class="switcher segment">
        <button
          v-for="s in statuses"
          :key="s.value"
          :class="{ on: filters.status === s.value }"
          :aria-pressed="filters.status === s.value"
          @click="filters.status = s.value"
        >
          {{ s.label }}<i>{{ s.count }}</i>
        </button>
      </div>
      <div class="toolset">
        <label class="search-field">
          <span class="icon" v-html="ICONS.search"></span>
          <input
            v-model="filters.keyword"
            type="search"
            aria-label="搜索模板"
            placeholder="搜索模板名称或适用范围"
          />
        </label>
        <select v-model="filters.category" class="select" aria-label="模板分类">
          <option value="">全部分类</option>
          <option v-for="item in TEMPLATE_CATEGORIES" :key="item.value" :value="item.value">
            {{ item.label }}
          </option>
        </select>
        <button v-if="filters.keyword || filters.category || filters.status" class="text-btn" @click="reset">
          重置
        </button>
      </div>
    </div>
    <div v-if="errorMessage" class="sheet empty" role="alert">
      {{ errorMessage }} <button class="link-btn" @click="load">重试</button>
    </div>
    <div v-else-if="loading && !list.length" class="sheet empty">正在加载模板…</div>
    <div v-else-if="!filtered.length" class="sheet empty">
      {{ list.length ? '没有匹配的模板' : '暂无模板' }}
      <button v-if="list.length" class="link-btn" @click="reset">清除筛选</button>
    </div>
    <ReaderSplit
      v-else
      ref="reader"
      list-label="模板列表"
      detail-label="模板详情"
      :reset-key="JSON.stringify(filters)"
    >
      <template #rows>
        <button
          v-for="item in filtered"
          :key="item.id"
          class="reader-row"
          :aria-current="viewing.id === item.id"
          @click="openView(item)"
        >
          <span class="inline"
            ><strong>{{ item.name }}</strong
            ><span class="muted">v{{ item.version }}</span></span
          >
          <span class="inline muted"
            ><span class="pill" :class="{ valid: item.status === 'ENABLED' }">{{
              labelOf(TEMPLATE_STATUS, item.status)
            }}</span
            >{{ labelOf(TEMPLATE_CATEGORIES, item.category) }} ·
            {{ placeholderList(item).length }} 个要素</span
          >
        </button>
      </template>
      <div class="template-heading">
        <div class="inline">
          <h2>{{ viewing.name }}</h2>
          <span class="pill">v{{ viewing.version }}</span>
          <span v-if="viewing.baselineFlag === 1" class="pill status">比对基准</span>
        </div>
        <div class="muted">
          {{ viewing.applicableScope || '未设置适用范围' }}
          <span v-if="viewing.createdAt"> · 创建于 {{ viewing.createdAt }}</span>
        </div>
        <div v-if="viewing.officialName" class="inline muted">
          示范文本
          <a
            v-if="viewing.officialUrl"
            class="link-btn"
            :href="viewing.officialUrl"
            target="_blank"
            rel="noopener noreferrer"
            >{{ viewing.officialName }}</a
          >
          <span v-else>{{ viewing.officialName }}</span>
          {{ viewing.gfNo }}
        </div>
      </div>
      <div class="toolbar preview-tabs">
        <div class="switcher">
          <button :class="{ on: !fieldsOpen }" :aria-pressed="!fieldsOpen" @click="fieldsOpen = false">
            正文预览
          </button>
          <button :class="{ on: fieldsOpen }" :aria-pressed="fieldsOpen" @click="fieldsOpen = true">
            模板要素 <i>{{ placeholderList(viewing).length }}</i>
          </button>
        </div>
        <div class="inline">
          <template v-if="canWrite">
            <button class="text-btn" :disabled="submitting" @click="toggleStatus(viewing)">
              {{ viewing.status === 'ENABLED' ? '停用' : '启用' }}
            </button>
            <button class="btn btn-sm" :disabled="submitting" @click="openVersion(viewing)">
              发布新版本
            </button>
          </template>
          <router-link
            v-if="hasPerm('contract:draft:write') && viewing.status === 'ENABLED'"
            class="btn btn-primary"
            :to="{ path: '/contracts/new', query: { templateId: viewing.id } }"
            ><span class="icon" v-html="ICONS.draft"></span>使用模板</router-link
          >
        </div>
      </div>
      <div :key="viewing.id" class="template-scroll">
        <div v-if="fieldsOpen" class="field-index">
          <span v-for="field in placeholderList(viewing)" :key="field">{{ wrapField(field) }}</span>
          <div v-if="!placeholderList(viewing).length" class="empty">正文没有要素占位符</div>
        </div>
        <TemplatePaper v-else :text="viewing.content || ''" />
      </div>
    </ReaderSplit>
    <!-- 新建模板 -->
    <Modal :visible="createVisible" title="新建模板" width="720px" @close="createVisible = false">
      <div v-if="formError" class="error-box">{{ formError }}</div>
      <div class="grid-2">
        <div class="form-item">
          <label class="form-label" for="createForm.name">模板名称</label>
          <input id="createForm.name" v-model.trim="createForm.name" class="input" />
        </div>
        <div class="form-item">
          <label class="form-label" for="createForm.category">分类</label>
          <select id="createForm.category" v-model="createForm.category" class="select">
            <option value="">请选择</option>
            <option v-for="item in TEMPLATE_CATEGORIES" :key="item.value" :value="item.value">
              {{ item.label }}
            </option>
          </select>
        </div>
      </div>
      <div class="form-item">
        <label class="form-label" for="createForm.applicableScope">适用范围</label>
        <input id="createForm.applicableScope" v-model.trim="createForm.applicableScope" class="input" />
      </div>
      <div class="form-item">
        <label class="form-label" for="createForm.officialTemplateId"
          >关联全国合同示范文本（可选，关联后作为比对基准）</label
        >
        <select id="createForm.officialTemplateId" v-model="createForm.officialTemplateId" class="select">
          <option value="">不关联</option>
          <option v-for="item in officialTemplates" :key="item.id" :value="item.id">
            {{ item.name }}<template v-if="item.gfNo">（{{ item.gfNo }}）</template>
          </option>
        </select>
      </div>
      <div v-if="officialError" role="alert" class="error-box">
        {{ officialError }} <button class="link-btn" @click="loadOfficialTemplates">重试</button>
      </div>
      <div class="form-item">
        <label class="form-label" for="createForm.content"
          >正文（要素占位符使用双花括号，例如 {{ placeholderHint }}）</label
        >
        <textarea
          id="createForm.content"
          v-model="createForm.content"
          class="textarea"
          style="min-height: 260px"
        ></textarea>
      </div>
      <template #footer>
        <button class="btn" @click="createVisible = false">取消</button>
        <button class="btn btn-primary" :disabled="submitting" @click="submitCreate">保存</button>
      </template>
    </Modal>

    <!-- 发布新版本 -->
    <Modal :visible="versionVisible" title="发布新版本" width="720px" @close="versionVisible = false">
      <div v-if="formError" class="error-box">{{ formError }}</div>
      <div v-if="versionTarget" class="publish-note">
        {{ versionTarget.name }}（{{ labelOf(TEMPLATE_CATEGORIES, versionTarget.category) }}）当前版本 v{{
          versionTarget.version
        }}，发布后会停用同名旧版本，历史合同仍引用原版本。
      </div>
      <div class="form-item">
        <label class="form-label" for="versionForm.applicableScope">适用范围</label>
        <input id="versionForm.applicableScope" v-model.trim="versionForm.applicableScope" class="input" />
      </div>
      <div class="form-item">
        <label class="form-label" for="versionForm.content">新版本正文</label>
        <textarea
          id="versionForm.content"
          v-model="versionForm.content"
          class="textarea"
          style="min-height: 260px"
        ></textarea>
      </div>
      <template #footer>
        <button class="btn" @click="versionVisible = false">取消</button>
        <button class="btn btn-primary" :disabled="submitting" @click="submitVersion">发布</button>
      </template>
    </Modal>
  </div>
</template>

<script setup>
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import ReaderSplit from '../components/ReaderSplit.vue'
import TemplatePaper from '../components/TemplatePaper.vue'
import { ICONS } from '../icons'
import Modal from '../components/Modal.vue'
import { api } from '../api'
import { hasPerm } from '../session'
import { TEMPLATE_CATEGORIES, TEMPLATE_STATUS, labelOf, parseJsonField } from '../constants'
import { toast } from '../ui'

const canWrite = computed(() => hasPerm('template:write'))

const placeholderHint = '{{相对方名称}}'

const filters = reactive({ category: '', status: '', keyword: '' })
const list = ref([])
const loading = ref(false)
const errorMessage = ref('')
const submitting = ref(false)

const reader = ref(null)
const selectedId = ref(null)
const fieldsOpen = ref(false)
const matched = computed(() => {
  const query = filters.keyword.trim().toLowerCase()
  return list.value.filter(
    (item) =>
      (!filters.category || filters.category === item.category) &&
      [item.name, item.applicableScope].some((value) => (value || '').toLowerCase().includes(query))
  )
})
const statuses = computed(() =>
  [{ value: '', label: '全部' }, ...TEMPLATE_STATUS].map((s) => ({
    ...s,
    count: matched.value.filter((item) => !s.value || item.status === s.value).length
  }))
)
const filtered = computed(() =>
  matched.value.filter((item) => !filters.status || filters.status === item.status)
)
const viewing = computed(
  () => filtered.value.find((item) => item.id === selectedId.value) || filtered.value[0]
)
const placeholderList = (item) => parseJsonField(item.placeholders, [])
const wrapField = (field) => '{{' + field + '}}'

const createVisible = ref(false)
const createForm = reactive({
  name: '',
  category: '',
  applicableScope: '',
  content: '',
  officialTemplateId: ''
})

/** 全国合同示范文本库条目：仅在新建/编辑模板时用于选择比对基准 */
const officialTemplates = ref([])

const versionVisible = ref(false)
const versionTarget = ref(null)
const versionForm = reactive({ content: '', applicableScope: '' })

const formError = ref('')

const officialError = ref('')
async function loadOfficialTemplates() {
  if (officialTemplates.value.length) {
    return
  }
  try {
    officialError.value = ''
    officialTemplates.value = (await api.legal.officialTemplates({})) || []
  } catch (e) {
    officialError.value = e.message
  }
}

async function load() {
  loading.value = true
  errorMessage.value = ''
  try {
    list.value = (await api.templates.list({})) || []
  } catch (e) {
    errorMessage.value = e.message
  } finally {
    loading.value = false
  }
}

function reset() {
  filters.category = ''
  filters.status = ''
  filters.keyword = ''
}

function openView(item) {
  selectedId.value = item.id
  reader.value?.open()
}

async function revealCreated(created) {
  reset()
  selectedId.value = created.id
  fieldsOpen.value = false
  await load()
  await nextTick()
  reader.value?.open()
}

function openCreate() {
  formError.value = ''
  createForm.name = ''
  createForm.category = ''
  createForm.applicableScope = ''
  createForm.content = ''
  createForm.officialTemplateId = ''
  createVisible.value = true
  loadOfficialTemplates()
}

async function submitCreate() {
  formError.value = ''
  submitting.value = true
  try {
    const created = await api.templates.create({
      name: createForm.name,
      category: createForm.category,
      applicableScope: createForm.applicableScope,
      content: createForm.content,
      officialTemplateId: createForm.officialTemplateId || undefined
    })
    toast('模板已创建', 'success')
    createVisible.value = false
    await revealCreated(created)
  } catch (e) {
    formError.value = e.message
  } finally {
    submitting.value = false
  }
}

function openVersion(item) {
  formError.value = ''
  versionTarget.value = item
  versionForm.content = item.content || ''
  versionForm.applicableScope = item.applicableScope || ''
  versionVisible.value = true
}

async function submitVersion() {
  if (!versionTarget.value) {
    return
  }
  formError.value = ''
  submitting.value = true
  try {
    const created = await api.templates.publishVersion(versionTarget.value.id, {
      content: versionForm.content,
      applicableScope: versionForm.applicableScope
    })
    toast('已发布新版本 v' + created.version, 'success')
    versionVisible.value = false
    await revealCreated(created)
  } catch (e) {
    formError.value = e.message
  } finally {
    submitting.value = false
  }
}

async function toggleStatus(item) {
  submitting.value = true
  try {
    const next = item.status === 'ENABLED' ? 'DISABLED' : 'ENABLED'
    await api.templates.update(item.id, { status: next })
    toast(next === 'ENABLED' ? '模板已启用' : '模板已停用', 'success')
    await load()
  } catch (e) {
    toast(e.message, 'error')
  } finally {
    submitting.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.template-desk {
  height: max(580px, calc(100dvh - var(--head) - 2 * var(--inset)));
}
.template-desk > .toolbar {
  padding-block: 16px;
}
.template-heading {
  padding: var(--gap) var(--gap) 8px;
  overflow-wrap: anywhere;
}
.template-heading h2 {
  font-size: 19px;
}
.template-heading .muted {
  margin-top: 6px;
  font-size: 12px;
  gap: 6px;
}
.preview-tabs {
  padding-block: 8px 13px;
}
.template-scroll {
  flex: 1;
  overflow: auto;
  padding: var(--gap);
  background: #fafaf8;
}
.field-index {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}
.field-index span {
  padding: 5px 10px;
  border: 1px solid var(--line);
  background: white;
  border-radius: 5px;
  overflow-wrap: anywhere;
}
.publish-note {
  background: var(--fill);
  color: var(--text-secondary);
  padding: 12px;
  border-radius: 6px;
  margin-bottom: 14px;
}
@media (max-width: 840px) {
  .template-desk .search-field {
    width: auto;
    flex: 1;
  }
  .template-desk .toolset {
    gap: 7px;
  }
}
@media (max-height: 640px) {
  .template-desk {
    height: 700px;
  }
}
</style>
