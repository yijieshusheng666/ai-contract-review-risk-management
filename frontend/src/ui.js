import { reactive } from 'vue'

export const toasts = reactive([])

/** 顶部轻量提示：type 取 info / success / error */
export function toast(message, type = 'info') {
  const id = Date.now() + Math.random()
  toasts.push({ id, message, type })
  setTimeout(() => {
    const index = toasts.findIndex((t) => t.id === id)
    if (index >= 0) {
      toasts.splice(index, 1)
    }
  }, 4000)
}
