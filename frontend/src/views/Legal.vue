<template>
  <div class="stack">
    <Teleport to="#page-actions">
      <button
        v-if="hasPerm('rule:write')"
        class="btn btn-primary"
        @click="() => { importing = true; pending = null }"
      >
        <span class="icon" v-html="ICONS.plus"></span>导入依据
      </button>
    </Teleport>
    <div class="sheet toolbar">
      <div class="switcher segment">
        <button
          v-for="[key, label] in tabs"
          :key="key"
          :class="{ on: tab === key }"
          :aria-pressed="tab === key"
          @click="switchTo(key)"
        >
          {{ label }}
        </button>
      </div>
      <label class="search-field"
        ><span class="icon" v-html="ICONS.search"></span>
        <input
          v-model.trim="keyword"
          aria-label="检索依据"
          type="search"
          placeholder="搜索法规名称、条款号或关键词（例如：民法典 584）"
        />
      </label>
      <button
        class="btn icon-btn"
        title="筛选"
        aria-label="筛选"
        @click="more = !more"
        v-html="ICONS.filters"
      ></button>
      <div v-if="more || topic || type || valid" class="toolset">
        <select v-if="!isRules" class="select" aria-label="来源分类" v-model="type">
          <option value="">全部分类</option>
          <option v-for="label in types" :key="label">{{ label }}</option>
        </select>
        <select v-if="showArticles" class="select" aria-label="条款主题" v-model="topic">
          <option value="">全部主题</option>
          <option v-for="label in topics" :key="label">{{ label }}</option>
        </select>
        <label v-if="!isRules"><input v-model="valid" type="checkbox" /> 仅现行有效</label>
        <button class="text-btn" @click="switchTo(tab)">重置</button>
      </div>
    </div>
    <div class="error-box" v-if="error">{{ error }} <button class="text-btn" @click="load">重试</button></div>
    <div v-else-if="loading" class="empty">加载依据库…</div>
    <div v-else-if="!active" class="sheet empty">未找到匹配的依据</div>
    <div v-else class="reader">
      <nav class="sheet directory" aria-label="依据目录">
        <button
          v-for="item in filtered"
          :key="item.id"
          :class="{ current: item.id === active.id }"
          :aria-current="item.id === active.id"
          @click="selected = item.id"
        >
          <b>{{ item.name || item.ruleName }}</b>
          <span v-if="showArticles"
            >{{ item.effectiveDate ? item.effectiveDate + ' 施行' : item.typeLabel }} · 收录
            {{ item.provisionCount }} 条</span
          >
          <span v-else-if="isRules"
            >{{ riskText(item.riskLevel) }} · {{ item.enabled ? '已启用' : '已停用' }}</span
          >
          <span v-else>{{ item.categoryLabel }} · {{ item.gfNo || item.versionNo }}</span>
        </button>
      </nav>
      <article class="sheet document" :key="tab + active.id">
        <header>
          <h2>{{ active.name || active.ruleName }}</h2>
          <div class="inline muted">
            <a v-if="official" :href="official" target="_blank" rel="noopener noreferrer"
              >{{ active.authority || '查看来源' }} ↗</a
            >
            <span v-else>{{ active.authority || '内部审查规范' }}</span>
            <span v-if="active.docNo">{{ active.docNo }}</span>
            <span class="pill" :class="{ valid: active.validity === 'VALID' || active.enabled }">{{
              isRules ? (active.enabled ? '已启用' : '已停用') : active.validityLabel
            }}</span>
          </div>
        </header>
        <template v-if="showArticles">
          <section v-for="p in active.articles" :key="p.id">
            <div class="inline">
              <h3>{{ p.articleNo }}　【{{ p.title }}】</h3>
              <button class="text-btn inline muted" @click="cite(p)">
                <span class="icon" v-html="ICONS.copy"></span>复制引用
              </button>
            </div>
            <p>{{ p.content }}</p>
            <div class="inline muted">
              <span>{{ p.topicLabel }}</span>
              <span class="count" v-for="r in linked(p)" :key="r.id">{{ r.ruleName }}</span>
            </div>
            <details v-if="p.businessNote || p.citationNotice">
              <summary>适用提示</summary>
              {{ p.businessNote }} {{ p.citationNotice }}
            </details>
          </section>
          <p v-if="!active.articles.length" class="muted">
            此来源仅收录目录信息，可通过发布机构链接核对原文。
          </p>
        </template>
        <section v-else-if="isRules">
          <h3>风险说明 · {{ riskText(active.riskLevel) }}</h3>
          <p>{{ active.riskDesc }}</p>
          <h3>修订建议</h3>
          <p>{{ active.suggestion }}</p>
          <h3>依据</h3>
          <p>{{ active.legalBasis || '未关联条文' }}</p>
        </section>
        <section v-else>
          <h3>{{ active.gfNo }}　{{ active.versionNo }}</h3>
          <p>{{ active.riskNotice }}</p>
          <p>{{ active.keyClauses?.join(' · ') }}</p>
          <p>{{ active.equalityNote }}</p>
          <p>{{ active.sealNote }}</p>
        </section>
        <p v-if="active.obtainDept">获取部门　{{ active.obtainDept }}</p>
        <p class="muted">{{ active.caveat }} {{ active.remark }}</p>
        <p class="muted" v-for="note in notes" :key="note">{{ note }}</p>
      </article>
    </div>
    <Modal :visible="!!citation" title="正式引用" @close="citation = null">
      <div v-if="citation">
        <p>{{ citation.citation }}</p>
        <p v-for="note in citation.notices" :key="note">{{ note }}</p>
      </div>
      <template #footer><button class="btn btn-primary" @click="copy">复制引用</button></template>
    </Modal>
    <Modal :visible="importing" title="导入内部审查依据" @close="importing = false">
      <p>选择一条 JSON 格式的内部审查规则。导入后默认为停用，请核对来源后到系统管理启用。</p>
      <details>
        <summary>查看导入字段</summary>
        <p>
          必填字段为 ruleName、clauseType、riskLevel、riskDesc、suggestion 和 legalBasis。规则比对还需要填写
          triggerExpr。可选字段包括 matchMode、basisTopic 和 sourceUrl。
        </p>
      </details>
      <input type="file" aria-label="选择规则文件" accept=".json" @change="preview" />
      <p v-if="pending">{{ pending.ruleName }} · {{ pending.legalBasis }}</p>
      <template #footer
        ><button class="btn" @click="importing = false">取消</button
        ><button class="btn btn-primary" :disabled="!pending || saving" @click="save">
          确认导入
        </button></template
      >
    </Modal>
  </div>
