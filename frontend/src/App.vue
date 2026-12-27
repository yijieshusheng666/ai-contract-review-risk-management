<template>
  <div v-if="isLoginPage" class="login-shell">
    <router-view />
  </div>
  <div v-else class="app-shell">
    <div v-if="navOpen" class="nav-scrim" @click="closeNav"></div>
    <aside id="navigation" class="sidebar" :class="{ open: navOpen }" @keydown.esc="closeNav">
      <div class="brand">
        <span class="brand-mark"></span>
        <span class="brand-text">企业合同管理</span>
      </div>

      <!-- 搜索：导航项多了之后按名称快速定位 -->
      <div class="nav-search">
        <span class="nav-search-icon" v-html="ICONS.search"></span>
        <input
          ref="searchField"
          v-model.trim="keyword"
          aria-label="搜索菜单"
          @keydown.enter.prevent="goFirst"
          class="nav-search-input"
          type="text"
          placeholder="搜索菜单"
          autocomplete="off"
        />
        <kbd v-if="!keyword">⌘K</kbd>
        <button v-if="keyword" class="nav-search-clear" title="清空" @click="keyword = ''">×</button>
      </div>

      <nav class="nav">
        <template v-for="group in visibleGroups" :key="group.title">
          <div class="nav-group">{{ group.title }}</div>
          <router-link
            v-for="item in group.items"
            :key="item.path"
            :to="item.path"
            class="nav-item"
            @click="closeNav"
            :class="{ active: isActive(item.path) }"
          >
            <span class="nav-icon" v-html="item.icon"></span>
            <span class="nav-label">{{ item.label }}</span>
          </router-link>
        </template>
        <div v-if="!visibleGroups.length" class="nav-empty">没有匹配的菜单</div>
      </nav>

      <div class="sidebar-foot">
        <div class="sidebar-user">
          <div class="sidebar-avatar">{{ avatarText }}</div>
          <div class="sidebar-user-meta">
            <div class="sidebar-user-name">{{ userName }}</div>
            <div class="sidebar-user-role">{{ roleText }}</div>
          </div>
        </div>
        <button
          class="btn btn-plain btn-sm sidebar-logout"
          aria-label="退出登录"
          title="退出登录"
          @click="logout"
        >
          <span class="nav-icon" v-html="ICONS.logout"></span>
        </button>
      </div>
    </aside>

    <div class="main" :inert="navOpen">
      <header class="topbar">
        <button
          ref="navToggle"
          class="btn icon-btn mobile-nav"
          aria-label="打开菜单"
          aria-controls="navigation"
          @click="openNav"
          v-html="ICONS.menu"
        ></button>
        <div id="page-heading" class="topbar-left">
          <template v-if="route.name !== 'contract-detail'">
            <h1 class="topbar-title">{{ pageTitle }}</h1>
            <span v-if="pageHint" class="topbar-hint">{{ pageHint }}</span>
          </template>
        </div>
        <div class="top-actions" :class="{ 'detail-actions': route.name === 'contract-detail' }">
          <router-link
            v-if="hasAnyPerm(['notify:read']) && !['messages', 'reports', 'chat'].includes(route.name)"
            to="/messages"
            class="btn icon-btn bell"
            :class="{ unread }"
            :aria-label="unread ? '有未读消息' : '站内消息'"
          >
            <span class="icon" v-html="ICONS.messages"></span>
          </router-link>
          <router-link
            v-if="['home', 'contracts'].includes(route.name) && hasAnyPerm(['contract:draft:write'])"
            class="btn btn-primary"
            to="/contracts/new"
            ><span class="icon" v-html="ICONS.plus"></span>新建合同</router-link
          >
          <div id="page-actions"></div>
        </div>
      </header>
      <main ref="content" class="content">
        <router-view :key="route.path" />
      </main>
    </div>
  </div>
  <div class="toast-stack" aria-live="polite">
    <div v-for="item in toasts" :key="item.id" class="toast" :class="'toast-' + item.type">
      {{ item.message }}
    </div>
  </div>
</template>

