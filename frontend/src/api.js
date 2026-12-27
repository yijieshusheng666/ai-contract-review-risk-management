import { session, clearSession } from './session'

const BASE = import.meta.env.VITE_API_BASE || window.location.origin

let unauthorizedHandler = null

/** 注册 401 时的处理逻辑（由 main.js 注入路由跳转） */
export function onUnauthorized(fn) {
  unauthorizedHandler = fn
}

export class ApiError extends Error {
  constructor(message, options = {}) {
    super(message)
    this.name = 'ApiError'
    this.code = options.code === undefined ? -1 : options.code
    this.data = options.data === undefined ? null : options.data
    this.status = options.status || 0
  }

  /** 要素校验问题项：[{ field, message }] */
  get issues() {
    return Array.isArray(this.data) ? this.data : []
  }
}

function newIdempotencyKey() {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID()
  }
  return 'idem-' + Date.now().toString(36) + '-' + Math.random().toString(36).slice(2, 12)
}

function buildUrl(path, query) {
  const url = new URL(BASE + path)
  if (query) {
    Object.keys(query).forEach((key) => {
      const value = query[key]
      if (value === undefined || value === null || value === '') {
        return
      }
      url.searchParams.set(key, String(value))
    })
  }
  return url.toString()
}

function parseJson(text) {
  if (!text) {
    return null
  }
  try {
    return JSON.parse(text)
  } catch (e) {
    return null
  }
}

async function request(method, path, options = {}) {
  const { query, body, headers = {}, formData, raw = false } = options
  const init = { method, headers: { ...headers } }
  if (session.token) {
    init.headers.Authorization = 'Bearer ' + session.token
  }
  if (method !== 'GET' && method !== 'HEAD') {
    init.headers['Idempotency-Key'] = newIdempotencyKey()
  }
  if (formData) {
    init.body = formData
  } else if (body !== undefined) {
    init.headers['Content-Type'] = 'application/json'
    init.body = JSON.stringify(body)
  }

  let response
  try {
    response = await fetch(buildUrl(path, query), init)
  } catch (e) {
    throw new ApiError('网络请求失败，请确认后端服务（' + BASE + '）已启动')
  }

  const isAuthEntry = path.startsWith('/api/auth/login') || path.startsWith('/api/auth/refresh')
  if (response.status === 401 && !isAuthEntry) {
    clearSession()
    if (unauthorizedHandler) {
      unauthorizedHandler()
    }
    throw new ApiError('登录状态已失效，请重新登录', { code: 40101, status: 401 })
  }

  if (raw) {
    if (!response.ok) {
      const payload = parseJson(await response.text())
      throw new ApiError(
        (payload && payload.message) || '请求失败（HTTP ' + response.status + '）',
        { code: payload ? payload.code : -1, data: payload ? payload.data : null, status: response.status }
      )
    }
    return response
  }

  const payload = parseJson(await response.text())
  if (!payload || typeof payload.code !== 'number') {
    throw new ApiError('响应格式不正确（HTTP ' + response.status + '）', { status: response.status })
  }
  if (payload.code !== 0) {
    throw new ApiError(payload.message || '请求失败', {
      code: payload.code,
      data: payload.data,
      status: response.status
    })
  }
  return payload.data
}

function filenameFrom(disposition) {
  if (!disposition) {
    return ''
  }
  const utf8 = disposition.match(/filename\*=UTF-8''([^;]+)/i)
  if (utf8) {
    try {
      return decodeURIComponent(utf8[1])
    } catch (e) {
      return utf8[1]
    }
  }
  const plain = disposition.match(/filename="?([^";]+)"?/i)
  return plain ? plain[1] : ''
}

/** 下载二进制响应（导出 CSV、审查报告、附件），自动解析文件名 */
export async function download(path, options = {}) {
  const { query, headers, fallbackName } = options
  const response = await request('GET', path, { query, headers, raw: true })
  const blob = await response.blob()
  const name = filenameFrom(response.headers.get('Content-Disposition')) || fallbackName || 'download'
  const url = URL.createObjectURL(blob)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = name
  document.body.appendChild(anchor)
  anchor.click()
  anchor.remove()
  URL.revokeObjectURL(url)
  return name
}

