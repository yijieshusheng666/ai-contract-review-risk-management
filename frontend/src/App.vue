<template>
  <div v-if="isLoginPage" class="login-shell">
    <router-view />
  </div>
  <div v-else class="app-shell">
    <aside class="sidebar">
      <div class="brand">
        <span class="brand-mark"></span>
        <span class="brand-text">企业合同管理</span>
      </div>

      <!-- 搜索：导航项多了之后按名称快速定位 -->
      <div class="nav-search">
        <span class="nav-search-icon" v-html="ICONS.search"></span>
        <input
          v-model.trim="keyword"
          class="nav-search-input"
          type="text"
          placeholder="搜索菜单"
          autocomplete="off"
        />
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
        <button class="btn btn-plain btn-sm sidebar-logout" title="退出登录" @click="logout">
          <span class="nav-icon" v-html="ICONS.logout"></span>
        </button>
      </div>
    </aside>

    <div class="main">
      <header class="topbar">
        <div class="topbar-left">
          <div class="topbar-title">{{ pageTitle }}</div>
          <span v-if="pageHint" class="topbar-hint">{{ pageHint }}</span>
        </div>
      </header>
      <main class="content">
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
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { session, clearSession, hasAnyPerm } from './session'
import { roleLabel } from './constants'
import { toasts } from './ui'
import { ICONS } from './icons'

const route = useRoute()
const router = useRouter()
const keyword = ref('')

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
  return name ? name.slice(-2) : '用户'
})

/** 当前页一句话说明，帮助用户理解这个页面做什么 */
const pageHint = computed(() => HINTS[route.path] || '')

const HINTS = {
  '/': '待办、预警与近期合同的集中视图',
  '/contracts/new': '从模板或空白创建合同草稿',
  '/contracts': '全部合同与状态流转',
  '/performance': '履约节点跟踪与逾期预警',
  '/templates': '合同模板与要素占位符',
  '/chat': '上传合同文档，即时给出风险清单',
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
