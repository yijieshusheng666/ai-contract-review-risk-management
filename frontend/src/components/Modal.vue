<template>
  <div v-if="visible" class="modal-mask" @click.self="$emit('close')">
    <div class="modal" :style="{ width: width }">
      <div class="modal-header">
        <span class="modal-title">{{ title }}</span>
        <button class="btn btn-plain btn-sm" @click="$emit('close')">关闭</button>
      </div>
      <div class="modal-body">
        <slot />
      </div>
      <div class="modal-footer">
        <slot name="footer" />
      </div>
    </div>
  </div>
</template>

<script setup>
defineProps({
  visible: { type: Boolean, default: false },
  title: { type: String, default: '' },
  width: { type: String, default: '560px' }
})

defineEmits(['close'])
</script>
