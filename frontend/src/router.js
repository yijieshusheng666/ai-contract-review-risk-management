import { createRouter, createWebHistory } from 'vue-router'
import { session, hasAnyPerm } from './session'
import Login from './views/Login.vue'
import Home from './views/Home.vue'
import Templates from './views/Templates.vue'
import ContractNew from './views/ContractNew.vue'
import ContractList from './views/ContractList.vue'
import ContractDetail from './views/ContractDetail.vue'
import Performance from './views/Performance.vue'
import Reports from './views/Reports.vue'
import Messages from './views/Messages.vue'
import Admin from './views/Admin.vue'
import Legal from './views/Legal.vue'
import Chat from './views/Chat.vue'
import ModelSettings from './views/ModelSettings.vue'

const routes = [
  { path: '/login', name: 'login', component: Login, meta: { public: true, title: '登录' } },
  { path: '/', name: 'home', component: Home, meta: { title: '工作台' } },
  {
    path: '/templates',
    name: 'templates',
    component: Templates,
    meta: { title: '模板库', perms: ['template:read'] }
  },
  {
    path: '/contracts/new',
    name: 'contract-new',
    component: ContractNew,
    meta: { title: '合同起草', perms: ['contract:draft:write'] }
  },
  {
    path: '/contracts',
    name: 'contracts',
    component: ContractList,
    meta: { title: '合同列表', perms: ['contract:read'] }
  },
  {
    path: '/contracts/:id',
    name: 'contract-detail',
    component: ContractDetail,
    meta: { title: '合同详情', perms: ['contract:read'] }
  },
  {
    path: '/performance',
    name: 'performance',
    component: Performance,
    meta: { title: '履约台账', perms: ['performance:read'] }
  },
  {
    path: '/reports',
    name: 'reports',
    component: Reports,
    meta: { title: '统计报表', perms: ['report:read'] }
  },
  {
    path: '/messages',
    name: 'messages',
    component: Messages,
    meta: { title: '站内消息', perms: ['notify:read'] }
  },
  {
    path: '/chat',
    name: 'chat',
    component: Chat,
    meta: { title: '合同智能分析', perms: ['chat:read'] }
  },
  {
    // 模型配置按用户隔离（BYOK），所有登录用户都可以配置自己的模型
    path: '/model-settings',
    name: 'model-settings',
    component: ModelSettings,
    meta: { title: '我的模型配置' }
  },
  {
    path: '/legal',
    name: 'legal',
    component: Legal,
    meta: { title: '法律依据库', perms: ['rule:read'] }
  },
  {
    path: '/admin',
    name: 'admin',
    component: Admin,
    meta: {
      title: '系统管理',
      perms: ['org:write', 'rule:read', 'route:write', 'config:write', 'audit:read']
    }
  },
  { path: '/:pathMatch(.*)*', redirect: '/' }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

router.beforeEach((to) => {
  if (to.meta.public) {
    return session.token ? { path: '/' } : true
  }
  if (!session.token) {
    return { path: '/login', query: to.fullPath === '/' ? undefined : { redirect: to.fullPath } }
  }
  if (to.meta.perms && session.user && !hasAnyPerm(to.meta.perms)) {
    return { path: '/' }
  }
  return true
})

export default router
