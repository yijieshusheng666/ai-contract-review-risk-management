/** 业务枚举与展示文案（取值与后端 Consts 保持一致） */

export const ROLE_LABELS = {
  CONTRACT_OPERATOR: '合同经办人',
  DEPT_HEAD: '部门负责人',
  LEGAL_REVIEWER: '法务审核员',
  LEGAL_DIRECTOR: '法务主管',
  FINANCE: '财务人员',
  ADMIN: '系统管理员',
  LEADER: '分管领导'
}

export const CONTRACT_TYPES = [
  { value: 'PURCHASE', label: '采购' },
  { value: 'SALES', label: '销售' },
  { value: 'SERVICE', label: '服务' },
  { value: 'LEASE', label: '租赁' },
  { value: 'CONFIDENTIAL', label: '保密' },
  { value: 'LABOR', label: '劳务' },
  { value: 'FOREIGN', label: '涉外' }
]

/** 模板分类：采购、销售、服务、租赁、保密、劳务六类 */
export const TEMPLATE_CATEGORIES = CONTRACT_TYPES.filter((t) => t.value !== 'FOREIGN')

export const CONTRACT_STATUS = [
  { value: 'DRAFT', label: '草稿' },
  { value: 'AI_REVIEWING', label: '机器预审中' },
  { value: 'LEGAL_REVIEW', label: '法务复核' },
  { value: 'APPROVING', label: '审批中' },
  { value: 'SIGNING', label: '用印签署' },
  { value: 'PERFORMING', label: '履约中' },
  { value: 'ARCHIVED', label: '已归档' },
  { value: 'TERMINATED', label: '已终止' }
]

export const RISK_LEVELS = [
  { value: 'HIGH', label: '高' },
  { value: 'MEDIUM', label: '中' },
  { value: 'LOW', label: '低' },
  { value: 'NONE', label: '无' }
]

export const REVIEW_STATUS = [
  { value: 'PENDING', label: '待处理' },
  { value: 'RUNNING', label: '进行中' },
  { value: 'SUCCESS', label: '已完成' },
  { value: 'FAILED', label: '预审失败' },
  { value: 'MANUAL', label: '转人工审查' }
]

export const REVIEW_RESULTS = [
  { value: 'ACCEPTED', label: '已采纳' },
  { value: 'MODIFIED', label: '已修改' },
  { value: 'REJECTED', label: '已驳回' }
]

export const SEMANTIC_STATUS = [
  { value: 'DONE', label: '已完成' },
  { value: 'FAILED', label: '未完成' },
  { value: 'SKIPPED', label: '未执行' }
]

export const APPROVAL_STATUS = [
  { value: 'RUNNING', label: '进行中' },
  { value: 'APPROVED', label: '已通过' },
  { value: 'REJECTED', label: '已驳回' }
]

export const APPROVAL_NODE_STATUS = [
  { value: 'PENDING', label: '待处理' },
  { value: 'APPROVED', label: '已通过' },
  { value: 'REJECTED', label: '已驳回' },
  { value: 'CANCELLED', label: '已取消' }
]

export const APPROVAL_NODE_TYPES = [
  { value: 'APPROVAL', label: '审批' },
  { value: 'COUNTERSIGN', label: '会签' },
  { value: 'ADD_SIGN', label: '加签' }
]

export const APPROVAL_MODES = [
  { value: 'SERIAL', label: '串行' },
  { value: 'PARALLEL', label: '并行' }
]

export const NODE_TYPES = [
  { value: 'PAYMENT', label: '付款' },
  { value: 'DELIVERY', label: '交付' },
  { value: 'ACCEPTANCE', label: '验收' },
  { value: 'EXPIRY', label: '到期' }
]

export const NODE_STATUS = [
  { value: 'PENDING', label: '待处理' },
  { value: 'FINISHED', label: '已完成' },
  { value: 'CANCELLED', label: '已作废' }
]

export const ALERT_LEVELS = [
  { value: 1, label: '到期前 30 天' },
  { value: 2, label: '到期前 7 天' },
  { value: 3, label: '到期前 1 天' },
  { value: 4, label: '已逾期' },
  { value: 5, label: '逾期升级' }
]

export const ALERT_CHANNELS = [
  { value: 'INNER', label: '站内消息' },
  { value: 'EMAIL', label: '邮件' },
  { value: 'SMS', label: '短信' }
]

export const ALERT_STATUS = [
  { value: 'PENDING', label: '待投递' },
  { value: 'SENT', label: '已投递' },
  { value: 'FAILED', label: '投递失败' }
]

export const NOTIFY_TYPES = [
  { value: 'APPROVAL_TIMEOUT', label: '审批超时提醒' },
  { value: 'APPROVAL_ESCALATE', label: '审批升级' },
  { value: 'APPROVAL_REJECTED', label: '审批驳回' },
  { value: 'WEEKLY_DIGEST', label: '周度风险通报' },
  { value: 'ARCHIVE_READY', label: '可归档提示' },
  { value: 'ALERT', label: '履约预警' }
]

export const CLAUSE_TYPES = [
  { value: 'PARTY', label: '主体' },
  { value: 'SUBJECT', label: '标的' },
  { value: 'PRICE', label: '价款' },
  { value: 'LIABILITY', label: '违约责任' },
  { value: 'DISPUTE', label: '争议解决' },
  { value: 'CONFIDENTIALITY', label: '保密' },
  { value: 'IP', label: '知识产权' },
  { value: 'TERM', label: '期限' },
  { value: 'FORCE_MAJEURE', label: '不可抗力' },
  { value: 'OTHER', label: '其他' },
  { value: 'ANY', label: '任意条款' }
]

