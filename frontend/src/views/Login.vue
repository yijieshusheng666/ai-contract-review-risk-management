<template>
  <div class="login-page">
    <section class="intro">
      <div class="brand"><span class="brand-mark"></span>企业合同管理</div>
      <div class="pitch">
        <h1>审慎每一份契约，<br />洞察每一处风险。</h1>
        <p>面向企业法务与业务团队的合同全生命周期管理与智能风险审查平台。</p>
      </div>
      <div class="edition">企业版 · 权限管理 · 独立审计留痕</div>
    </section>
    <section class="login-side">
      <div class="sheet login-box">
        <h2>登录工作台</h2>
        <p>请使用企业账号继续访问</p>
        <form @submit.prevent="submit">
          <label for="username">企业邮箱 / 账号</label>
          <input
            id="username"
            v-model.trim="username"
            class="input"
            placeholder="name@company.com"
            autocomplete="username"
            required
          />
          <div class="between">
            <label for="password">密码</label>
            <button type="button" class="text-btn" @click="help = 'reset'">忘记密码？</button>
          </div>
          <div class="password">
            <input
              id="password"
              v-model="password"
              class="input"
              :type="revealed ? 'text' : 'password'"
              placeholder="请输入密码"
              autocomplete="current-password"
              required
            />
            <button
              type="button"
              class="icon text-btn"
              :aria-label="revealed ? '隐藏密码' : '显示密码'"
              @click="revealed = !revealed"
              v-html="revealed ? ICONS.hidden : ICONS.eye"
            ></button>
          </div>
          <div v-if="errorMessage" class="error-box" role="alert">{{ errorMessage }}</div>
          <button type="submit" class="btn btn-primary" :disabled="submitting">
            {{ submitting ? '登录中…' : '登录系统' }}
          </button>
        </form>
        <div class="or">或</div>
        <a v-if="ssoUrl" class="btn" :href="ssoUrl">使用企业单点登录 (SSO)</a>
        <button v-else class="btn" @click="help = 'sso'">使用企业单点登录 (SSO)</button>
        <div class="foot">仅供授权内部成员访问 · 系统版本 v{{ version }}</div>
      </div>
      <button v-if="showDemo" class="text-btn demo" @click="help = 'demo'">查看演示账号</button>
    </section>
    <Modal :visible="!!help" :title="titles[help] || ''" width="410px" @close="help = ''">
      <p v-if="help === 'reset'">请联系企业系统管理员核实身份并重置密码。账号被锁定时，可申请管理员解锁。</p>
      <p v-else-if="help === 'sso'">当前环境未接入企业单点登录，请使用企业账号和密码登录。</p>
      <p v-else-if="showDemo">
        经办人 operator1、部门负责人 depthead_sales、法务审核员 legal1、法务主管 legal_head、财务
        finance、管理员 admin、分管领导 leader。登录密码与操作密码均为 123456。
      </p>
      <template #footer><button class="btn btn-primary" @click="help = ''">知道了</button></template>
    </Modal>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api } from '../api'
import { saveSession } from '../session'
import { ICONS } from '../icons'
import { version } from '../../package.json'
import Modal from '../components/Modal.vue'

const route = useRoute()
const router = useRouter()
const showDemo = import.meta.env.DEV || import.meta.env.VITE_SHOW_DEMO === 'true'
const ssoUrl = import.meta.env.VITE_SSO_URL
const titles = { reset: '找回密码', sso: '企业单点登录', demo: '演示账号' }
const help = ref('')
const revealed = ref(false)
const username = ref('')
const password = ref('')
const submitting = ref(false)
const errorMessage = ref('')

