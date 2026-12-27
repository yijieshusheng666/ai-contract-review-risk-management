<template>
  <div class="review-desk">
    <section class="sheet manuscript">
      <div class="view-tabs">
        <button
          v-for="[code, label] in views"
          :key="code"
          :class="{ on: mode === code }"
          @click="mode = code"
        >
          {{ label }}
        </button>
        <button @click="$emit('details')">合同详情</button>
        <span class="muted">版本 {{ detail.contract.currentVersion }}</span>
      </div>
      <div class="reader" ref="reader">
        <div v-if="mode === 'file'" class="sheet padded">
          <AttachmentPanel
            :contract-id="detail.contract.id"
            :list="attachments"
            :can-upload="upload"
            @uploaded="$emit('uploaded')"
          />
        </div>
        <div v-else-if="mode === 'diff'" class="paper">
          <h2>修订对比</h2>
          <div v-if="!risks.length" class="empty">暂无修订建议</div>
          <section v-for="r in risks" :key="r.id">
            <h3>{{ r.clauseNo }} · {{ r.ruleName }}</h3>
            <p class="marked HIGH">{{ r.clauseText || '原文未约定' }}</p>
            <p class="marked LOW">
              {{ r.modifiedText ? '复核修改' : '建议' }}　{{ r.modifiedText || r.suggestion }}
            </p>
          </section>
        </div>
        <div v-else class="paper">
          <h2 v-if="!detail.content?.trim().startsWith(detail.contract.title)">
            {{ detail.contract.title }}
          </h2>
          <template v-for="(part, i) in parts" :key="i">
            <section
              v-if="part.risk"
              :data-ref="part.seq"
              class="marked"
              :class="[part.risk.riskLevel, { selected: part.risk.clauseNo === current?.clauseNo }]"
            >
              <button @click="locate(part.risk)">{{ part.text }}</button>
            </section>
            <p v-else>{{ part.text }}</p>
          </template>
        </div>
      </div>
    </section>
    <section class="sheet checks">
      <h2>风险审查清单 ({{ risks.length }})</h2>
      <div class="view-tabs">
        <button v-for="t in levels" :key="t.key" :class="{ on: level === t.key }" @click="filter(t.key)">
          {{ t.label }} {{ t.count }}
        </button>
      </div>
      <div class="risk-list">
        <p v-if="review.semanticNotice" class="muted">{{ review.semanticNotice }}</p>
        <div v-if="!shown.length" class="empty">本次审查未识别到风险项</div>
        <section v-for="r in shown" :key="r.id" class="finding" :class="r.riskLevel">
          <button class="finding-head" :aria-expanded="opened === r.id" @click="toggle(r)">
            <span class="pill" :class="r.riskLevel">{{ riskText(r.riskLevel) }}</span>
            <strong>{{ r.ruleName || r.clauseNo }}</strong>
            <span v-if="r.legalBasis" class="basis cut" :title="r.legalBasis">{{ r.legalBasis }}</span>
            <span class="icon" :class="{ opened: opened === r.id }" v-html="ICONS.next"></span>
          </button>
          <div v-if="opened === r.id" class="explanation">
            <p>
              <button class="text-btn" @click="locate(r)">{{ r.clauseNo }}</button>　{{ r.riskDesc }}
            </p>
            <div class="suggestion">
              <b>建议修订</b>
              <p>{{ r.modifiedText || r.suggestion }}</p>
            </div>
            <a
              v-if="r.basisUrl && /^https?:\/\//i.test(r.basisUrl)"
              class="muted"
              :href="r.basisUrl"
              target="_blank"
              rel="noopener"
              >{{ r.legalBasis }} ↗</a
            >
            <span v-else-if="r.legalBasis" class="muted">{{ r.legalBasis }}</span>
            <p v-if="r.reviewResult">
              {{ labelOf(REVIEW_RESULTS, r.reviewResult) }} · {{ r.reviewerName }}　{{ r.rejectReason }}
            </p>
            <div class="actions" v-if="canReview && !r.reviewResult">
              <button class="btn" :disabled="busy" @click="$emit('decide', r, 'REJECTED')">驳回</button>
              <button class="btn" :disabled="busy" @click="$emit('decide', r, 'MODIFIED')">修改</button>
              <button class="btn btn-primary" :disabled="busy" @click="$emit('decide', r, 'ACCEPTED')">
                采纳建议
              </button>
            </div>
          </div>
        </section>
        <slot />
      </div>
      <footer>
        合同金额 <b>{{ yuan(detail.contract.amount) }}</b
        >　·　相对方 <b>{{ detail.partyName }}</b
        >　·　经办人 <b>{{ detail.ownerName }}</b>
      </footer>
    </section>
  </div>
