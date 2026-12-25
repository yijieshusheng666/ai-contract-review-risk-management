<template>
  <div>
    <div class="panel">
      <div class="panel-head">
        <span class="panel-title">法律依据知识库</span>
        <span class="muted">
          资料来源均为官方免费站点，正式引用前请以标准文本为准
        </span>
      </div>
      <div class="panel-body">
        <div class="notice-box">
          <div v-for="(text, key) in noticeList" :key="key">{{ text }}</div>
        </div>
        <div class="tabs" style="margin-top: 12px">
          <div
            v-for="tab in TABS"
            :key="tab.value"
            class="tab"
            :class="{ active: activeTab === tab.value }"
            @click="switchTab(tab.value)"
          >
            {{ tab.label }}
          </div>
        </div>
      </div>
    </div>

    <!-- 来源目录 -->
    <div v-if="activeTab === 'sources'" class="panel">
      <div class="panel-head">
        <span class="panel-title">来源目录（{{ sources.length }}）</span>
        <div class="row">
          <button class="btn" @click="loadSources">刷新</button>
        </div>
      </div>
      <div class="panel-body">
        <div class="grid-4">
          <div class="form-item">
            <label class="form-label">来源类型</label>
            <select v-model="sourceFilter.sourceType" class="select" @change="loadSources">
              <option value="">全部类型</option>
              <option v-for="item in sourceTypes" :key="item.code" :value="item.code">
                {{ item.label }}
              </option>
            </select>
          </div>
          <div class="form-item">
            <label class="form-label">名称 / 文号 / 版本</label>
            <input
              v-model.trim="sourceFilter.keyword"
              class="input"
              placeholder="如 民法典、法释〔2023〕13号"
              @keyup.enter="loadSources"
            />
          </div>
          <div class="form-item">
            <label class="form-label">效力范围</label>
            <select v-model="sourceFilter.onlyValid" class="select" @change="loadSources">
              <option :value="false">含已废止（用于核对）</option>
              <option :value="true">仅现行有效与已修正</option>
            </select>
          </div>
          <div class="form-item">
            <label class="form-label">&nbsp;</label>
            <button class="btn btn-primary" @click="loadSources">查询</button>
          </div>
        </div>
      </div>
      <div class="panel-body tight">
        <div v-if="loading" class="empty">加载中…</div>
        <div v-else-if="!sources.length" class="empty">暂无来源记录</div>
        <div v-else class="table-wrap">
          <table class="table">
            <thead>
              <tr>
                <th>来源名称</th>
                <th>类型</th>
                <th>发布机关</th>
                <th>文号 / 版本</th>
                <th>发布 / 施行</th>
                <th>效力状态</th>
                <th class="num">条文</th>
                <th>链接</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in sources" :key="item.id">
                <td>
                  <div>{{ item.name }}</div>
                  <div v-if="item.obtainDept" class="muted">行业文本获取：{{ item.obtainDept }}</div>
                </td>
                <td class="nowrap">{{ item.typeLabel }}</td>
                <td>{{ item.authority || '-' }}</td>
                <td>{{ item.docNo || '-' }}<span v-if="item.versionNo" class="muted">（{{ item.versionNo }}）</span></td>
                <td class="nowrap">
                  {{ item.publishDate || '-' }}<br />
                  <span class="muted">{{ item.effectiveDate || '未标注施行日期' }}</span>
                </td>
                <td class="nowrap">
                  <span class="tag" :class="validityClass(item.validity)">{{ item.validityLabel }}</span>
                  <div v-if="item.abolishDate" class="muted">废止 {{ item.abolishDate }}</div>
                </td>
                <td class="num">{{ item.provisionCount }}</td>
                <td class="nowrap">
                  <a v-if="item.officialUrl" :href="item.officialUrl" target="_blank" rel="noopener">官方原文</a>
                  <span v-else class="muted">-</span>
                  <div v-if="item.mirrorUrl">
                    <a :href="item.mirrorUrl" target="_blank" rel="noopener">镜像</a>
                  </div>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
      <div class="panel-body">
        <div class="muted">
          说明：效力状态按库内元数据标注，已废止的来源保留在库中仅用于核对历史合同引用的有效性。
          <span v-if="industrySources.length">
            行业专用文本需到对应主管部门获取：
            <span v-for="(s, i) in industrySources" :key="s.id">
              {{ s.name }}（{{ s.obtainDept }}）<span v-if="i < industrySources.length - 1">；</span>
            </span>
          </span>
        </div>
      </div>
    </div>

    <!-- 条文检索 -->
    <div v-if="activeTab === 'provisions'" class="panel">
      <div class="panel-head">
        <span class="panel-title">条文检索（{{ provisions.length }}）</span>
        <span class="muted">引用时系统同时返回核对提示，不可省略</span>
      </div>
      <div class="panel-body">
        <div class="grid-4">
          <div class="form-item">
            <label class="form-label">依据主题</label>
            <select v-model="provisionFilter.topic" class="select" @change="loadProvisions">
              <option value="">全部主题</option>
              <option v-for="item in topics" :key="item.code" :value="item.code">{{ item.label }}</option>
            </select>
          </div>
          <div class="form-item">
            <label class="form-label">所属来源</label>
            <select v-model="provisionFilter.sourceId" class="select" @change="loadProvisions">
              <option value="">全部来源</option>
              <option v-for="item in sources" :key="item.id" :value="item.id">{{ item.name }}</option>
            </select>
          </div>
          <div class="form-item">
            <label class="form-label">关键词</label>
            <input
              v-model.trim="provisionFilter.keyword"
              class="input"
              placeholder="如 违约金、格式条款、提示说明"
              @keyup.enter="loadProvisions"
            />
          </div>
          <div class="form-item">
            <label class="form-label">&nbsp;</label>
            <button class="btn btn-primary" @click="loadProvisions">检索</button>
          </div>
        </div>
      </div>
      <div class="panel-body tight">
        <div v-if="loading" class="empty">加载中…</div>
        <div v-else-if="!provisions.length" class="empty">未检索到条文</div>
        <div v-else class="table-wrap">
          <table class="table">
            <thead>
              <tr>
                <th style="width: 190px">出处</th>
                <th>条文内容</th>
                <th style="width: 180px">审查要点</th>
                <th style="width: 90px">效力</th>
                <th style="width: 120px">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in provisions" :key="item.id">
                <td>
                  <div>{{ item.citation }}</div>
                  <div class="muted">{{ item.topicLabel }}</div>
                </td>
                <td>
                  <div>{{ item.content }}</div>
                  <div v-if="item.citationNotice" class="muted">{{ item.citationNotice }}</div>
                </td>
                <td>{{ item.businessNote || '-' }}</td>
                <td class="nowrap">
                  <span class="tag" :class="validityClass(item.validity)">{{ item.validityLabel }}</span>
                </td>
                <td class="nowrap">
                  <button class="btn btn-sm" @click="openCitation(item.id)">正式引用</button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </div>

    <!-- 示范文本库 -->
    <div v-if="activeTab === 'templates'" class="panel">
      <div class="panel-head">
        <span class="panel-title">全国合同示范文本库（{{ officialTemplates.length }}）</span>
        <a href="https://htsfwb.samr.gov.cn" target="_blank" rel="noopener">前往市场监管总局示范文本库下载原文</a>
      </div>
      <div class="panel-body">
        <div class="grid-4">
          <div class="form-item">
            <label class="form-label">分类</label>
            <select v-model="templateFilter.category" class="select" @change="loadOfficialTemplates">
              <option value="">全部分类</option>
              <option v-for="item in OFFICIAL_CATEGORIES" :key="item.value" :value="item.value">
                {{ item.label }}
              </option>
            </select>
          </div>
          <div class="form-item">
            <label class="form-label">名称 / GF 编号</label>
            <input
              v-model.trim="templateFilter.keyword"
              class="input"
              placeholder="如 GF—2025—2614"
              @keyup.enter="loadOfficialTemplates"
            />
          </div>
          <div class="form-item">
            <label class="form-label">废止文本</label>
            <select v-model="templateFilter.includeAbolished" class="select" @change="loadOfficialTemplates">
              <option :value="false">不显示已废止</option>
              <option :value="true">显示已废止（核对用）</option>
            </select>
          </div>
          <div class="form-item">
            <label class="form-label">&nbsp;</label>
            <button class="btn btn-primary" @click="loadOfficialTemplates">查询</button>
          </div>
        </div>
      </div>
      <div class="panel-body tight">
        <div v-if="loading" class="empty">加载中…</div>
        <div v-else-if="!officialTemplates.length" class="empty">暂无示范文本</div>
        <div v-else class="table-wrap">
          <table class="table">
            <thead>
              <tr>
                <th>示范文本名称</th>
                <th class="nowrap">GF 编号</th>
                <th class="nowrap">分类</th>
                <th class="nowrap">发布 / 施行</th>
                <th class="nowrap">效力</th>
                <th>风险提示与重点条款</th>
                <th class="nowrap">原文</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in officialTemplates" :key="item.id">
                <td>
                  <div>{{ item.name }}</div>
                  <div v-if="item.industryOnly" class="muted">
                    行业专用，获取部门：{{ item.obtainDept || '对应主管部门' }}
                  </div>
                </td>
                <td class="nowrap">{{ item.gfNo || '-' }}</td>
                <td class="nowrap">{{ item.categoryLabel }}</td>
                <td class="nowrap">
                  {{ item.publishDate || '-' }}<br />
                  <span class="muted">{{ item.effectiveDate || '-' }}</span>
                </td>
                <td class="nowrap">
                  <span class="tag" :class="validityClass(item.validity)">{{ item.validityLabel }}</span>
                  <div v-if="item.versionNo" class="muted">{{ item.versionNo }}</div>
                </td>
                <td>
                  <div v-if="item.riskNotice" class="muted">风险提示：{{ item.riskNotice }}</div>
                  <div v-if="item.keyClauses && item.keyClauses.length">
                    重点条款：{{ item.keyClauses.join('、') }}
                  </div>
                  <div v-if="item.sealNote" class="muted">签章规范：{{ item.sealNote }}</div>
                  <div v-if="item.equalityNote" class="muted">对等性：{{ item.equalityNote }}</div>
                </td>
                <td class="nowrap">
                  <a v-if="item.docUrl" :href="item.docUrl" target="_blank" rel="noopener">下载</a>
                  <span v-else class="muted">-</span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
      <div class="panel-body">
        <div class="notice-box">
          <div v-if="notices.templateNature">{{ notices.templateNature }}</div>
          <div v-if="notices.baselineBasis">{{ notices.baselineBasis }}</div>
          <div v-if="notices.industryOnly">{{ notices.industryOnly }}</div>
        </div>
      </div>
    </div>

    <!-- 引用详情 -->
    <div v-if="citation" class="panel">
      <div class="panel-head">
        <span class="panel-title">正式引用</span>
        <button class="btn btn-plain btn-sm" @click="citation = null">关闭</button>
      </div>
      <div class="panel-body">
        <div class="desc">
          <div class="desc-item">
            <span class="desc-label">规范引用</span>
            <span class="desc-value">{{ citation.citation }}</span>
          </div>
          <div class="desc-item">
            <span class="desc-label">来源</span>
            <span class="desc-value">{{ citation.sourceName }}（{{ citation.sourceType }}）</span>
          </div>
          <div class="desc-item">
            <span class="desc-label">发布 / 施行</span>
            <span class="desc-value">{{ citation.publishDate || '-' }} / {{ citation.effectiveDate || '-' }}</span>
          </div>
          <div class="desc-item">
            <span class="desc-label">效力状态</span>
            <span class="desc-value">{{ citation.validityLabel }}</span>
          </div>
          <div class="desc-item">
            <span class="desc-label">条文原文</span>
            <span class="desc-value">{{ citation.content }}</span>
          </div>
        </div>
        <div v-if="citation.notices && citation.notices.length" class="notice-box" style="margin-top: 12px">
          <div v-for="(text, i) in citation.notices" :key="i">{{ text }}</div>
        </div>
        <div class="row" style="margin-top: 12px">
          <a v-if="citation.sourceUrl" :href="citation.sourceUrl" target="_blank" rel="noopener" class="btn btn-sm">
            打开官方原文
          </a>
          <button class="btn btn-sm btn-plain" @click="copyCitation">复制引用</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { api } from '../api'
