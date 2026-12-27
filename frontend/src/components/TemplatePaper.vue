<template>
  <article class="doc-view">
    <div v-for="(line, i) in lines" :key="i" :class="{ heading: line.heading, title: line.title }">
      <template v-for="(part, k) in line.parts" :key="k"
        ><mark v-if="k % 2">{{ part }}</mark
        ><template v-else>{{ part }}</template></template
      >
    </div>
  </article>
</template>

<script setup>
import { computed } from 'vue'
const props = defineProps({ text: { type: String, required: true } })
const lines = computed(() =>
  props.text
    .trim()
    .split(/\r?\n/)
    .map((line, i) => ({
      title: i === 0 && line.length <= 45 && !line.includes('：'),
      heading: /^\s*第[零一二三四五六七八九十百千0-9]+条/.test(line) && line.length < 42,
      parts: line.split(/(\{\{[^{}\n]+\}\})/g)
    }))
)
</script>

<style scoped>
.doc-view {
  max-height: none;
  background: white;
  border-radius: 3px;
  padding: 34px clamp(18px, 2.3vw, 40px);
  line-height: 1.85;
  overflow-wrap: anywhere;
  font-size: 13px;
  box-shadow: 0 2px 8px #25251e0b;
}
.doc-view > div:empty {
  height: 1.25em;
}
.title {
  font-size: 20px;
  font-weight: 650;
  text-align: center;
  margin-bottom: 12px;
}
.heading {
  font-size: 15.5px;
  font-weight: 600;
  margin-bottom: 5px;
}
mark {
  background: #fff3d8;
  color: #79501d;
  padding: 1px 3px;
  border-radius: 3px;
}
</style>
