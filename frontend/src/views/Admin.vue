<template>
  <div>
    <div class="tabs">
      <button
        v-for="tab in tabs"
        :key="tab.key"
        class="tab"
        :class="{ active: active === tab.key }"
        @click="active = tab.key"
      >
        {{ tab.label }}
      </button>
    </div>

    <div v-if="!tabs.length" class="panel">
      <div class="empty">当前账号无管理权限</div>
    </div>

    <!-- 组织与账号 -->
    <div v-if="active === 'org'" class="panel">
      <div class="panel-head">
        <span class="panel-title">账号列表（{{ users.length }}）</span>
        <button class="btn btn-sm btn-primary" @click="openUserCreate">新建账号</button>
      </div>
      <div class="panel-body tight">
        <div v-if="orgError" class="error-box" style="margin: 12px">{{ orgError }}</div>
        <div v-else-if="!users.length" class="empty">暂无账号</div>
        <div v-else class="table-wrap">
          <table class="table">
            <thead>
              <tr>
                <th>账号</th>
                <th>姓名</th>
                <th>部门</th>
                <th>岗位</th>
                <th>角色</th>
                <th>数据范围</th>
                <th>状态</th>
                <th class="num">失败次数</th>
                <th>锁定至</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="user in users" :key="user.id">
                <td class="nowrap">{{ user.username }}</td>
                <td class="nowrap">{{ user.realName }}</td>
                <td class="nowrap">{{ user.deptName }}</td>
                <td class="nowrap">{{ user.post || '-' }}</td>
                <td>{{ (user.roleNames || []).join('、') }}</td>
                <td class="nowrap">
                  <select
                    class="select select-sm"
                    :value="user.dataScope || ''"
                    @change="changeDataScope(user, $event.target.value)"
                  >
                    <option value="">继承角色</option>
                    <option v-for="item in DATA_SCOPES" :key="item.value" :value="item.value">
                      {{ item.label }}
                    </option>
                  </select>
                </td>
                <td class="nowrap">{{ labelOf(USER_STATUS, user.status) }}</td>
                <td class="num">{{ user.failCount }}</td>
                <td class="nowrap">{{ user.lockUntil || '-' }}</td>
                <td class="nowrap">
                  <button class="btn btn-sm" @click="openUserEdit(user)">编辑</button>
                  <button
                    v-if="user.lockUntil || user.failCount > 0"
                    class="btn btn-sm"
                    style="margin-left: 6px"
                    @click="unlock(user)"
                  >
                    解锁
                  </button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </div>

    <!-- 条款规则库 -->
    <div v-if="active === 'rules'" class="panel">
      <div class="panel-head">
        <span class="panel-title">条款规则库（{{ rules.length }}）</span>
        <button v-if="canWriteRule" class="btn btn-sm btn-primary" @click="openRuleCreate">新建规则</button>
      </div>
      <div class="panel-body tight">
        <div v-if="ruleError" class="error-box" style="margin: 12px">{{ ruleError }}</div>
        <div v-else-if="!rules.length" class="empty">暂无规则</div>
        <div v-else class="table-wrap">
          <table class="table">
            <thead>
              <tr>
                <th class="num">ID</th>
                <th>规则名称</th>
                <th>条款类型</th>
                <th>触发条件</th>
                <th>风险等级</th>
                <th>比对方式</th>
                <th>法律依据</th>
                <th>状态</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="rule in rules" :key="rule.id">
                <td class="num">{{ rule.id }}</td>
                <td class="nowrap">{{ rule.ruleName }}</td>
                <td class="nowrap">{{ labelOf(CLAUSE_TYPES, rule.clauseType) }}</td>
                <td><code>{{ rule.triggerExpr }}</code></td>
                <td class="nowrap">{{ labelOf(RISK_LEVELS, rule.riskLevel) }}</td>
                <td class="nowrap">{{ labelOf(MATCH_MODES, rule.matchMode) }}</td>
                <td>
                  <template v-if="rule.legalBasis">
                    <div>{{ rule.legalBasis }}</div>
                    <div class="muted">{{ rule.basisTopic || '' }}</div>
                    <a v-if="rule.sourceUrl" :href="rule.sourceUrl" target="_blank" rel="noopener">核对原文</a>
                  </template>
                  <span v-else class="tag">未标注</span>
                </td>
                <td class="nowrap">{{ rule.enabled === 1 ? '启用' : '停用' }}</td>
                <td class="nowrap">
                  <button class="btn btn-sm" @click="openRuleEdit(rule)">编辑</button>
                  <button class="btn btn-sm" style="margin-left: 6px" @click="openSamples(rule)">负样本</button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </div>

    <!-- 审批路由 -->
    <div v-if="active === 'routes'" class="panel">
      <div class="panel-head">
        <span class="panel-title">审批路由（{{ routes.length }}）</span>
        <button class="btn btn-sm btn-primary" @click="openRouteCreate">新建路由</button>
      </div>
      <div class="panel-body tight">
        <div v-if="routeError" class="error-box" style="margin: 12px">{{ routeError }}</div>
        <div v-else-if="!routes.length" class="empty">暂无审批路由</div>
        <div v-else class="table-wrap">
          <table class="table">
            <thead>
              <tr>
                <th class="num">优先级</th>
                <th>路由名称</th>
                <th>适用条件</th>
                <th>审批节点</th>
                <th>状态</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="route in routes" :key="route.id">
                <td class="num">{{ route.priority }}</td>
                <td class="nowrap">{{ route.name }}</td>
                <td>{{ routeConditionText(route.conditions) }}</td>
                <td>
                  <div v-for="node in route.nodes || []" :key="node.seq">
                    {{ node.seq }}. {{ node.nodeName }}（{{ roleLabel(node.approverRole) }}，{{ labelOf(APPROVAL_MODES, node.mode) }}）
                  </div>
                </td>
                <td class="nowrap">{{ route.enabled === 1 ? '启用' : '停用' }}</td>
                <td class="nowrap"><button class="btn btn-sm" @click="openRouteEdit(route)">编辑</button></td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </div>

    <!-- 系统配置 -->
    <div v-if="active === 'configs'" class="panel">
      <div class="panel-head">
        <span class="panel-title">系统配置</span>
        <button class="btn btn-sm" @click="loadConfigs">刷新</button>
      </div>
      <div class="panel-body tight">
        <div v-if="configError" class="error-box" style="margin: 12px">{{ configError }}</div>
        <div v-else-if="!configs.length" class="empty">暂无配置</div>
        <div v-else class="table-wrap">
          <table class="table">
            <thead>
              <tr>
                <th>配置项</th>
                <th>说明</th>
                <th>配置值</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="config in configs" :key="config.configKey">
                <td class="nowrap"><code>{{ config.configKey }}</code></td>
                <td>{{ config.remark }}</td>
                <td><input v-model.trim="config.configValue" class="input input-sm" style="width: 220px" /></td>
                <td class="nowrap">
                  <button class="btn btn-sm" @click="saveConfig(config)">保存</button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </div>

    <!-- 操作审计 -->
    <div v-if="active === 'audit'" class="panel">
      <div class="panel-head">
        <span class="panel-title">操作审计（{{ auditTotal }}）</span>
        <span class="muted">关键操作留痕，支持按类型与时间检索</span>
      </div>
      <div class="panel-body">
        <div class="grid-4">
          <div class="form-item">
            <label class="form-label">操作类型</label>
            <select v-model="auditFilters.action" class="select">
              <option value="">全部</option>
              <option v-for="item in AUDIT_ACTIONS" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </div>
          <div class="form-item">
            <label class="form-label">对象类型</label>
            <input v-model.trim="auditFilters.targetType" class="input" placeholder="如 contract" />
          </div>
          <div class="form-item">
            <label class="form-label">操作人 ID</label>
            <input v-model.trim="auditFilters.userId" class="input" placeholder="可选" />
          </div>
          <div class="form-item">
            <label class="form-label">时间范围</label>
            <div class="row">
              <input v-model="auditFilters.from" type="date" class="input input-sm" />
              <span class="muted">至</span>
              <input v-model="auditFilters.to" type="date" class="input input-sm" />
            </div>
          </div>
        </div>
        <div class="row">
          <button class="btn btn-primary btn-sm" @click="searchAudit">查询</button>
          <button class="btn btn-sm" @click="resetAudit">重置</button>
        </div>
      </div>
      <div class="panel-body tight">
        <div v-if="auditError" class="error-box" style="margin: 12px">{{ auditError }}</div>
        <div v-else-if="!auditLogs.length" class="empty">暂无审计记录</div>
        <div v-else class="table-wrap">
          <table class="table">
            <thead>
              <tr>
                <th>时间</th>
                <th class="num">操作人</th>
                <th>操作类型</th>
                <th>对象</th>
                <th>详情</th>
                <th>来源 IP</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="log in auditLogs" :key="log.id">
                <td class="nowrap">{{ log.createdAt }}</td>
                <td class="num">{{ log.userId }}</td>
                <td class="nowrap">{{ labelOf(AUDIT_ACTIONS, log.action) }}</td>
                <td class="nowrap">{{ log.targetType }}{{ log.targetId ? '#' + log.targetId : '' }}</td>
                <td>{{ log.detail }}</td>
                <td class="nowrap">{{ log.ip }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <Pager
          :page="auditPage"
          :size="auditSize"
          :total="auditTotal"
          @change="onAuditPage"
          @size="onAuditSize"
        />
      </div>
    </div>

    <!-- 账号弹窗 -->
    <Modal :visible="userVisible" :title="userForm.id ? '编辑账号' : '新建账号'" width="640px" @close="userVisible = false">
      <div v-if="userError" class="error-box">{{ userError }}</div>
      <div class="grid-2">
        <div class="form-item">
          <label class="form-label">登录账号 *</label>
          <input v-model.trim="userForm.username" class="input" :disabled="!!userForm.id" />
        </div>
        <div class="form-item">
          <label class="form-label">姓名 *</label>
          <input v-model.trim="userForm.realName" class="input" />
        </div>
        <div class="form-item">
          <label class="form-label">所属部门 *</label>
          <select v-model.number="userForm.deptId" class="select">
            <option :value="null" disabled>请选择部门</option>
            <option v-for="dept in deptOptions" :key="dept.id" :value="dept.id">{{ dept.label }}</option>
          </select>
        </div>
        <div class="form-item">
          <label class="form-label">岗位</label>
          <input v-model.trim="userForm.post" class="input" />
        </div>
        <div class="form-item">
          <label class="form-label">邮箱</label>
          <input v-model.trim="userForm.email" class="input" />
        </div>
        <div class="form-item">
          <label class="form-label">数据范围</label>
          <select v-model="userForm.dataScope" class="select">
            <option value="">继承角色</option>
            <option v-for="item in DATA_SCOPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div v-if="userForm.id" class="form-item">
          <label class="form-label">账号状态</label>
          <select v-model="userForm.status" class="select">
            <option v-for="item in USER_STATUS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="form-item">
          <label class="form-label">登录密码{{ userForm.id ? '（留空不修改）' : ' *' }}</label>
          <input v-model="userForm.password" type="password" class="input" autocomplete="new-password" />
        </div>
        <div class="form-item">
          <label class="form-label">操作密码{{ userForm.id ? '（留空不修改）' : ' *' }}</label>
          <input v-model="userForm.operationPassword" type="password" class="input" autocomplete="new-password" />
        </div>
      </div>
      <div class="form-item">
        <label class="form-label">角色 *</label>
        <div class="row">
          <label v-for="role in roles" :key="role.id" class="checkbox">
            <input v-model.number="userForm.roleIds" type="checkbox" :value="role.id" />
            {{ role.name }}
          </label>
        </div>
      </div>
      <template #footer>
        <button class="btn" @click="userVisible = false">取消</button>
        <button class="btn btn-primary" :disabled="userSaving" @click="saveUser">
          {{ userSaving ? '保存中…' : '保存' }}
        </button>
      </template>
    </Modal>

    <!-- 规则弹窗 -->
    <Modal :visible="ruleVisible" :title="ruleForm.id ? '编辑规则' : '新建规则'" width="720px" @close="ruleVisible = false">
      <div v-if="ruleFormError" class="error-box">{{ ruleFormError }}</div>
      <div class="grid-2">
        <div class="form-item">
          <label class="form-label">规则名称 *</label>
          <input v-model.trim="ruleForm.ruleName" class="input" />
        </div>
        <div class="form-item">
          <label class="form-label">适用条款类型</label>
          <select v-model="ruleForm.clauseType" class="select">
            <option v-for="item in CLAUSE_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="form-item">
          <label class="form-label">风险等级</label>
          <select v-model="ruleForm.riskLevel" class="select">
            <option v-for="item in RISK_LEVELS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="form-item">
          <label class="form-label">比对方式</label>
          <select v-model="ruleForm.matchMode" class="select">
            <option v-for="item in MATCH_MODES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="form-item">
          <label class="form-label">启用状态</label>
          <select v-model.number="ruleForm.enabled" class="select">
            <option :value="1">启用</option>
            <option :value="0">停用</option>
          </select>
        </div>
      </div>
      <div class="form-item">
        <label class="form-label">触发条件表达式 *</label>
        <textarea v-model.trim="ruleForm.triggerExpr" class="textarea" placeholder="如 regex(违约金.*30%) && absent(验收标准)" />
        <div class="muted">
          支持 regex(...)、absent(...)、pct(op,阈值)、num(op,阈值,锚点)、missing()、semantic()，多个条件以 " &amp;&amp; " 连接
        </div>
      </div>
      <div class="form-item">
        <label class="form-label">风险说明（判断依据）</label>
        <textarea v-model.trim="ruleForm.riskDesc" class="textarea" />
      </div>
      <div class="form-item">
        <label class="form-label">建议表述</label>
        <textarea v-model.trim="ruleForm.suggestion" class="textarea" />
      </div>
      <div class="grid-2">
        <div class="form-item">
          <label class="form-label">依据主题</label>
          <select v-model="ruleForm.basisTopic" class="select">
            <option value="">未指定</option>
            <option v-for="item in legalTopics" :key="item.code" :value="item.code">{{ item.label }}</option>
          </select>
        </div>
        <div class="form-item">
          <label class="form-label">依据来源链接</label>
          <input
            v-model.trim="ruleForm.sourceUrl"
            class="input"
            placeholder="https://flk.npc.gov.cn/..."
          />
        </div>
      </div>
      <div class="form-item">
        <label class="form-label">法律依据</label>
        <textarea
          v-model.trim="ruleForm.legalBasis"
          class="textarea"
          style="min-height: 80px"
          placeholder="如《民法典》第五百八十五条第二款；法释〔2023〕13号第六十五条"
        />
        <div class="muted">
          建议先从法律依据库检索并复制规范引用，来源链接仅允许官方站点：flk.npc.gov.cn、court.gov.cn、gov.cn、htsfwb.samr.gov.cn
        </div>
      </div>
      <template #footer>
        <button class="btn" @click="ruleVisible = false">取消</button>
        <button class="btn btn-primary" :disabled="ruleSaving" @click="saveRule">
          {{ ruleSaving ? '保存中…' : '保存' }}
        </button>
      </template>
    </Modal>

    <!-- 负样本弹窗 -->
    <Modal :visible="sampleVisible" title="规则负样本池" width="760px" @close="sampleVisible = false">
      <div v-if="sampleError" class="error-box">{{ sampleError }}</div>
      <div v-else-if="!samples.length" class="empty">暂无负样本</div>
      <div v-else class="table-wrap">
        <table class="table">
          <thead>
            <tr>
              <th>条款原文</th>
              <th>驳回理由</th>
              <th>修改后文本</th>
              <th>时间</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="sample in samples" :key="sample.id">
              <td>{{ sample.clauseText }}</td>
              <td>{{ sample.rejectReason }}</td>
              <td>{{ sample.modifiedText }}</td>
              <td class="nowrap">{{ sample.createdAt }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </Modal>

    <!-- 路由弹窗 -->
    <Modal :visible="routeVisible" :title="routeForm.id ? '编辑审批路由' : '新建审批路由'" width="760px" @close="routeVisible = false">
      <div v-if="routeFormError" class="error-box">{{ routeFormError }}</div>
      <div class="grid-3">
        <div class="form-item">
          <label class="form-label">路由名称 *</label>
          <input v-model.trim="routeForm.name" class="input" />
        </div>
        <div class="form-item">
          <label class="form-label">优先级（升序匹配）*</label>
          <input v-model.number="routeForm.priority" type="number" class="input" />
        </div>
        <div class="form-item">
          <label class="form-label">启用状态</label>
          <select v-model.number="routeForm.enabled" class="select">
            <option :value="1">启用</option>
            <option :value="0">停用</option>
          </select>
        </div>
      </div>
      <div class="form-item">
        <label class="form-label">适用合同类型（不选表示不限）</label>
        <div class="row">
          <label v-for="item in CONTRACT_TYPES" :key="item.value" class="checkbox">
            <input v-model="routeForm.types" type="checkbox" :value="item.value" />{{ item.label }}
          </label>
        </div>
      </div>
      <div class="grid-3">
        <div class="form-item">
          <label class="form-label">金额下限（元）</label>
          <input v-model.trim="routeForm.amountMin" class="input" placeholder="不限" />
        </div>
        <div class="form-item">
          <label class="form-label">金额上限（元）</label>
          <input v-model.trim="routeForm.amountMax" class="input" placeholder="不限" />
        </div>
        <div class="form-item">
          <label class="form-label">风险等级（不选表示不限）</label>
          <div class="row">
            <label v-for="item in RISK_LEVELS" :key="item.value" class="checkbox">
              <input v-model="routeForm.riskLevels" type="checkbox" :value="item.value" />{{ item.label }}
            </label>
          </div>
        </div>
      </div>
      <div class="form-item">
        <label class="form-label">审批节点 *</label>
        <div v-for="(node, index) in routeForm.nodes" :key="index" class="plan-row" style="grid-template-columns: 60px minmax(0, 1fr) 170px 110px 60px">
          <input v-model.number="node.seq" type="number" class="input input-sm" placeholder="序号" />
          <input v-model.trim="node.nodeName" class="input input-sm" placeholder="节点名称" />
          <select v-model="node.approverRole" class="select select-sm">
            <option value="DEPT_HEAD">部门负责人</option>
            <option value="LEGAL_REVIEWER">法务审核员</option>
            <option value="LEGAL_DIRECTOR">法务主管</option>
            <option value="LEADER">分管领导</option>
          </select>
          <select v-model="node.mode" class="select select-sm">
            <option v-for="item in APPROVAL_MODES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
          <button class="btn btn-sm" :disabled="routeForm.nodes.length <= 1" @click="removeNode(index)">删除</button>
        </div>
        <button class="btn btn-sm" @click="addNode">添加节点</button>
      </div>
      <template #footer>
        <button class="btn" @click="routeVisible = false">取消</button>
        <button class="btn btn-primary" :disabled="routeSaving" @click="saveRoute">
          {{ routeSaving ? '保存中…' : '保存' }}
        </button>
      </template>
    </Modal>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import Modal from '../components/Modal.vue'
import Pager from '../components/Pager.vue'
import { api } from '../api'
import { hasPerm } from '../session'
import {
  APPROVAL_MODES,
  AUDIT_ACTIONS,
  CLAUSE_TYPES,
  CONTRACT_TYPES,
  DATA_SCOPES,
  MATCH_MODES,
  RISK_LEVELS,
  ROLE_LABELS,
  USER_STATUS,
  labelOf
} from '../constants'
import { toast } from '../ui'

const tabs = computed(() => {
  const result = []
  if (hasPerm('org:write')) {
    result.push({ key: 'org', label: '组织与账号' })
  }
  if (hasPerm('rule:read')) {
    result.push({ key: 'rules', label: '条款规则库' })
  }
  if (hasPerm('route:write')) {
    result.push({ key: 'routes', label: '审批路由' })
  }
  if (hasPerm('config:write')) {
    result.push({ key: 'configs', label: '系统配置' })
  }
  if (hasPerm('audit:read')) {
    result.push({ key: 'audit', label: '操作审计' })
  }
  return result
})
const active = ref('')

const canWriteRule = computed(() => hasPerm('rule:write'))
const roleLabel = (code) => ROLE_LABELS[code] || code

// ---------- 组织与账号 ----------
const users = ref([])
const roles = ref([])
const depts = ref([])
const orgError = ref('')
const userVisible = ref(false)
const userError = ref('')
const userSaving = ref(false)
const userForm = reactive({
  id: null,
  username: '',
  realName: '',
  deptId: null,
  post: '',
  email: '',
  status: 'ENABLED',
  dataScope: 'SELF',
  roleIds: [],
  password: '',
  operationPassword: ''
})

const deptOptions = computed(() => {
  const result = []
  const walk = (nodes, depth) => {
    ;(nodes || []).forEach((node) => {
      result.push({ id: node.id, label: '　'.repeat(depth) + node.name })
      walk(node.children, depth + 1)
    })
  }
  walk(depts.value, 0)
  return result
})

async function loadOrg() {
  orgError.value = ''
  try {
    const [userList, roleList, deptList] = await Promise.all([
      api.org.users(),
      api.org.roles(),
      api.org.depts()
    ])
    users.value = userList || []
    roles.value = roleList || []
    depts.value = deptList || []
  } catch (e) {
    orgError.value = e.message
  }
}

function openUserCreate() {
  Object.assign(userForm, {
    id: null,
    username: '',
    realName: '',
    deptId: null,
    post: '',
    email: '',
    status: 'ENABLED',
    dataScope: '',
    roleIds: [],
    password: '',
    operationPassword: ''
  })
  userError.value = ''
  userVisible.value = true
}

function openUserEdit(user) {
  Object.assign(userForm, {
    id: user.id,
    username: user.username,
    realName: user.realName,
    deptId: user.deptId,
    post: user.post || '',
    email: user.email || '',
    status: user.status,
    dataScope: user.dataScope || '',
    roleIds: [...(user.roleIds || [])],
    password: '',
    operationPassword: ''
  })
  userError.value = ''
  userVisible.value = true
}

async function saveUser() {
  userError.value = ''
  userSaving.value = true
  try {
    if (userForm.id) {
      const body = {
        realName: userForm.realName,
        deptId: userForm.deptId,
        post: userForm.post,
        email: userForm.email,
        status: userForm.status,
        dataScope: userForm.dataScope,
        roleIds: userForm.roleIds
      }
      if (userForm.password) {
        body.password = userForm.password
      }
      if (userForm.operationPassword) {
        body.operationPassword = userForm.operationPassword
      }
      await api.org.updateUser(userForm.id, body)
    } else {
      await api.org.createUser({
        username: userForm.username,
        password: userForm.password,
        operationPassword: userForm.operationPassword,
        realName: userForm.realName,
        deptId: userForm.deptId,
        post: userForm.post,
        email: userForm.email,
        roleIds: userForm.roleIds,
        dataScope: userForm.dataScope || null
      })
    }
    toast('账号已保存', 'success')
    userVisible.value = false
    loadOrg()
  } catch (e) {
    userError.value = e.message
  } finally {
    userSaving.value = false
  }
}

async function changeDataScope(user, scope) {
  try {
    await api.org.updateUserDataScope(user.id, scope)
    user.dataScope = scope
    toast('数据范围已更新', 'success')
  } catch (e) {
    toast(e.message, 'error')
    loadOrg()
  }
}

async function unlock(user) {
  try {
    await api.org.unlock(user.id)
    toast('账号已解锁', 'success')
    loadOrg()
  } catch (e) {
    toast(e.message, 'error')
  }
}

// ---------- 条款规则 ----------
const rules = ref([])
const ruleError = ref('')
const ruleVisible = ref(false)
const ruleFormError = ref('')
const ruleSaving = ref(false)
const ruleForm = reactive({
  id: null,
  ruleName: '',
  clauseType: 'ANY',
  triggerExpr: '',
  riskLevel: 'MEDIUM',
  riskDesc: '',
  suggestion: '',
  matchMode: 'RULE',
  enabled: 1,
  legalBasis: '',
  basisTopic: '',
  sourceUrl: ''
})

/** 依据主题字典：来自法律依据库，保证与条文检索口径一致 */
const legalTopics = ref([])

const samples = ref([])
const sampleVisible = ref(false)
const sampleError = ref('')

async function loadLegalTopics() {
  if (legalTopics.value.length) {
    return
  }
  try {
    legalTopics.value = (await api.legal.topics()) || []
  } catch (e) {
    legalTopics.value = []
  }
}

async function loadRules() {
  ruleError.value = ''
  try {
    rules.value = (await api.clauseRules.list()) || []
  } catch (e) {
    ruleError.value = e.message
  }
}

function openRuleCreate() {
  Object.assign(ruleForm, {
    id: null,
    ruleName: '',
    clauseType: 'ANY',
    triggerExpr: '',
    riskLevel: 'MEDIUM',
    riskDesc: '',
    suggestion: '',
    matchMode: 'RULE',
    enabled: 1,
    legalBasis: '',
    basisTopic: '',
    sourceUrl: ''
  })
  ruleFormError.value = ''
  ruleVisible.value = true
  loadLegalTopics()
}

function openRuleEdit(rule) {
  Object.assign(ruleForm, {
    id: rule.id,
    ruleName: rule.ruleName,
    clauseType: rule.clauseType,
    triggerExpr: rule.triggerExpr,
    riskLevel: rule.riskLevel,
    riskDesc: rule.riskDesc || '',
    suggestion: rule.suggestion || '',
    matchMode: rule.matchMode,
    enabled: rule.enabled,
    legalBasis: rule.legalBasis || '',
    basisTopic: rule.basisTopic || '',
    sourceUrl: rule.sourceUrl || ''
  })
  ruleFormError.value = ''
  ruleVisible.value = true
  loadLegalTopics()
}

async function saveRule() {
  ruleFormError.value = ''
  ruleSaving.value = true
  const body = {
    ruleName: ruleForm.ruleName,
    clauseType: ruleForm.clauseType,
    triggerExpr: ruleForm.triggerExpr,
    riskLevel: ruleForm.riskLevel,
    riskDesc: ruleForm.riskDesc,
    suggestion: ruleForm.suggestion,
    matchMode: ruleForm.matchMode,
    enabled: ruleForm.enabled,
    legalBasis: ruleForm.legalBasis || null,
    basisTopic: ruleForm.basisTopic || null,
    sourceUrl: ruleForm.sourceUrl || null
  }
  try {
    if (ruleForm.id) {
      await api.clauseRules.update(ruleForm.id, body)
    } else {
      await api.clauseRules.create(body)
    }
    toast('规则已保存', 'success')
    ruleVisible.value = false
    loadRules()
  } catch (e) {
    ruleFormError.value = e.message
  } finally {
    ruleSaving.value = false
  }
}

async function openSamples(rule) {
  samples.value = []
  sampleError.value = ''
  sampleVisible.value = true
  try {
    samples.value = (await api.clauseRules.negativeSamples(rule.id)) || []
  } catch (e) {
    sampleError.value = e.message
  }
}

// ---------- 审批路由 ----------
const routes = ref([])
const routeError = ref('')
const routeVisible = ref(false)
const routeFormError = ref('')
const routeSaving = ref(false)
const routeForm = reactive({
  id: null,
  name: '',
  priority: 100,
  enabled: 1,
  types: [],
  amountMin: '',
  amountMax: '',
  riskLevels: [],
  nodes: []
})

async function loadRoutes() {
  routeError.value = ''
  try {
    routes.value = (await api.approvals.routes()) || []
  } catch (e) {
    routeError.value = e.message
  }
}

function emptyNode(seq) {
  return { seq, nodeName: '', approverRole: 'DEPT_HEAD', mode: 'SERIAL' }
}

function openRouteCreate() {
  Object.assign(routeForm, {
    id: null,
    name: '',
    priority: 100,
    enabled: 1,
    types: [],
    amountMin: '',
    amountMax: '',
    riskLevels: [],
    nodes: [emptyNode(1)]
  })
  routeFormError.value = ''
  routeVisible.value = true
}

function openRouteEdit(route) {
  const conditions = route.conditions || {}
  Object.assign(routeForm, {
    id: route.id,
    name: route.name,
    priority: route.priority,
    enabled: route.enabled,
    types: [...(conditions.types || [])],
    amountMin: conditions.amountMin === null || conditions.amountMin === undefined ? '' : String(conditions.amountMin),
    amountMax: conditions.amountMax === null || conditions.amountMax === undefined ? '' : String(conditions.amountMax),
    riskLevels: [...(conditions.riskLevels || [])],
    nodes: (route.nodes || []).map((node) => ({ ...node }))
  })
  if (!routeForm.nodes.length) {
    routeForm.nodes = [emptyNode(1)]
  }
  routeFormError.value = ''
  routeVisible.value = true
}

function addNode() {
  routeForm.nodes.push(emptyNode(routeForm.nodes.length + 1))
}

function removeNode(index) {
  routeForm.nodes.splice(index, 1)
}

function routeConditionText(conditions) {
  if (!conditions) {
    return '不限'
  }
  const parts = []
  if (conditions.types && conditions.types.length) {
    parts.push('类型：' + conditions.types.map((t) => labelOf(CONTRACT_TYPES, t)).join('/'))
  }
  if (conditions.amountMin !== null && conditions.amountMin !== undefined) {
    parts.push('金额≥' + Number(conditions.amountMin).toLocaleString('zh-CN'))
  }
  if (conditions.amountMax !== null && conditions.amountMax !== undefined) {
    parts.push('金额≤' + Number(conditions.amountMax).toLocaleString('zh-CN'))
  }
  if (conditions.riskLevels && conditions.riskLevels.length) {
    parts.push('风险：' + conditions.riskLevels.map((r) => labelOf(RISK_LEVELS, r)).join('/'))
  }
  return parts.length ? parts.join('；') : '不限'
}

async function saveRoute() {
  routeFormError.value = ''
  routeSaving.value = true
  const body = {
    name: routeForm.name,
    priority: routeForm.priority,
    enabled: routeForm.enabled,
    conditions: {
      types: routeForm.types,
      amountMin: routeForm.amountMin === '' ? null : routeForm.amountMin,
      amountMax: routeForm.amountMax === '' ? null : routeForm.amountMax,
      riskLevels: routeForm.riskLevels
    },
    nodes: routeForm.nodes
  }
  try {
    if (routeForm.id) {
      await api.approvals.updateRoute(routeForm.id, body)
    } else {
      await api.approvals.createRoute(body)
    }
    toast('审批路由已保存', 'success')
    routeVisible.value = false
    loadRoutes()
  } catch (e) {
    routeFormError.value = e.message
  } finally {
    routeSaving.value = false
  }
}

// ---------- 系统配置 ----------
const configs = ref([])
const configError = ref('')

async function loadConfigs() {
  configError.value = ''
  try {
    configs.value = (await api.configs.list()) || []
  } catch (e) {
    configError.value = e.message
  }
}

async function saveConfig(config) {
  try {
    const updated = await api.configs.update(config.configKey, config.configValue)
    config.configValue = updated.configValue
    toast('配置已更新', 'success')
  } catch (e) {
    toast(e.message, 'error')
  }
}

// ---------- 操作审计 ----------
const auditLogs = ref([])
const auditTotal = ref(0)
const auditPage = ref(1)
const auditSize = ref(20)
const auditError = ref('')
const auditFilters = reactive({ action: '', targetType: '', userId: '', from: '', to: '' })

async function loadAudit() {
  auditError.value = ''
  try {
    const data = await api.auditLogs.list({
      page: auditPage.value,
      size: auditSize.value,
      action: auditFilters.action,
      targetType: auditFilters.targetType,
      userId: auditFilters.userId,
      from: auditFilters.from,
      to: auditFilters.to
    })
    auditTotal.value = data.total
    auditLogs.value = data.list || []
  } catch (e) {
    auditError.value = e.message
    auditLogs.value = []
    auditTotal.value = 0
  }
}

function searchAudit() {
  auditPage.value = 1
  loadAudit()
}

function resetAudit() {
  Object.assign(auditFilters, { action: '', targetType: '', userId: '', from: '', to: '' })
  searchAudit()
}

function onAuditPage(next) {
  auditPage.value = next
  loadAudit()
}

function onAuditSize(next) {
  auditSize.value = next
  auditPage.value = 1
  loadAudit()
}

// ---------- 初始化 ----------
function loadTab(key) {
  if (key === 'org') {
    loadOrg()
  } else if (key === 'rules') {
    loadRules()
  } else if (key === 'routes') {
    loadRoutes()
  } else if (key === 'configs') {
    loadConfigs()
  } else if (key === 'audit') {
    loadAudit()
  }
}

watch(active, (key) => {
  if (key) {
    loadTab(key)
  }
})

onMounted(() => {
  if (tabs.value.length) {
    active.value = tabs.value[0].key
  }
})
</script>
