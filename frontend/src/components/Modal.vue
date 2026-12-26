<template>
  <Teleport to="body">
    <div v-if="visible" class="modal-mask" @click.self="$emit('close')" @keydown="onKey">
      <div ref="dialog" role="dialog" aria-modal="true" :aria-label="title" class="modal" :style="{ width }">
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
  </Teleport>
</template>

<script setup>
import { nextTick, onBeforeUnmount, ref, watch } from 'vue'

const props = defineProps({
  visible: { type: Boolean, default: false },
  title: { type: String, default: '' },
  width: { type: String, default: '560px' }
})

const emit = defineEmits(['close'])
const dialog = ref(null)
let previous

function controls() {
  return [...(dialog.value?.querySelectorAll('button, input, textarea, select, a[href], [tabindex]') || [])]
    .filter(el => el.tabIndex >= 0 && !el.disabled && el.getClientRects().length > 0)
}

function restore() {
  previous?.focus()
  previous = null
}

watch(() => props.visible, async visible => {
  if (!visible) return restore()
  previous = document.activeElement
  await nextTick()
  const available = controls()
  const first = available.find(el => el.matches('input, textarea, select')) || available[0]
  first?.focus()
}, { immediate: true })

function onKey(event) {
  if (event.key === 'Escape' && !event.isComposing) emit('close')
  if (event.key !== 'Tab') return
  const available = controls()
  const first = available[0]
  const last = available.at(-1)
  if (document.activeElement === (event.shiftKey ? first : last)) {
    event.preventDefault()
    const target = event.shiftKey ? last : first
    target?.focus()
  }
}

onBeforeUnmount(restore)
</script>
