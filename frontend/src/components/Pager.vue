<template>
  <div class="page-line">
    <span>共 {{ total }} 条记录</span>
    <select
      class="per-page"
      :value="size"
      aria-label="每页条数"
      @change="$emit('size', Number($event.target.value))"
    >
      <option v-for="n in sizes" :key="n" :value="n">{{ n }} 条/页</option>
    </select>
    <button aria-label="上一页" :disabled="page <= 1" @click="$emit('change', page - 1)">
      <span class="icon turned" v-html="ICONS.next"></span>
    </button>
    <template v-for="n in pages" :key="n">
      <span v-if="typeof n === 'string'">…</span>
      <button v-else :aria-current="n === page ? 'page' : undefined" @click="$emit('change', n)">
        {{ n }}
      </button>
    </template>
    <button aria-label="下一页" :disabled="page >= count" @click="$emit('change', page + 1)">
      <span class="icon" v-html="ICONS.next"></span>
    </button>
  </div>
</template>
<script setup>
import { computed } from 'vue'
import { ICONS } from '../icons'
const props = defineProps({
  page: Number,
  size: Number,
  total: Number,
  sizes: { type: Array, default: () => [8, 10, 20, 50] }
})
defineEmits(['change', 'size'])
const count = computed(() => Math.max(1, Math.ceil(props.total / props.size)))
const pages = computed(() => {
  const list = [1]
  for (let n = Math.max(2, props.page - 1); n <= Math.min(count.value - 1, props.page + 1); n++) list.push(n)
  if (count.value > 1) list.push(count.value)
  return list.flatMap((n, i) => (i && n - list[i - 1] > 1 ? ['gap' + n, n] : [n]))
})
</script>
<style scoped>
.page-line {
  display: flex;
  align-items: center;
  gap: 5px;
  flex-wrap: wrap;
  min-height: 53px;
  padding: 10px 0;
  font-size: 12.5px;
}
.page-line span:first-child {
  margin-right: auto;
  color: var(--text-muted);
}
.page-line button {
  border: none;
  background: transparent;
  border-radius: 5px;
  min-width: 26px;
  height: 26px;
  display: grid;
  place-items: center;
}
.page-line button[aria-current],
button:enabled:hover {
  background: #f3f3f1;
}
button:disabled {
  opacity: 0.42;
}
.per-page {
  width: auto;
  padding: 3px;
  border: none;
  color: #686865;
  font-size: 12px;
  margin-right: 6px;
  background: white;
}
</style>