export const ELEMENT_TYPES = [
  { value: 'SUBJECT', label: '主体' },
  { value: 'OBJECT', label: '标的' },
  { value: 'AMOUNT', label: '金额' },
  { value: 'PAYMENT_METHOD', label: '付款方式' },
  { value: 'LIABILITY', label: '违约责任' },
  { value: 'DISPUTE', label: '争议解决' }
]

export const ELEMENT_SOURCES = [
  { value: 'RULE', label: '规则抽取' },
  { value: 'MODEL', label: '模型抽取' }
]

export const MATCH_MODES = [
  { value: 'RULE', label: '规则比对' },
  { value: 'SEMANTIC', label: '语义分析' }
]

export const DATA_SCOPES = [
  { value: 'SELF', label: '本人' },
  { value: 'DEPT', label: '本部门' },
  { value: 'ALL', label: '全公司' }
]

export const CHANGE_TYPES = [
  { value: 'AMOUNT', label: '金额变更' },
  { value: 'TERM', label: '期限变更' },
  { value: 'NODE', label: '节点变更' },
  { value: 'SUPPLEMENT', label: '补充协议' }
]

export const ATTACHMENT_CATEGORIES = [
  { value: 'ATTACHMENT', label: '合同附件' },
  { value: 'SIGNED_FILE', label: '签署完成件' },
  { value: 'EVIDENCE', label: '履约凭证' }
]

export const AUDIT_ACTIONS = [
  { value: 'LOGIN_SUCCESS', label: '登录成功' },
  { value: 'LOGIN_FAIL', label: '登录失败' },
  { value: 'LOGIN_LOCKED', label: '账号锁定' },
  { value: 'VIEW_CONTRACT', label: '查看合同' },
  { value: 'ACCESS_DENIED', label: '越权拒绝' },
  { value: 'STATUS_CHANGE', label: '状态变更' },
  { value: 'EXPORT', label: '导出' },
  { value: 'SEAL', label: '用印登记' },
  { value: 'APPROVAL', label: '审批' },
  { value: 'RISK_REVIEW', label: '风险复核' },
  { value: 'EDIT', label: '编辑' },
  { value: 'UNLOCK', label: '解锁账号' }
]

export const TEMPLATE_STATUS = [
  { value: 'ENABLED', label: '启用' },
  { value: 'DISABLED', label: '停用' }
]

export const USER_STATUS = [
  { value: 'ENABLED', label: '启用' },
  { value: 'DISABLED', label: '停用' }
]

/** 由后端结构化字段自动推导的占位符，其余占位符作为自由文本要素 */
export const STRUCTURED_PLACEHOLDERS = [
  '合同编号',
  '签订日期',
  '甲方名称',
  '相对方名称',
  '相对方联系人',
  '合同金额',
  '履行起始日',
  '履行终止日',
  '付款计划',
  '交付计划',
  '验收计划'
]

export function labelOf(list, value) {
  if (value === null || value === undefined || value === '') {
    return '-'
  }
  const item = list.find((i) => i.value === value)
  return item ? item.label : String(value)
}

export function roleLabel(code) {
  return ROLE_LABELS[code] || code || '-'
}

export function formatAmount(value) {
  if (value === null || value === undefined || value === '') {
    return '-'
  }
  const num = Number(value)
  if (Number.isNaN(num)) {
    return String(value)
  }
  return num.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}

export function formatBytes(size) {
  if (size === null || size === undefined) {
    return '-'
  }
  const num = Number(size)
  if (Number.isNaN(num)) {
    return String(size)
  }
  if (num < 1024) {
    return num + ' B'
  }
  if (num < 1024 * 1024) {
    return (num / 1024).toFixed(1) + ' KB'
  }
  return (num / 1024 / 1024).toFixed(1) + ' MB'
}

function pad(num) {
  return String(num).padStart(2, '0')
}

export function todayStr() {
  const now = new Date()
  return now.getFullYear() + '-' + pad(now.getMonth() + 1) + '-' + pad(now.getDate())
}

export function nowDateTimeStr() {
  const now = new Date()
  return (
    todayStr() + ' ' + pad(now.getHours()) + ':' + pad(now.getMinutes()) + ':' + pad(now.getSeconds())
  )
}

/** 'YYYY-MM' -> 当月首尾日期，用于报表钻取 */
export function monthRange(month) {
  const parts = String(month).split('-')
  const year = Number(parts[0])
  const mon = Number(parts[1])
  const lastDay = new Date(year, mon, 0).getDate()
  return { from: month + '-01', to: month + '-' + pad(lastDay) }
}

/** 解析后端返回的 JSON 字符串字段，失败时返回兜底值 */
export function parseJsonField(text, fallback) {
  if (!text) {
    return fallback
  }
  try {
    return JSON.parse(text)
  } catch (e) {
    return fallback
  }
}

export function yuan(amount) {
  if (amount == null || amount === '') return '—'
  return '¥' + Number(amount).toLocaleString('zh-CN', { maximumFractionDigits: 2 })
}

export function riskText(level) {
  return level ? labelOf(RISK_LEVELS, level) + '风险' : '未评估'
}

export function localDay(date) {
  return [date.getFullYear(), String(date.getMonth()+1).padStart(2,'0'), String(date.getDate()).padStart(2,'0')].join('-')
}
