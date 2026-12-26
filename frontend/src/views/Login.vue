<template>
  <div class="login-page">
    <div class="login-card">
      <div class="login-title">企业合同管理系统</div>
      <div class="login-sub">请使用企业账号登录</div>

      <div v-if="errorMessage" class="error-box">{{ errorMessage }}</div>

      <form @submit.prevent="submit">
        <div class="form-item">
          <label class="form-label" for="username">登录名</label>
          <input id="username" v-model.trim="username" class="input" autocomplete="username" />
        </div>
        <div class="form-item">
          <label class="form-label" for="password">登录密码</label>
          <input
            id="password"
            v-model="password"
            class="input"
            type="password"
            autocomplete="current-password"
          />
        </div>
        <button class="btn btn-primary" style="width: 100%" :disabled="submitting">
          {{ submitting ? '登录中…' : '登录' }}
        </button>
      </form>

      <div v-if="showDemo" class="login-hint">
        演示账号：operator1（经办人）、depthead_sales（部门负责人）、legal1（法务审核员）、legal_head（法务主管）、finance（财务）、admin（管理员）、leader（分管领导）。登录密码与操作密码均为 123456。
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api } from '../api'
import { saveSession } from '../session'

const route = useRoute()
const router = useRouter()

const showDemo = import.meta.env.DEV || import.meta.env.VITE_SHOW_DEMO === 'true'
const username = ref('')
const password = ref('')
const submitting = ref(false)
const errorMessage = ref('')

async function submit() {
  errorMessage.value = ''
  submitting.value = true
  try {
    const data = await api.auth.login(username.value, password.value)
    saveSession(data.accessToken, data.user)
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/'
    router.replace(redirect)
  } catch (e) {
    errorMessage.value = e.message || '登录失败'
  } finally {
    submitting.value = false
  }
}
</script>