</template>
<script setup>
import { computed, ref, onMounted } from 'vue'
import { ICONS } from '../icons'
import { hasPerm } from '../session'
import { riskText } from '../constants'
import { api } from '../api'
import { toast } from '../ui'
import Modal from '../components/Modal.vue'

const tabs = [
  ['law', '法律法规'],
  ['judicial', '司法解释'],
  ['templates', '示范文本'],
  ['rules', '内部审查规范']
]
const tab = ref('law')
const sources = ref([]),
  rules = ref([]),
  templates = ref([]),
  provisions = ref([]),
  notes = ref([])
const citation = ref(null),
  loading = ref(true),
  error = ref(''),
  selected = ref(null)
const type = ref(''),
  topic = ref(''),
  valid = ref(false),
  more = ref(false),
  keyword = ref('')
const importing = ref(false),
  pending = ref(null),
  saving = ref(false)
const isRules = computed(() => tab.value === 'rules')
const showArticles = computed(() => ['law', 'judicial'].includes(tab.value))
const rows = computed(() => {
  if (isRules.value) return rules.value
  if (tab.value === 'templates') return templates.value
  return sources.value
    .filter((s) => (s.sourceType === 'JUDICIAL_INTERPRETATION') === (tab.value === 'judicial'))
    .sort((a, b) => b.provisionCount - a.provisionCount)
})
const types = computed(() => [...new Set(rows.value.map((r) => r.typeLabel || r.categoryLabel))])
const topics = computed(() => [...new Set(provisions.value.map((p) => p.topicLabel).filter(Boolean))])
function articleNumber(no) {
  const nums = '零一二三四五六七八九'
  const units = { 十: 10, 百: 100, 千: 1000 }
  let sum = 0,
    digit = 0
  for (const c of no || '') {
    if (nums.includes(c)) digit = nums.indexOf(c)
    if (units[c]) {
      sum += (digit || 1) * units[c]
      digit = 0
    }
  }
  return sum + digit
}
const filtered = computed(() => {
  const terms = keyword.value.toLowerCase().split(/\s+/)
  const matches = (text) => terms.every((w) => text.toLowerCase().includes(w))
  return rows.value.flatMap((r) => {
    if (
      (valid.value && r.validity !== 'VALID') ||
      (type.value && ![r.categoryLabel, r.typeLabel].includes(type.value))
    )
      return []
    const meta = [
      r.name,
      r.ruleName,
      r.legalBasis,
      r.riskDesc,
      r.gfNo,
      r.authority,
      r.categoryLabel,
      r.riskNotice
    ].join(' ')
    const articles = showArticles.value
      ? provisions.value.filter(
          (p) =>
            p.sourceName === r.name &&
            (!topic.value || topic.value === p.topicLabel) &&
            matches(
              [meta, p.articleNo, articleNumber(p.articleNo), p.title, p.content, p.businessNote].join(' ')
            )
        )
      : []
    return articles.length || (!topic.value && matches(meta)) ? [{ ...r, articles }] : []
  })
})
const active = computed(() => filtered.value.find((s) => s.id === selected.value) || filtered.value[0])
const official = computed(() => {
  const url = active.value?.officialUrl || active.value?.docUrl || active.value?.sourceUrl
  return /^https?:\/\//i.test(url) ? url : ''
})
function linked(p) {
  return rules.value.filter(
    (r) =>
      r.legalBasis?.includes(p.articleNo) && r.legalBasis.includes(p.sourceName.replace('中华人民共和国', ''))
  )
}
function switchTo(v) {
  tab.value = v
  selected.value = null
  keyword.value = ''
  topic.value = ''
  type.value = ''
  valid.value = false
  more.value = false
}
async function load() {
  loading.value = true
  error.value = ''
  try {
    const res = await Promise.all([
      api.legal.sources(),
      api.legal.provisions(),
      api.legal.officialTemplates({ includeAbolished: true }),
      api.clauseRules.list(),
      api.legal.notices()
    ])
    sources.value = res[0]
    provisions.value = res[1]
    templates.value = res[2]
    rules.value = res[3]
    notes.value = Object.values(res[4]).filter(Boolean)
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}
async function cite(p) {
  try {
    citation.value = await api.legal.citation(p.id)
  } catch (e) {
    toast(e.message, 'error')
  }
}
async function copy() {
  try {
    await navigator.clipboard.writeText(citation.value.citation)
    toast('已复制引用', 'success')
  } catch {
    toast('请手动选择引用文本复制', 'error')
  }
}
async function preview(event) {
  pending.value = null
  const file = event.target.files[0]
  if (!file) return
  try {
    if (file.size > 100000) throw new Error()
    const obj = JSON.parse(await file.text())
    const keys = [
      'ruleName',
      'clauseType',
      'triggerExpr',
      'riskLevel',
      'riskDesc',
      'suggestion',
      'matchMode',
      'legalBasis',
      'basisTopic',
      'sourceUrl'
    ]
    if (
      !['ruleName', 'clauseType', 'riskLevel', 'riskDesc', 'suggestion', 'legalBasis'].every(
        (k) => typeof obj[k] === 'string' && obj[k].trim()
      ) ||
      (obj.sourceUrl && !/^https?:\/\//i.test(obj.sourceUrl))
    )
      throw new Error()
    pending.value = Object.fromEntries(keys.filter((k) => typeof obj[k] === 'string').map((k) => [k, obj[k]]))
  } catch {
    toast('请核对规则 JSON 中的名称、条款类型、等级、说明、建议和依据字段', 'error')
  }
}
async function save() {
  saving.value = true
  try {
    const result = await api.clauseRules.create({ ...pending.value, enabled: 0 })
    rules.value.unshift(result)
    importing.value = false
    switchTo('rules')
    selected.value = result.id
    toast('已导入停用规则', 'success')
  } catch (e) {
    toast(e.message, 'error')
  } finally {
    saving.value = false
  }
}
onMounted(load)
</script>
<style scoped>
.toolbar {
  min-height: 67px;
  gap: 9px;
}
.search-field {
  width: min(370px, 100%);
  margin-left: auto;
}
.reader {
  display: grid;
  grid-template-columns: minmax(260px, 1fr) minmax(0, 2.03fr);
  gap: var(--gap);
}
.reader > .sheet {
  height: calc(100dvh - 236px);
  min-height: 420px;
  overflow: auto;
  scrollbar-width: thin;
}
.directory {
  padding: 14px 0;
}
.directory button {
  display: block;
  width: 100%;
  text-align: left;
  padding: 14px var(--gap);
  background: white;
  border: none;
  border-bottom: 1px solid var(--border);
}
.directory button:hover {
  background: #f8f8f6;
}
.directory .current {
  background: #eeedea;
  box-shadow: inset 4px 0 var(--ink);
}
.directory b {
  font-size: 14px;
  display: block;
  font-weight: 600;
  margin-bottom: 3px;
}
.directory span {
  color: #575755;
}
.document {
  padding: 28px;
}
.document h2 {
  font-size: 21px;
  font-weight: 700;
  margin-bottom: 5px;
}
.document h3 {
  font-size: 16px;
}
.document header {
  padding-bottom: 26px;
}
.document section {
  border-top: 1px solid var(--line);
  padding: 27px 0;
}
.document p {
  font-size: 14px;
  line-height: 1.8;
  white-space: pre-wrap;
}
.document .muted,
.document details {
  font-size: 12.5px;
  color: #646461;
}
details {
  margin-top: 10px;
}
summary {
  cursor: pointer;
}
.text-btn {
  margin-left: auto;
  gap: 5px;
}
@media (max-width: 840px) {
  .reader {
    grid-template-columns: minmax(0, 1fr);
  }
  .reader > .sheet {
    height: auto;
    min-height: 0;
  }
  .reader .directory {
    max-height: 180px;
  }
  .document {
    padding: 16px;
  }
  .search-field {
    width: auto;
    flex: 1;
    min-width: 180px;
  }
}
</style>