export const api = {
  auth: {
    login: (username, password) => request('POST', '/api/auth/login', { body: { username, password } }),
    refresh: (refreshToken) => request('POST', '/api/auth/refresh', { body: { refreshToken } }),
    me: () => request('GET', '/api/auth/me')
  },

  contracts: {
    counts: (query) => request('GET', '/api/contracts/counts', { query }),
    parties: () => request('GET', '/api/contracts/parties'),
    list: (query) => request('GET', '/api/contracts', { query }),
    detail: (id) => request('GET', '/api/contracts/' + id),
    create: (body) => request('POST', '/api/contracts', { body }),
    update: (id, body) => request('PUT', '/api/contracts/' + id, { body }),
    submit: (id) => request('POST', '/api/contracts/' + id + '/submit'),
    updateContent: (id, content) => request('PUT', '/api/contracts/' + id + '/content', { body: { content } }),
    reviewPass: (id, riskAcceptNote) =>
      request('POST', '/api/contracts/' + id + '/review-pass', { body: { riskAcceptNote: riskAcceptNote || null } }),
    approve: (id, comment) => request('POST', '/api/contracts/' + id + '/approve', { body: { comment } }),
    reject: (id, comment) => request('POST', '/api/contracts/' + id + '/reject', { body: { comment } }),
    approvalHistory: (id) => request('GET', '/api/contracts/' + id + '/approval/history'),
    approval: (id) => request('GET', '/api/contracts/' + id + '/approval'),
    seal: (id, body) => request('POST', '/api/contracts/' + id + '/seal', { body }),
    sign: (id, body) => request('POST', '/api/contracts/' + id + '/sign', { body }),
    archive: (id) => request('POST', '/api/contracts/' + id + '/archive'),
    terminate: (id, body) => request('POST', '/api/contracts/' + id + '/terminate', { body }),
    createChange: (id, body) => request('POST', '/api/contracts/' + id + '/changes', { body }),
    changes: (id) => request('GET', '/api/contracts/' + id + '/changes'),
    performance: (id) => request('GET', '/api/contracts/' + id + '/performance'),
    createNode: (id, body) => request('POST', '/api/contracts/' + id + '/performance', { body }),
    attachments: (id) => request('GET', '/api/contracts/' + id + '/attachments'),
    uploadAttachment: (id, file, category) => {
      const formData = new FormData()
      formData.append('file', file)
      if (category) {
        formData.append('category', category)
      }
      return request('POST', '/api/contracts/' + id + '/attachments', { formData })
    },
    exportCsv: (query, operationPassword) =>
      download('/api/contracts/export', {
        query,
        headers: { 'X-Operation-Password': operationPassword },
        fallbackName: '合同列表.csv'
      })
  },

  reviews: {
    start: (contractId) => request('POST', '/api/reviews/' + contractId + '/start'),
    pending: (page, size) => request('GET', '/api/reviews/pending', { query: { page, size } }),
    detail: (contractId, versionNo) =>
      request('GET', '/api/reviews/' + contractId, { query: { versionNo } }),
    report: (contractId) =>
      download('/api/reviews/' + contractId + '/report', {
        fallbackName: '合同审查报告-' + contractId + '.md'
      })
  },

  riskItems: {
    review: (id, body) => request('PUT', '/api/risk-items/' + id, { body })
  },

  approvals: {
    pending: (page, size) => request('GET', '/api/approvals/pending', { query: { page, size } }),
    transfer: (nodeId, body) => request('POST', '/api/approval-nodes/' + nodeId + '/transfer', { body }),
    delegate: (nodeId, body) => request('POST', '/api/approval-nodes/' + nodeId + '/delegate', { body }),
    addSigner: (contractId, body) => request('POST', '/api/contracts/' + contractId + '/add-signer', { body }),
    routes: () => request('GET', '/api/approval-routes'),
    createRoute: (body) => request('POST', '/api/approval-routes', { body }),
    updateRoute: (id, body) => request('PUT', '/api/approval-routes/' + id, { body })
  },

  performance: {
    summary: (query) => request('GET', '/api/performance/summary', { query }),
    exportCsv: (query, password) => download('/api/contracts/ledger-export', {
      query, headers: { 'X-Operation-Password': password }, fallbackName: '履约台账.csv'
    }),
    ledger: (query) => request('GET', '/api/performance/ledger', { query }),
    updateNode: (id, body) => request('PUT', '/api/performance/' + id, { body })
  },

  alerts: {
    list: (query) => request('GET', '/api/alerts', { query }),
    scan: () => request('POST', '/api/alerts/scan')
  },

  reports: {
    summary: (year, range = {}) => request('GET', '/api/reports/summary', { query: { year, ...range } })
  },

  notifications: {
    list: (page, size, unreadOnly) =>
      request('GET', '/api/notifications', { query: { page, size, unreadOnly } }),
    markRead: (id) => request('PUT', '/api/notifications/' + id + '/read')
  },

  templates: {
    list: (query) => request('GET', '/api/templates', { query }),
    get: (id) => request('GET', '/api/templates/' + id),
    create: (body) => request('POST', '/api/templates', { body }),
    update: (id, body) => request('PUT', '/api/templates/' + id, { body }),
    publishVersion: (id, body) => request('POST', '/api/templates/' + id + '/versions', { body })
  },

  org: {
    depts: () => request('GET', '/api/depts'),
    roles: () => request('GET', '/api/roles'),
    updateRoleDataScope: (id, dataScope) =>
      request('PUT', '/api/roles/' + id + '/data-scope', { body: { dataScope } }),
    users: () => request('GET', '/api/users'),
    createUser: (body) => request('POST', '/api/users', { body }),
    updateUser: (id, body) => request('PUT', '/api/users/' + id, { body }),
    unlock: (id) => request('PUT', '/api/users/' + id + '/unlock'),
    updateUserDataScope: (id, dataScope) =>
      request('PUT', '/api/users/' + id + '/data-scope', { body: { dataScope } }),
    candidates: (roleCode, deptId) =>
      request('GET', '/api/users/candidates', { query: { roleCode, deptId } })
  },

  clauseRules: {
    list: (query) => request('GET', '/api/clause-rules', { query }),
    create: (body) => request('POST', '/api/clause-rules', { body }),
    update: (id, body) => request('PUT', '/api/clause-rules/' + id, { body }),
    negativeSamples: (id) => request('GET', '/api/clause-rules/' + id + '/negative-samples')
  },

  configs: {
    list: () => request('GET', '/api/configs'),
    update: (key, configValue) => request('PUT', '/api/configs/' + key, { body: { configValue } })
  },

  auditLogs: {
    list: (query) => request('GET', '/api/audit-logs', { query })
  },

  attachments: {
    download: (id, fallbackName) =>
      download('/api/attachments/' + id, { fallbackName: fallbackName || 'attachment-' + id })
  },

  /**
   * 会话式合同分析：上传即分析，不写入正式业务数据
   * 会话本身按登录人隔离，越权由后端拒绝
   */
  chat: {
    sessions: () => request('GET', '/api/chat/sessions'),
    createSession: (title) => request('POST', '/api/chat/sessions', { body: { title: title || null } }),
    session: (id) => request('GET', '/api/chat/sessions/' + id),
    deleteSession: (id) => request('DELETE', '/api/chat/sessions/' + id),
    sendText: (id, content) =>
      request('POST', '/api/chat/sessions/' + id + '/messages', { body: { content } }),
    upload: (id, file) => {
      const formData = new FormData()
      formData.append('file', file)
      return request('POST', '/api/chat/sessions/' + id + '/attachments', { formData })
    },
    /** 一次性上传：后端自动建会话，用于"打开页面直接拖文件" */
    analyzeDirectly: (file) => {
      const formData = new FormData()
      formData.append('file', file)
      return request('POST', '/api/chat/analyze', { formData })
    }
  },

  /**
   * 模型接入配置（OpenAI 兼容协议）
   * 未配置时审查链路降级为规则审查，报告会如实标注
   */
  llmConfigs: {
    list: () => request('GET', '/api/llm-configs'),
    providers: () => request('GET', '/api/llm-configs/providers'),
    status: () => request('GET', '/api/llm-configs/status'),
    create: (body) => request('POST', '/api/llm-configs', { body }),
    update: (id, body) => request('PUT', '/api/llm-configs/' + id, { body }),
    remove: (id) => request('DELETE', '/api/llm-configs/' + id),
    enable: (id) => request('POST', '/api/llm-configs/' + id + '/enable'),
    disable: (id) => request('POST', '/api/llm-configs/' + id + '/disable'),
    test: (id) => request('POST', '/api/llm-configs/' + id + '/test')
  },

  /** 法律依据知识库：官方来源目录、条文检索、正式引用、示范文本库与比对 */
  legal: {
    sources: (query) => request('GET', '/api/legal/sources', { query }),
    source: (id) => request('GET', '/api/legal/sources/' + id),
    provisionsOfSource: (id) => request('GET', '/api/legal/sources/' + id + '/provisions'),
    provisions: (query) => request('GET', '/api/legal/provisions', { query }),
    citation: (id) => request('GET', '/api/legal/provisions/' + id + '/citation'),
    topics: () => request('GET', '/api/legal/topics'),
    sourceTypes: () => request('GET', '/api/legal/source-types'),
    notices: () => request('GET', '/api/legal/notices'),
    officialTemplates: (query) => request('GET', '/api/legal/official-templates', { query }),
    officialTemplate: (id) => request('GET', '/api/legal/official-templates/' + id),
    industryTemplates: () => request('GET', '/api/legal/official-templates/industry'),
    baselineCompare: (contractId, versionNo) =>
      request('POST', '/api/legal/contracts/' + contractId + '/baseline-compare', { query: { versionNo } }),
    baselineResult: (contractId, versionNo) =>
      request('GET', '/api/legal/contracts/' + contractId + '/baseline-compare', { query: { versionNo } })
  }
}