import { toast } from '../ui'

const TABS = [
  { value: 'sources', label: '来源目录' },
  { value: 'provisions', label: '条文检索' },
  { value: 'templates', label: '示范文本库' }
]

const OFFICIAL_CATEGORIES = [
  { value: 'SALES', label: '买卖与销售' },
  { value: 'LEASE', label: '租赁' },
  { value: 'CONSTRUCTION', label: '建设工程' },
  { value: 'SERVICE', label: '服务与承揽' },
  { value: 'COMMISSION', label: '委托' },
  { value: 'CUSTODY', label: '保管与仓储' },
  { value: 'OTHER', label: '其他' }
]

const activeTab = ref('sources')
const loading = ref(false)
const sources = ref([])
const provisions = ref([])
const officialTemplates = ref([])
const sourceTypes = ref([])
const topics = ref([])
const notices = ref({})
const citation = ref(null)

const sourceFilter = reactive({ sourceType: '', keyword: '', onlyValid: false })
const provisionFilter = reactive({ topic: '', sourceId: '', keyword: '' })
const templateFilter = reactive({ category: '', keyword: '', includeAbolished: false })

const noticeList = computed(() => Object.values(notices.value).filter(Boolean))
const industrySources = computed(() => sources.value.filter((s) => s.obtainDept))

