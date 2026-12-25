<template>
  <div>
    <div class="panel">
      <div class="panel-head">
        <span class="panel-title">筛选</span>
        <div class="row">
          <button v-if="canWrite" class="btn btn-primary" @click="openCreate">新建模板</button>
          <button class="btn" @click="load">查询</button>
          <button class="btn btn-plain" @click="reset">重置</button>
        </div>
      </div>
      <div class="panel-body">
        <div class="grid-3">
          <div class="form-item">
            <label class="form-label">分类</label>
            <select v-model="filters.category" class="select">
              <option value="">全部分类</option>
              <option v-for="item in TEMPLATE_CATEGORIES" :key="item.value" :value="item.value">
                {{ item.label }}
              </option>
            </select>
          </div>
          <div class="form-item">
            <label class="form-label">状态</label>
            <select v-model="filters.status" class="select">
              <option value="">全部状态</option>
              <option v-for="item in TEMPLATE_STATUS" :key="item.value" :value="item.value">
                {{ item.label }}
              </option>
            </select>
          </div>
          <div class="form-item">
            <label class="form-label">模板名称</label>
            <input v-model.trim="filters.keyword" class="input" placeholder="按名称模糊查询" />
          </div>
        </div>
      </div>
    </div>

    <div class="panel">
      <div class="panel-head">
        <span class="panel-title">模板列表（{{ list.length }}）</span>
        <span class="muted">模板按版本存储，发布新版本不会修改历史合同引用的版本</span>
      </div>
      <div class="panel-body tight">
        <div v-if="errorMessage" class="error-box" style="margin: 12px">{{ errorMessage }}</div>
        <div v-else-if="loading" class="empty">加载中…</div>
        <div v-else-if="!list.length" class="empty">暂无模板</div>
        <div v-else class="table-wrap">
          <table class="table">
            <thead>
              <tr>
                <th>模板名称</th>
                <th>分类</th>
                <th>示范文本依据</th>
                <th class="num">版本</th>
                <th>适用范围</th>
                <th>状态</th>
                <th>占位符</th>
                <th>创建时间</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in list" :key="item.id">
                <td>{{ item.name }}</td>
                <td class="nowrap">{{ labelOf(TEMPLATE_CATEGORIES, item.category) }}</td>
                <td>
                  <template v-if="item.officialName">
                    <div>
                      {{ item.officialName }}
                      <span v-if="item.baselineFlag === 1" class="tag tag-strong">比对基准</span>
                    </div>
                    <div class="muted">{{ item.gfNo || '未标注 GF 编号' }}</div>
                    <a v-if="item.officialUrl" :href="item.officialUrl" target="_blank" rel="noopener">官方原文</a>
                  </template>
                  <span v-else class="muted">未关联</span>
                </td>
                <td class="num">v{{ item.version }}</td>
                <td>{{ item.applicableScope || '-' }}</td>
                <td class="nowrap">
                  <span class="tag" :class="{ 'tag-strong': item.status === 'ENABLED' }">
                    {{ labelOf(TEMPLATE_STATUS, item.status) }}
                  </span>
                </td>
                <td>{{ placeholderText(item) }}</td>
                <td class="nowrap">{{ item.createdAt }}</td>
                <td class="nowrap">
                  <div class="row">
                    <button class="btn btn-sm" @click="openView(item)">查看正文</button>
                    <button v-if="canWrite" class="btn btn-sm" @click="openVersion(item)">发布新版本</button>
                    <button
                      v-if="canWrite"
                      class="btn btn-sm"
                      :disabled="submitting"
                      @click="toggleStatus(item)"
                    >
                      {{ item.status === 'ENABLED' ? '停用' : '启用' }}
                    </button>
                  </div>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </div>

    <!-- 查看正文 -->
    <Modal :visible="viewVisible" title="模板正文" width="720px" @close="viewVisible = false">
      <div v-if="viewing">
        <div class="desc" style="margin-bottom: 12px">
          <div class="desc-item">
            <span class="desc-label">模板名称</span>
            <span class="desc-value">{{ viewing.name }}</span>
          </div>
          <div class="desc-item">
            <span class="desc-label">分类 / 版本</span>
            <span class="desc-value">
              {{ labelOf(TEMPLATE_CATEGORIES, viewing.category) }} / v{{ viewing.version }}
            </span>
          </div>
          <div class="desc-item">
            <span class="desc-label">适用范围</span>
            <span class="desc-value">{{ viewing.applicableScope || '-' }}</span>
          </div>
          <div class="desc-item">
            <span class="desc-label">示范文本依据</span>
            <span class="desc-value">
              {{ viewing.officialName || '未关联全国合同示范文本库' }}
              <span v-if="viewing.gfNo">（{{ viewing.gfNo }}）</span>
            </span>
          </div>
        </div>
        <div class="form-label">占位符</div>
        <div class="notice-box">{{ placeholderText(viewing) }}</div>
        <div class="form-label">正文</div>
        <div class="doc-view">{{ viewing.content }}</div>
      </div>
    </Modal>

    <!-- 新建模板 -->
    <Modal :visible="createVisible" title="新建模板" width="720px" @close="createVisible = false">
      <div v-if="formError" class="error-box">{{ formError }}</div>
      <div class="grid-2">
        <div class="form-item">
          <label class="form-label">模板名称</label>
          <input v-model.trim="createForm.name" class="input" />
        </div>
        <div class="form-item">
          <label class="form-label">分类</label>
          <select v-model="createForm.category" class="select">
            <option value="">请选择</option>
            <option v-for="item in TEMPLATE_CATEGORIES" :key="item.value" :value="item.value">
              {{ item.label }}
            </option>
          </select>
        </div>
      </div>
      <div class="form-item">
        <label class="form-label">适用范围</label>
        <input v-model.trim="createForm.applicableScope" class="input" />
      </div>
      <div class="form-item">
        <label class="form-label">关联全国合同示范文本（可选，关联后作为比对基准）</label>
        <select v-model="createForm.officialTemplateId" class="select">
          <option value="">不关联</option>
          <option v-for="item in officialTemplates" :key="item.id" :value="item.id">
            {{ item.name }}<template v-if="item.gfNo">（{{ item.gfNo }}）</template>
          </option>
        </select>
      </div>
      <div class="form-item">
        <label class="form-label">正文（要素占位符使用双花括号，例如 {{ placeholderHint }}）</label>
        <textarea v-model="createForm.content" class="textarea" style="min-height: 260px"></textarea>
      </div>
      <template #footer>
        <button class="btn" @click="createVisible = false">取消</button>
        <button class="btn btn-primary" :disabled="submitting" @click="submitCreate">保存</button>
      </template>
    </Modal>

    <!-- 发布新版本 -->
    <Modal :visible="versionVisible" title="发布新版本" width="720px" @close="versionVisible = false">
      <div v-if="formError" class="error-box">{{ formError }}</div>
      <div v-if="versionTarget" class="notice-box">
        {{ versionTarget.name }}（{{ labelOf(TEMPLATE_CATEGORIES, versionTarget.category) }}）当前版本
        v{{ versionTarget.version }}，发布后生成 v{{ versionTarget.version + 1 }} 并停用旧版本。
      </div>
      <div class="form-item">
        <label class="form-label">适用范围</label>
        <input v-model.trim="versionForm.applicableScope" class="input" />
      </div>
      <div class="form-item">
        <label class="form-label">新版本正文</label>
        <textarea v-model="versionForm.content" class="textarea" style="min-height: 260px"></textarea>
      </div>
      <template #footer>
        <button class="btn" @click="versionVisible = false">取消</button>
        <button class="btn btn-primary" :disabled="submitting" @click="submitVersion">发布</button>
      </template>
    </Modal>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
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