</template>
<script setup>
import { computed, nextTick, ref } from 'vue'
import AttachmentPanel from './AttachmentPanel.vue'
import { ICONS } from '../icons'
import { RISK_LEVELS, REVIEW_RESULTS, labelOf, yuan, riskText } from '../constants'
const props = defineProps({
  detail: Object,
  review: Object,
  attachments: Array,
  upload: Boolean,
  canReview: Boolean,
  busy: Boolean
})
defineEmits(['details', 'uploaded', 'decide'])
const views = computed(() => [
  ['body', '正文预览'],
  ['diff', '修订对比'],
  ['file', '附件 (' + props.attachments.length + ')']
])
const mode = ref('body')
const reader = ref(null)
const level = ref('')
const risks = computed(() => props.review.riskItems || [])
const opened = ref(risks.value[0]?.id)
const current = computed(() => risks.value.find((r) => r.id === opened.value))
const levels = computed(() => [
  { key: '', label: '全部', count: risks.value.length },
  ...RISK_LEVELS.map((r) => ({
    key: r.value,
    label: r.label + '风险',
    count: risks.value.filter((i) => i.riskLevel === r.value).length
  })).filter((x) => x.count)
])
const shown = computed(() => risks.value.filter((r) => !level.value || r.riskLevel === level.value))
const parts = computed(() => {
  const text = props.detail.content || ''
  const result = []
  let cursor = 0
  for (const clause of props.review.clauses || []) {
    const { startOffset: start, endOffset: end, clauseNo, seq } = clause
    if (start == null || start < cursor || end <= start || end > text.length) continue
    if (start > cursor) result.push({ text: text.slice(cursor, start) })
    const candidates = risks.value.filter((r) => r.clauseNo === clauseNo)
    result.push({
      text: text.slice(start, end),
      seq,
      risk: candidates.find((r) => r.id === opened.value) || candidates[0]
    })
    cursor = end
  }
  if (cursor < text.length) result.push({ text: text.slice(cursor) })
  return result.filter((p) => p.text.trim())
})
function filter(key) {
  level.value = key
  opened.value = shown.value[0]?.id
}
async function locate(r) {
  if (level.value && level.value !== r.riskLevel) level.value = ''
  opened.value = r.id
  mode.value = 'body'
  await nextTick()
  const seq = parts.value.find((p) => p.risk?.id === r.id)?.seq
  if (seq != null)
    reader.value
      ?.querySelector('[data-ref="' + seq + '"]')
      ?.scrollIntoView({ block: 'nearest', behavior: 'smooth' })
}
function toggle(r) {
  if (opened.value === r.id) opened.value = null
  else locate(r)
}
</script>
<style scoped>
.review-desk {
  display: grid;
  grid-template-columns: minmax(0, 1.17fr) minmax(390px, 1fr);
  gap: var(--gap);
  min-height: 480px;
  height: calc(100dvh - var(--head) - 2 * var(--inset));
}
.manuscript,
.checks {
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.view-tabs,
.actions {
  display: flex;
  align-items: center;
  padding: 0 var(--gap);
  gap: 20px;
  border-bottom: 1px solid var(--line);
  flex: none;
  overflow-x: auto;
}
.view-tabs button {
  font-size: 12.5px;
  height: 48px;
  background: none;
  padding: 0;
  border: 0;
  white-space: nowrap;
  border-bottom: 2px solid transparent;
  color: #595957;
}
.view-tabs button.on {
  border-color: var(--ink);
  color: var(--text);
  font-weight: 600;
}
.view-tabs span {
  margin-left: auto;
  white-space: nowrap;
}
.reader,
.risk-list {
  min-height: 0;
  overflow: auto;
  flex: 1;
  padding: var(--gap);
  scrollbar-width: thin;
}
.reader {
  background: #fafaf8;
}
.paper {
  background: white;
  border: 1px solid var(--line);
  border-radius: 4px;
  box-shadow: 0 1px 4px #1111;
  padding: 38px 30px;
  min-height: 100%;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
.paper h2 {
  font-size: 21px;
  margin-bottom: 30px;
  text-align: center;
}
.paper h3 {
  font-size: 16px;
}
.paper p,
.paper section {
  line-height: 1.8;
  margin: 16px 0;
}
.paper p:first-line {
  font-weight: 600;
  font-size: 15px;
}
.marked,
.finding {
  border-left: 4px solid var(--bar);
  border-radius: 6px;
}
.marked {
  padding: 9px 11px;
  background: var(--tint);
}
.marked button {
  padding: 0;
  background: none;
  border: none;
  text-align: left;
  white-space: pre-wrap;
}
.marked.selected {
  box-shadow: inset 0 0 0 1px var(--bar);
}
.HIGH {
  --bar: #bd514e;
  --tint: #faeeee;
}
.MEDIUM {
  --bar: #daa953;
  --tint: #fcf6e6;
}
.LOW {
  --bar: #6eaa88;
  --tint: #edf8f1;
}
.checks h2 {
  padding: 18px var(--gap);
  border-bottom: 1px solid var(--line);
}
.checks .view-tabs {
  padding: 0;
  margin: 0 var(--gap);
  gap: 22px;
}
.checks .view-tabs button {
  height: 43px;
}
.risk-list > p {
  margin: 0 0 12px;
}
.finding {
  border: 1px solid var(--line);
  border-left: 4px solid var(--bar);
  border-radius: 9px;
  padding: 0 15px;
  margin-bottom: 12px;
  overflow-wrap: anywhere;
}
.finding-head {
  width: 100%;
  padding: 15px 0;
  border: none;
  background: none;
  display: flex;
  align-items: center;
  gap: 9px;
  text-align: left;
}
.finding-head strong {
  font-size: 14px;
  flex: 1;
}
.basis {
  border-radius: 12px;
  border: 1px solid var(--line);
  max-width: 33%;
  font-size: 11px;
  padding: 1px 8px;
  color: #555;
}
.icon {
  transform: rotate(90deg);
}
.icon.opened {
  transform: rotate(-90deg);
}
.explanation {
  padding-bottom: 14px;
}
.explanation p {
  margin: 0 0 12px;
}
.suggestion {
  background: #f8f4f2;
  padding: 11px;
  border-radius: 7px;
  margin-bottom: 10px;
}
.suggestion p {
  margin: 4px 0 0;
}
.actions {
  justify-content: end;
  padding: 14px 0 0;
  border-top: 1px solid var(--line);
  border-bottom: 0;
  margin-top: 12px;
  gap: 10px;
}
footer {
  padding: 15px 0;
  margin: 0 var(--gap);
  border-top: 1px solid var(--line);
  color: var(--text-secondary);
  font-size: 12px;
}
footer b {
  color: var(--ink);
  font-weight: 500;
}
@media (max-width: 1060px) {
  .review-desk {
    grid-template-columns: minmax(0, 1fr);
    height: auto;
  }
  .reader {
    flex: auto;
    max-height: 52vh;
  }
  .paper {
    padding: 20px 14px;
  }
  .view-tabs {
    gap: 12px;
  }
}
</style>
