<template>
  <div class="pager">
    <span class="muted">共 {{ total }} 条，第 {{ page }} / {{ pageCount }} 页</span>
    <button class="btn btn-sm" :disabled="page <= 1" @click="$emit('change', page - 1)">上一页</button>
    <button class="btn btn-sm" :disabled="page >= pageCount" @click="$emit('change', page + 1)">
      下一页
    </button>
    <select class="select select-sm" :value="size" @change="onSizeChange">
      <option v-for="option in sizes" :key="option" :value="option">{{ option }} 条/页</option>
    </select>
  </div>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  page: { type: Number, default: 1 },
  size: { type: Number, default: 20 },
  total: { type: Number, default: 0 },
  sizes: { type: Array, default: () => [10, 20, 50] }
})

const emit = defineEmits(['change', 'size'])

const pageCount = computed(() => Math.max(1, Math.ceil(props.total / props.size)))

function onSizeChange(event) {
  emit('size', Number(event.target.value))
}
</script>
