<template>
  <div class="reader-split" :class="{ reading }">
    <section class="sheet reader-index" :aria-label="listLabel">
      <slot name="head" />
      <div ref="rows" class="reader-rows"><slot name="rows" /></div>
      <slot name="foot" />
    </section>
    <section class="sheet reader-detail" :aria-label="detailLabel">
      <div class="reader-back">
        <button ref="backButton" class="inline text-btn" @click="back">
          <span class="icon turned" v-html="ICONS.next"></span>{{ listLabel }}
        </button>
      </div>
      <slot />
    </section>
  </div>
</template>
<script setup>
import { nextTick, ref, watch } from 'vue'
import { ICONS } from '../icons'
const props = defineProps({ listLabel: String, detailLabel: String, resetKey: [Number, String] })
const rows = ref(null)
const backButton = ref(null)
const reading = ref(false)
function open() {
  reading.value = true
  nextTick(() => backButton.value?.focus())
}
function back() {
  reading.value = false
  nextTick(() => rows.value?.querySelector('[aria-current="true"]')?.focus())
}
watch(
  () => props.resetKey,
  () => {
    reading.value = false
    if (rows.value) rows.value.scrollTop = 0
  }
)
defineExpose({ open, back })
</script>

<style scoped>
.reader-split {
  display: grid;
  grid-template-columns: minmax(296px, 1fr) minmax(0, 2.03fr);
  gap: var(--gap);
  min-height: 0;
  flex: 1;
}
.reader-index,
.reader-detail {
  display: flex;
  flex-direction: column;
  overflow: hidden;
  min-height: 0;
}
.reader-rows {
  overflow: auto;
  flex: 1;
  padding: 14px 0;
}
.reader-back {
  display: none;
}
.reader-rows :deep(.reader-row) {
  display: grid;
  gap: 5px;
  width: 100%;
  text-align: left;
  padding: 15px var(--gap);
  border: 0;
  border-bottom: 1px solid var(--line);
  background: white;
  color: var(--ink);
  font-size: 12px;
  overflow-wrap: anywhere;
}
.reader-rows :deep(.reader-row:hover) {
  background: #f7f7f5;
}
.reader-rows :deep(.reader-row[aria-current='true']) {
  background: #eeede9;
  box-shadow: inset 4px 0 var(--ink);
}
.reader-rows :deep(.reader-row:focus-visible) {
  outline-offset: -2px;
}
.reader-rows :deep(.reader-row strong) {
  font-size: 14px;
  font-weight: 600;
}
.reader-rows :deep(.reader-row .inline) {
  gap: 7px;
}
@media (max-width: 960px) {
  .reader-split {
    grid-template-columns: minmax(0, 1fr);
  }
  .reader-back {
    display: flex;
    padding: 12px var(--gap);
    border-bottom: 1px solid var(--line);
  }
  .reader-split:not(.reading) .reader-detail,
  .reader-split.reading .reader-index {
    display: none;
  }
}
</style>