function validityClass(validity) {
  if (validity === 'ABOLISHED') {
    return 'tag-muted'
  }
  if (validity === 'VALID') {
    return 'tag-strong'
  }
  return ''
}

async function loadNotices() {
  try {
    notices.value = (await api.legal.notices()) || {}
  } catch (e) {
    notices.value = {}
  }
}

async function loadDictionaries() {
  try {
    sourceTypes.value = (await api.legal.sourceTypes()) || []
    topics.value = (await api.legal.topics()) || []
  } catch (e) {
    sourceTypes.value = []
    topics.value = []
  }
}

async function loadSources() {
  loading.value = true
  try {
    sources.value =
      (await api.legal.sources({
        sourceType: sourceFilter.sourceType || undefined,
        keyword: sourceFilter.keyword || undefined,
        onlyValid: sourceFilter.onlyValid ? true : undefined
      })) || []
  } catch (e) {
    sources.value = []
    toast(e.message, 'error')
  } finally {
    loading.value = false
  }
}

async function loadProvisions() {
  loading.value = true
  try {
    provisions.value =
      (await api.legal.provisions({
        topic: provisionFilter.topic || undefined,
        sourceId: provisionFilter.sourceId || undefined,
        keyword: provisionFilter.keyword || undefined
      })) || []
  } catch (e) {
    provisions.value = []
    toast(e.message, 'error')
  } finally {
    loading.value = false
  }
}