const viewing = ref(null)
const viewVisible = ref(false)

const createVisible = ref(false)
const createForm = reactive({ name: '', category: '', applicableScope: '', content: '', officialTemplateId: '' })

/** 全国合同示范文本库条目：仅在新建/编辑模板时用于选择比对基准 */
const officialTemplates = ref([])

const versionVisible = ref(false)
const versionTarget = ref(null)
const versionForm = reactive({ content: '', applicableScope: '' })

const formError = ref('')

function placeholderText(item) {
  const list = parseJsonField(item.placeholders, [])
  return list.length ? list.join('、') : '-'
}

/** 示范文本库条目按分类动态加载，避免一次性拉全量五百余条 */
async function loadOfficialTemplates() {
  if (officialTemplates.value.length) {
    return
  }
  try {
    officialTemplates.value = (await api.legal.officialTemplates({})) || []
  } catch (e) {
    officialTemplates.value = []
  }
}

async function load() {
  loading.value = true
  errorMessage.value = ''
  try {
    list.value = await api.templates.list({
      category: filters.category,
      status: filters.status,
      keyword: filters.keyword
    })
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
  load()
}

function openView(item) {
  viewing.value = item
  viewVisible.value = true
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
    await api.templates.create({
      name: createForm.name,
      category: createForm.category,
      applicableScope: createForm.applicableScope,
      content: createForm.content,
      officialTemplateId: createForm.officialTemplateId || undefined
    })
    toast('模板已创建', 'success')
    createVisible.value = false
    load()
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
    load()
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
    load()
  } catch (e) {
    toast(e.message, 'error')
  } finally {
    submitting.value = false
  }
}

onMounted(load)
</script>