<script setup>
import { computed, ref, nextTick, onMounted, onUnmounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { session, clearSession, hasAnyPerm } from './session'
import { roleLabel } from './constants'
import { toasts } from './ui'
import { api } from './api'
import { ICONS } from './icons'

const route = useRoute()
const router = useRouter()
const keyword = ref('')
const searchField = ref(null)
const navToggle = ref(null)
const content = ref(null)
const navOpen = ref(false)
const unread = ref(false)
const small = window.matchMedia('(max-width: 840px)')

function openNav() {
  navOpen.value = small.matches
  nextTick(() => searchField.value?.focus())
}
function closeNav() {
  keyword.value = ''
  if (navOpen.value) nextTick(() => navToggle.value?.focus())
  navOpen.value = false
}
function goFirst() {
  const first = visibleGroups.value[0]?.items[0]
  if (first) {
    searchField.value?.blur()
    router.push(first.path)
    closeNav()
  }
}
function shortcut(e) {
  if (
    route.name !== 'login' &&
    (e.metaKey || e.ctrlKey) &&
    e.key.toLowerCase() === 'k' &&
    !document.querySelector('[role=dialog]')
  ) {
    e.preventDefault()
    openNav()
  }
}
onMounted(() => {
  window.addEventListener('keydown', shortcut)
  small.addEventListener('change', closeNav)
})
onUnmounted(() => {
  window.removeEventListener('keydown', shortcut)
  small.removeEventListener('change', closeNav)
})
watch(
  () => route.path,
  async (path) => {
    closeNav()
    content.value?.scrollTo(0, 0)
    document.title = (route.meta.title || '工作台') + ' · 企业合同管理'
    unread.value = false
    if (
      !session.token ||
      !hasAnyPerm(['notify:read']) ||
      ['/login', '/messages', '/chat', '/reports'].includes(path)
    )
      return
    try {
      const data = await api.notifications.list(1, 1, true)
      if (path === route.path) unread.value = data.total > 0
    } catch {
      /* 消息接口失败时仍可通过导航访问消息页 */
    }
  },
  { immediate: true }
)

const isLoginPage = computed(() => route.path === '/login')
const pageTitle = computed(() => route.meta.title || '企业合同管理系统')

const userName = computed(() => {
  const user = session.user
  if (!user) {
    return ''
  }
  return user.realName || user.username || ''
})

const roleText = computed(() => {
  const roles = (session.user && session.user.roles) || []
  return roles.map(roleLabel).join(' / ')
})

const avatarText = computed(() => {
  const name = userName.value
  return name ? name.slice(0, 1) : '用户'
})

/** 当前页一句话说明，帮助用户理解这个页面做什么 */
const pageHint = computed(() => HINTS[route.path] || '')

const HINTS = {
  '/': '待办、预警与近期合同的集中视图',
  '/contracts/new': '从模板或空白创建合同草稿',
  '/contracts': '全部合同与状态流转',
  '/performance': '履约节点跟踪与逾期预警',
  '/templates': '合同模板与要素占位符',
  '/chat': '上传合同文档，即时生成结构化风险清单与条文依据',
  '/model-settings': '配置自己的 AI 模型与 API Key',
  '/legal': '官方来源的法律条文与示范文本',
  '/reports': '合同与风险的多维统计',
  '/messages': '站内通知与提醒',
  '/admin': '组织账号、规则、路由与配置'
}

/**
 * 导航按业务阶段分组
 * 平铺 11 项时用户需要逐条扫读，分组后"起草→审查→履约→统计"的顺序更明确
 */
const NAV_GROUPS = [
  {
    title: '概览',
    items: [{ path: '/', label: '工作台', icon: ICONS.home, perms: null }]
  },
  {
    title: '合同业务',
    items: [
      { path: '/contracts/new', label: '合同起草', icon: ICONS.draft, perms: ['contract:draft:write'] },
      { path: '/contracts', label: '合同列表', icon: ICONS.contracts, perms: ['contract:read'] },
      { path: '/performance', label: '履约台账', icon: ICONS.performance, perms: ['performance:read'] },
      { path: '/templates', label: '模板库', icon: ICONS.templates, perms: ['template:read'] }
    ]
  },
  {
    title: '审查与依据',
    items: [
      { path: '/chat', label: '合同智能分析', icon: ICONS.chat, perms: ['chat:read'] },
      { path: '/legal', label: '法律依据库', icon: ICONS.legal, perms: ['rule:read'] },
      // 模型配置按用户隔离（BYOK），所有登录用户都需要能看到
      { path: '/model-settings', label: '我的模型配置', icon: ICONS.model, perms: null }
    ]
  },
  {
    title: '数据与消息',
    items: [
      { path: '/reports', label: '统计报表', icon: ICONS.reports, perms: ['report:read'] },
      { path: '/messages', label: '站内消息', icon: ICONS.messages, perms: ['notify:read'] }
    ]
  },
  {
    title: '系统',
    items: [
      {
        path: '/admin',
        label: '系统管理',
        icon: ICONS.admin,
        perms: ['org:write', 'rule:read', 'route:write', 'config:write', 'audit:read']
      }
    ]
  }
]

/** 按权限过滤，再按关键词过滤；整组无可见项时不显示组标题 */
const visibleGroups = computed(() => {
  const kw = keyword.value.toLowerCase()
  return NAV_GROUPS.map((group) => ({
    title: group.title,
    items: group.items.filter((item) => {
      if (item.perms && !hasAnyPerm(item.perms)) {
        return false
      }
      return !kw || item.label.toLowerCase().includes(kw)
    })
  })).filter((group) => group.items.length > 0)
})

function isActive(path) {
  if (path === '/') {
    return route.path === '/'
  }
  if (path === '/contracts') {
    return route.path === '/contracts' || /^\/contracts\/\d+$/.test(route.path)
  }
  return route.path === path
}

function logout() {
  clearSession()
  router.replace({ path: '/login' })
}
</script>