async function loadOfficialTemplates() {
  loading.value = true
  try {
    officialTemplates.value =
      (await api.legal.officialTemplates({
        category: templateFilter.category || undefined,
        keyword: templateFilter.keyword || undefined,
        includeAbolished: templateFilter.includeAbolished ? true : undefined
      })) || []
  } catch (e) {
    officialTemplates.value = []
    toast(e.message, 'error')
  } finally {
    loading.value = false
  }
}

async function openCitation(id) {
  try {
    citation.value = await api.legal.citation(id)
  } catch (e) {
    toast(e.message, 'error')
  }
}

async function copyCitation() {
  const text = citation.value && citation.value.citation
  if (!text) {
    return
  }
  try {
    await navigator.clipboard.writeText(text)
    toast('已复制引用', 'success')
  } catch (e) {
    toast('复制失败，请手动选择文本复制', 'error')
  }
}

function switchTab(value) {
  activeTab.value = value
  if (value === 'sources' && !sources.value.length) {
    loadSources()
  }
  if (value === 'provisions' && !provisions.value.length) {
    if (!sources.value.length) {
      loadSources()
    }
    loadProvisions()
  }
  if (value === 'templates' && !officialTemplates.value.length) {
    loadOfficialTemplates()
  }
}

onMounted(() => {
  loadNotices()
  loadDictionaries()
  loadSources()
})
</script>
