import { createApp } from 'vue'
import App from './App.vue'
import router from './router'
import { api, onUnauthorized } from './api'
import { session, saveSession, clearSession } from './session'
import './styles.css'
import './workspace.css'

let mounted = false

onUnauthorized(() => {
  if (mounted) {
    router.replace({ path: '/login' })
  }
})

async function bootstrap() {
  if (session.token && !session.user) {
    try {
      const me = await api.auth.me()
      saveSession(session.token, me)
    } catch (e) {
      clearSession()
    }
  }
  createApp(App).use(router).mount('#app')
  mounted = true
}

bootstrap()