async function submit() {
  if (submitting.value) return
  errorMessage.value = ''
  submitting.value = true
  try {
    const data = await api.auth.login(username.value, password.value)
    saveSession(data.accessToken, data.user)
    const redirect = route.query.redirect
    router.replace(typeof redirect === 'string' && /^\/(?!\/)/.test(redirect) ? redirect : '/')
  } catch (e) {
    errorMessage.value = e.message || '登录失败'
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.login-page {
  min-height: 100%;
  display: grid;
  grid-template-columns: 1fr 1fr;
  background: #f8f8f5;
}
.intro {
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  padding: 57px 4.7vw 54px;
  position: relative;
  isolation: isolate;
}
.intro::before,
.intro::after {
  content: '';
  position: absolute;
  inset: 0;
  z-index: -1;
}
.intro::before {
  background:
    linear-gradient(
      to right,
      transparent 31.6%,
      #e2e2dd 31.6% calc(31.6% + 1px),
      transparent 0 49.95%,
      #e2e2dd 50% calc(50% + 1px),
      transparent 0 68.2%,
      #e2e2dd 68.2% calc(68.2% + 1px),
      transparent 0
    ),
    repeating-linear-gradient(0deg, transparent 0 calc(16.6% - 1px), #e2e2dd calc(16.6% - 1px) 16.6%);
  border-right: 1px solid #e2e2dd;
}
.intro::after {
  background:
    linear-gradient(135deg, transparent 49.7%, #deded9 50%, transparent 50.3%) right top / 27% auto,
    linear-gradient(135deg, transparent 49%, #deded9 50%, transparent 51%) 20% 81.5% / 9% 8.3%,
    linear-gradient(#e2e2dd, #e2e2dd) 82% top / 1px 33.3%,
    linear-gradient(#e2e2dd, #e2e2dd) right 25% / 31.7% 1px,
    linear-gradient(#e2e2dd, #e2e2dd) 18% 80% / 1px 16.6%,
    linear-gradient(#e2e2dd, #e2e2dd) left 75% / 31.7% 1px;
  background-repeat: no-repeat;
  background-size:
    31.7% 29.6%,
    9% 8.3%,
    1px 33.3%,
    31.7% 1px,
    1px 16.6%,
    31.7% 1px;
}
.brand {
  padding: 0;
  font-size: 21px;
  gap: 14px;
}
.brand-mark {
  width: 38px;
}
.pitch {
  margin-bottom: 24px;
}
.pitch h1 {
  font-size: clamp(34px, 3.65vw, 66px);
  letter-spacing: 0;
  font-weight: 700;
  line-height: 1.26;
}
.pitch p {
  color: #494946;
  font-size: clamp(14px, 1.27vw, 20px);
  margin: 15px 0 0;
}
.edition,
.foot,
.demo {
  color: #73736f;
  font-size: 12.5px;
}
.login-side {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 36px 24px;
  position: relative;
}
.login-box {
  padding: 33px 34px;
  width: min(440px, 100%);
  box-shadow:
    0 14px 26px -9px #1d1d181a,
    0 4px 6px #1818100d;
  border-radius: 11px;
}
.login-box h2 {
  font-size: 24px;
  font-weight: 700;
}
.login-box p {
  margin: 2px 0 23px;
  font-size: 14px;
  color: #555;
}
.login-box label {
  font-weight: 600;
  font-size: 14px;
}
.login-box .btn,
.login-box .input {
  display: flex;
  height: 40px;
  width: 100%;
  padding: 7px 13px;
  font-size: 14.5px;
}
.input {
  margin: 6px 0 20px;
}
.between {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.between button {
  color: #62625f;
  text-decoration: underline;
}
.password {
  position: relative;
  margin-bottom: 25px;
}
.password input {
  padding-right: 46px !important;
}
.password button {
  position: absolute;
  right: 13px;
  top: 10px;
  width: 20px;
  height: 20px;
  color: #696966;
}
.or {
  margin: 15px 0;
  display: flex;
  align-items: center;
  gap: 13px;
  color: #767673;
  font-size: 14px;
}
.or::before,
.or::after {
  content: '';
  flex: 1;
  height: 1px;
  background: var(--line);
}
.foot {
  margin-top: 16px;
  text-align: center;
}
.demo {
  position: absolute;
  top: calc(50% + 266px);
}
@media (max-width: 860px) {
  .login-page {
    display: flex;
    flex-direction: column;
    justify-content: center;
    gap: 24px;
    padding: 28px 16px;
  }
  .intro {
    padding: 0;
    align-items: center;
  }
  .intro::before,
  .intro::after,
  .pitch,
  .edition {
    display: none;
  }
  .login-side {
    padding: 0;
  }
  .login-box {
    padding: 24px;
  }
  .demo {
    position: static;
    margin-top: 14px;
  }
}
</style>
