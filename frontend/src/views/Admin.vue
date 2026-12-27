<template>
  <div class="admin-workspace">
    <Teleport to="#page-actions">
      <button v-if="active === 'org'" class="btn btn-primary" :disabled="loading" @click="openUserCreate">
        <span class="icon" v-html="ICONS.plus"></span>新建账号
      </button>
      <button v-else-if="active === 'rules' && canWriteRule" class="btn btn-primary" @click="openRuleCreate">
        <span class="icon" v-html="ICONS.plus"></span>新建规则
      </button>
      <button v-else-if="active === 'routes'" class="btn btn-primary" @click="openRouteCreate">
        <span class="icon" v-html="ICONS.plus"></span>新建路由
      </button>
      <button
        v-else-if="active"
        class="btn"
        :disabled="loading || configSaving !== null"
        @click="loadTab(active)"
      >
        <span class="icon" v-html="ICONS.refresh"></span>刷新
      </button>
    </Teleport>

    <div v-if="!tabs.length" class="sheet empty">当前账号无管理权限</div>
    <section v-else class="sheet">
      <header class="toolbar">
        <div class="switcher segment" aria-label="管理模块">
          <button
            v-for="tab in tabs"
            :key="tab.key"
            :class="{ on: active === tab.key }"
            :aria-pressed="active === tab.key"
            @click="active = tab.key"
            :aria-label="tab.label"
          >
            <span class="tab-name">{{ tab.label }}</span>
            <span class="tab-short">{{ shortLabels[tab.key] }}</span>
          </button>
        </div>
        <div v-if="active !== 'audit'" class="toolset">
          <label class="search-field">
            <span class="icon" v-html="ICONS.search"></span>
            <input v-model="keyword" type="search" :placeholder="hints[active]" :aria-label="hints[active]" />
          </label>
          <select v-if="active === 'org'" v-model="filter" class="select" aria-label="账号状态">
            <option value="">全部状态</option>
            <option v-for="opt in USER_STATUS" :key="opt.value" :value="opt.value">{{ opt.label }}</option>
          </select>
          <select v-if="active === 'rules'" v-model="filter" class="select" aria-label="风险等级">
            <option value="">全部风险</option>
            <option v-for="opt in RISK_LEVELS" :key="opt.value" :value="opt.value">
              {{ opt.label }}风险
            </option>
          </select>
        </div>
        <span v-else class="muted">共 {{ auditTotal }} 条审计记录</span>
      </header>
      <form v-if="active === 'audit'" class="audit-filters" @submit.prevent="searchAudit">
        <select v-model="auditFilters.action" class="select" aria-label="操作类型">
          <option value="">全部操作</option>
          <option v-for="item in AUDIT_ACTIONS" :key="item.value" :value="item.value">
            {{ item.label }}
          </option>
        </select>
        <input
          v-model.trim="auditFilters.targetType"
          class="input"
          aria-label="对象类型"
          placeholder="对象类型"
        />
        <input
          v-model.trim="auditFilters.userId"
          class="input"
          type="number"
          min="1"
          placeholder="操作人 ID"
          aria-label="操作人 ID"
        />
        <div class="inline date-range">
          <input v-model="auditFilters.from" type="date" class="input" aria-label="开始日期" />
          <span class="muted">至</span>
          <input
            v-model="auditFilters.to"
            type="date"
            class="input"
            aria-label="结束日期"
            :min="auditFilters.from"
          />
        </div>
        <div class="inline">
          <button class="btn btn-primary" :disabled="loading">查询</button>
          <button type="button" class="btn" :disabled="loading" @click="resetAudit">重置</button>
        </div>
      </form>

      <div v-if="loading" class="empty" role="status">正在加载…</div>
      <div v-else-if="loadError" role="alert" class="empty">
        {{ loadError }} <button class="link-btn" @click="loadTab(active)">重试</button>
      </div>
      <div v-else-if="!rows.length" class="empty">
        {{ keyword || filter ? '没有匹配的记录' : '暂无记录' }}
        <button v-if="keyword || filter" class="link-btn" @click="resetFilters">清除筛选</button>
      </div>
      <div v-else class="admin-body">
        <div class="table-wrap">
          <table v-if="active === 'org'" class="data-table admin-table">
            <thead>
              <tr>
                <th>姓名 / 账号</th>
                <th>部门 / 岗位</th>
                <th>角色</th>
                <th>数据范围</th>
                <th>状态</th>
                <th>登录失败</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="user in rows" :key="user.id">
                <td data-label="账号">
                  <div class="identity">
                    <span class="initial" aria-hidden="true">{{
                      (user.realName || user.username).slice(0, 1)
                    }}</span>
                    <div>
                      <strong>{{ user.realName }}</strong
                      ><small>{{ user.username }}</small>
                    </div>
                  </div>
                </td>
                <td data-label="部门">
                  {{ user.deptName || '—' }}<small v-if="user.post">{{ user.post }}</small>
                </td>
                <td data-label="角色">{{ (user.roleNames || []).join('、') || '—' }}</td>
                <td data-label="数据范围">
                  <select
                    class="select select-sm"
                    :aria-label="user.realName + '的数据范围'"
                    :value="user.dataScope || ''"
                    @change="askScope(user, $event.target)"
                  >
                    <option value="">继承角色</option>
                    <option v-for="item in DATA_SCOPES" :key="item.value" :value="item.value">
                      {{ item.label }}
                    </option>
                  </select>
                </td>
                <td data-label="状态">
                  <span class="pill" :class="{ valid: user.status === 'ENABLED' }">{{
                    labelOf(USER_STATUS, user.status)
                  }}</span>
                </td>
                <td data-label="登录失败">
                  {{ user.failCount || 0 }} 次<small v-if="user.lockUntil">锁定至 {{ user.lockUntil }}</small>
                </td>
                <td data-label="操作">
                  <div class="inline">
                    <button class="link-btn" @click="openUserEdit(user)">编辑</button>
                    <button
                      v-if="user.lockUntil || user.failCount > 0"
                      class="link-btn"
                      @click="unlock(user)"
                    >
                      解锁
                    </button>
                  </div>
                </td>
              </tr>
            </tbody>
          </table>

          <table v-else-if="active === 'rules'" class="data-table admin-table rules-table">
            <thead>
              <tr>
                <th>规则名称 / 条款</th>
                <th>触发条件 / 比对方式</th>
                <th>风险等级</th>
                <th>法律依据</th>
                <th>状态</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="rule in rows" :key="rule.id">
                <td data-label="规则">
                  <strong>{{ rule.ruleName }}</strong
                  ><small>#{{ rule.id }} · {{ labelOf(CLAUSE_TYPES, rule.clauseType) }}</small>
                </td>
                <td data-label="触发条件">
                  <code>{{ rule.triggerExpr }}</code
                  ><small>{{ labelOf(MATCH_MODES, rule.matchMode) }}</small>
                </td>
                <td data-label="风险">
                  <span class="pill" :class="rule.riskLevel"
                    >{{ labelOf(RISK_LEVELS, rule.riskLevel) }}风险</span
                  >
                </td>
                <td data-label="法律依据">
                  {{ rule.legalBasis || '未标注' }}
                  <small v-if="rule.basisTopic || rule.sourceUrl"
                    >{{ topicName(rule.basisTopic) }}
                    <a
                      v-if="rule.sourceUrl"
                      class="link-btn"
                      :href="rule.sourceUrl"
                      target="_blank"
                      rel="noopener noreferrer"
                      >核对原文</a
                    >
                  </small>
                </td>
                <td data-label="状态">
                  <span class="pill" :class="{ valid: rule.enabled === 1 }">{{
                    rule.enabled === 1 ? '启用' : '停用'
                  }}</span>
                </td>
                <td data-label="操作">
                  <div class="inline">
                    <button class="link-btn" @click="openRuleEdit(rule)">
                      {{ canWriteRule ? '编辑' : '查看' }}
                    </button>
                    <button class="link-btn" @click="openSamples(rule)">负样本</button>
                  </div>
                </td>
              </tr>
            </tbody>
          </table>
          <table v-else-if="active === 'routes'" class="data-table admin-table">
            <thead>
              <tr>
                <th>优先级</th>
                <th>路由名称</th>
                <th>适用条件</th>
                <th>审批节点</th>
                <th>状态</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="route in rows" :key="route.id">
                <td data-label="优先级">{{ route.priority }}</td>
                <td data-label="路由名称">
                  <strong>{{ route.name }}</strong>
                </td>
                <td data-label="适用条件">{{ routeConditionText(route.conditions) }}</td>
                <td data-label="审批节点">
                  <div>
                    <div
                      v-for="node in route.nodes || []"
                      :key="node.seq"
                      aria-label="审批序号"
                      class="route-step"
                    >
                      <i class="count">{{ node.seq }}</i> {{ node.nodeName
                      }}<span class="muted"
                        ><template v-if="roleLabel(node.approverRole) !== node.nodeName"
                          >{{ roleLabel(node.approverRole) }} · </template
                        >{{ labelOf(APPROVAL_MODES, node.mode) }}</span
                      >
                    </div>
                  </div>
                </td>
                <td data-label="状态">
                  <span class="pill" :class="{ valid: route.enabled === 1 }">{{
                    route.enabled === 1 ? '启用' : '停用'
                  }}</span>
                </td>
                <td data-label="操作">
                  <button class="link-btn" @click="openRouteEdit(route)">编辑</button>
                </td>
              </tr>
            </tbody>
          </table>
          <div v-else-if="active === 'configs'">
            <form
              v-for="config in rows"
              :key="config.configKey"
              class="setting"
              @submit.prevent="saveConfig(config)"
            >
              <label :for="'setting-' + config.configKey"
                ><strong>{{ config.description || config.configKey }}</strong
                ><small v-if="config.description">{{ config.configKey }}</small></label
              >
              <select
                v-if="['true', 'false'].includes(config.original)"
                :id="'setting-' + config.configKey"
                v-model="config.configValue"
                :disabled="configSaving === config.configKey"
                class="select"
              >
                <option value="true">启用</option>
                <option value="false">停用</option>
              </select>
              <input
                v-else
                v-model.trim="config.configValue"
                :id="'setting-' + config.configKey"
                class="input"
                :disabled="configSaving === config.configKey"
              />
              <button
                class="btn btn-sm"
                :class="{ 'btn-primary': config.configValue !== config.original }"
                :disabled="configSaving !== null || config.configValue === config.original"
              >
                {{ configSaving === config.configKey ? '保存中…' : '保存' }}
              </button>
            </form>
          </div>
          <table v-else-if="active === 'audit'" class="data-table admin-table">
            <thead>
              <tr>
                <th>时间</th>
                <th>操作人 ID</th>
                <th>操作类型</th>
                <th>对象</th>
                <th>详情</th>
                <th>来源 IP</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="log in rows" :key="log.id">
                <td data-label="时间">{{ log.createdAt }}</td>
                <td data-label="操作人 ID">{{ log.userId ?? '—' }}</td>
                <td data-label="操作类型">{{ labelOf(AUDIT_ACTIONS, log.action) }}</td>
                <td data-label="对象">{{ log.targetType }}{{ log.targetId ? '#' + log.targetId : '' }}</td>
                <td data-label="详情">{{ log.detail || '—' }}</td>
                <td class="audit-ip" data-label="来源 IP">{{ log.ip || '—' }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <Pager
          v-if="active === 'audit'"
          :page="auditPage"
          :size="auditSize"
          :total="auditTotal"
          @change="onAuditPage"
          @size="onAuditSize"
        />
        <Pager
          v-else
          :page="page"
          :size="size"
          :total="filtered.length"
          @change="page = $event"
          @size="setSize"
        />
      </div>
    </section>

    <Modal :visible="!!scopeChange" title="调整数据范围" width="430px" @close="cancelScope">
      <div v-if="scopeChange">
        {{ scopeChange.user.realName }}（{{ scopeChange.user.username }}）的数据范围将从「{{
          scopeName(scopeChange.user.dataScope)
        }}」改为「{{ scopeName(scopeChange.scope) }}」。
        <div class="muted">此操作会影响该账号可查看的业务数据。</div>
      </div>
      <template #footer>
        <button class="btn" :disabled="scopeSaving" @click="cancelScope">取消</button>
        <button class="btn btn-primary" :disabled="scopeSaving" @click="changeDataScope">确认修改</button>
      </template>
    </Modal>

    <!-- 账号弹窗 -->
    <Modal
      :visible="userVisible"
      :title="userForm.id ? '编辑账号' : '新建账号'"
      width="640px"
      @close="userVisible = false"
    >
      <div v-if="userError" role="alert" class="error-box">{{ userError }}</div>
      <div class="grid-2">
        <div class="form-item">
          <label class="form-label" for="userForm.username">登录账号 *</label>
          <input
            id="userForm.username"
            v-model.trim="userForm.username"
            class="input"
            :disabled="!!userForm.id"
          />
        </div>
        <div class="form-item">
          <label class="form-label" for="userForm.realName">姓名 *</label>
          <input id="userForm.realName" v-model.trim="userForm.realName" class="input" />
        </div>
        <div class="form-item">
          <label class="form-label" for="userForm.deptId">所属部门 *</label>
          <select id="userForm.deptId" v-model.number="userForm.deptId" class="select">
            <option :value="null" disabled>请选择部门</option>
            <option v-for="dept in deptOptions" :key="dept.id" :value="dept.id">{{ dept.label }}</option>
          </select>
        </div>
        <div class="form-item">
          <label class="form-label" for="userForm.post">岗位</label>
          <input id="userForm.post" v-model.trim="userForm.post" class="input" />
        </div>
        <div class="form-item">
          <label class="form-label" for="userForm.email">邮箱</label>
          <input id="userForm.email" v-model.trim="userForm.email" class="input" />
        </div>
        <div class="form-item">
          <label class="form-label" for="userForm.dataScope">数据范围</label>
          <select id="userForm.dataScope" v-model="userForm.dataScope" class="select">
            <option value="">继承角色</option>
            <option v-for="item in DATA_SCOPES" :key="item.value" :value="item.value">
              {{ item.label }}
            </option>
          </select>
        </div>
        <div v-if="userForm.id" class="form-item">
          <label class="form-label" for="userForm.status">账号状态</label>
          <select id="userForm.status" v-model="userForm.status" class="select">
            <option v-for="item in USER_STATUS" :key="item.value" :value="item.value">
              {{ item.label }}
            </option>
          </select>
        </div>
        <div class="form-item">
          <label class="form-label" for="userForm.password"
            >登录密码{{ userForm.id ? '（留空不修改）' : ' *' }}</label
          >
          <input
            id="userForm.password"
            v-model="userForm.password"
            type="password"
            class="input"
            autocomplete="new-password"
          />
        </div>
        <div class="form-item">
          <label class="form-label" for="userForm.operationPassword"
            >操作密码{{ userForm.id ? '（留空不修改）' : ' *' }}</label
          >
          <input
            id="userForm.operationPassword"
            v-model="userForm.operationPassword"
            type="password"
            class="input"
            autocomplete="new-password"
          />
        </div>
      </div>
      <div class="form-item">
        <label class="form-label">角色 *</label>
        <div class="row role-list">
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
    <Modal
      :visible="ruleVisible"
      :title="!canWriteRule ? '查看规则' : ruleForm.id ? '编辑规则' : '新建规则'"
      width="720px"
      @close="ruleVisible = false"
    >
      <fieldset class="rule-fields" :disabled="!canWriteRule">
        <div v-if="ruleFormError" role="alert" class="error-box">{{ ruleFormError }}</div>
        <div class="grid-2">
          <div class="form-item">
            <label class="form-label" for="ruleForm.ruleName">规则名称 *</label>
            <input id="ruleForm.ruleName" v-model.trim="ruleForm.ruleName" class="input" />
          </div>
          <div class="form-item">
            <label class="form-label" for="ruleForm.clauseType">适用条款类型</label>
            <select id="ruleForm.clauseType" v-model="ruleForm.clauseType" class="select">
              <option v-for="item in CLAUSE_TYPES" :key="item.value" :value="item.value">
                {{ item.label }}
              </option>
            </select>
          </div>
          <div class="form-item">
            <label class="form-label" for="ruleForm.riskLevel">风险等级</label>
            <select id="ruleForm.riskLevel" v-model="ruleForm.riskLevel" class="select">
              <option v-for="item in RISK_LEVELS" :key="item.value" :value="item.value">
                {{ item.label }}
              </option>
            </select>
          </div>
          <div class="form-item">
            <label class="form-label" for="ruleForm.matchMode">比对方式</label>
            <select id="ruleForm.matchMode" v-model="ruleForm.matchMode" class="select">
              <option v-for="item in MATCH_MODES" :key="item.value" :value="item.value">
                {{ item.label }}
              </option>
            </select>
          </div>
          <div class="form-item">
            <label class="form-label" for="ruleForm.enabled">启用状态</label>
            <select id="ruleForm.enabled" v-model.number="ruleForm.enabled" class="select">
              <option :value="1">启用</option>
              <option :value="0">停用</option>
            </select>
          </div>
        </div>
        <div class="form-item">
          <label class="form-label" for="ruleForm.triggerExpr">触发条件表达式 *</label>
          <textarea
            id="ruleForm.triggerExpr"
            v-model.trim="ruleForm.triggerExpr"
            class="textarea"
            placeholder="如 regex(违约金.*30%) && absent(验收标准)"
          />
          <div class="muted">
            支持 regex(...)、absent(...)、pct(op,阈值)、num(op,阈值,锚点)、missing()、semantic()，多个条件以 "
            &amp;&amp; " 连接
          </div>
        </div>
        <div class="form-item">
          <label class="form-label" for="ruleForm.riskDesc">风险说明（判断依据）</label>
          <textarea id="ruleForm.riskDesc" v-model.trim="ruleForm.riskDesc" class="textarea" />
        </div>
        <div class="form-item">
          <label class="form-label" for="ruleForm.suggestion">建议表述</label>
          <textarea id="ruleForm.suggestion" v-model.trim="ruleForm.suggestion" class="textarea" />
        </div>
        <div class="grid-2">
          <div class="form-item">
            <label class="form-label" for="ruleForm.basisTopic">依据主题</label>
            <select id="ruleForm.basisTopic" v-model="ruleForm.basisTopic" class="select">
              <option value="">未指定</option>
              <option v-for="item in legalTopics" :key="item.code" :value="item.code">
                {{ item.label }}
              </option>
            </select>
          </div>
          <div class="form-item">
            <label class="form-label" for="ruleForm.sourceUrl">依据来源链接</label>
            <input
              id="ruleForm.sourceUrl"
              v-model.trim="ruleForm.sourceUrl"
              class="input"
              placeholder="https://flk.npc.gov.cn/..."
            />
          </div>
        </div>
        <div class="form-item">
          <label class="form-label" for="ruleForm.legalBasis">法律依据</label>
          <textarea
            id="ruleForm.legalBasis"
            v-model.trim="ruleForm.legalBasis"
            class="textarea"
            style="min-height: 80px"
            placeholder="如《民法典》第五百八十五条第二款；法释〔2023〕13号第六十五条"
          />
          <div class="muted">
            建议先从法律依据库检索并复制规范引用，来源链接仅允许官方站点：flk.npc.gov.cn、court.gov.cn、gov.cn、htsfwb.samr.gov.cn
          </div>
        </div>
      </fieldset>
      <template v-if="canWriteRule" #footer>
        <button class="btn" @click="ruleVisible = false">取消</button>
        <button class="btn btn-primary" :disabled="ruleSaving" @click="saveRule">
          {{ ruleSaving ? '保存中…' : '保存' }}
        </button>
      </template>
    </Modal>

    <!-- 负样本弹窗 -->
    <Modal :visible="sampleVisible" title="规则负样本池" width="760px" @close="sampleVisible = false">
      <div v-if="sampleError" role="alert" class="error-box">{{ sampleError }}</div>
      <div v-else-if="samplesLoading" class="empty">正在加载…</div>
      <div v-else-if="!samples.length" class="empty">暂无负样本</div>
      <div v-else class="table-wrap">
        <table class="table samples-table">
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
    <Modal
      :visible="routeVisible"
      :title="routeForm.id ? '编辑审批路由' : '新建审批路由'"
      width="760px"
      @close="routeVisible = false"
    >
      <div v-if="routeFormError" role="alert" class="error-box">{{ routeFormError }}</div>
      <div class="grid-3">
        <div class="form-item">
          <label class="form-label" for="routeForm.name">路由名称 *</label>
          <input id="routeForm.name" v-model.trim="routeForm.name" class="input" />
        </div>
        <div class="form-item">
          <label class="form-label" for="routeForm.priority">优先级（升序匹配）*</label>
          <input id="routeForm.priority" v-model.number="routeForm.priority" type="number" class="input" />
        </div>
        <div class="form-item">
          <label class="form-label" for="routeForm.enabled">启用状态</label>
          <select id="routeForm.enabled" v-model.number="routeForm.enabled" class="select">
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
          <label class="form-label" for="routeForm.amountMin">金额下限（元）</label>
          <input
            id="routeForm.amountMin"
            v-model.trim="routeForm.amountMin"
            class="input"
            placeholder="不限"
          />
        </div>
        <div class="form-item">
          <label class="form-label" for="routeForm.amountMax">金额上限（元）</label>
          <input
            id="routeForm.amountMax"
            v-model.trim="routeForm.amountMax"
            class="input"
            placeholder="不限"
          />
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
        <div v-for="(node, index) in routeForm.nodes" :key="index" class="node-row">
          <input
            v-model.number="node.seq"
            aria-label="审批序号"
            type="number"
            class="input input-sm"
            placeholder="序号"
          />
          <input
            v-model.trim="node.nodeName"
            aria-label="节点名称"
            class="input input-sm"
            placeholder="节点名称"
          />
          <select v-model="node.approverRole" aria-label="审批角色" class="select select-sm">
            <option value="DEPT_HEAD">部门负责人</option>
            <option value="LEGAL_REVIEWER">法务审核员</option>
            <option value="LEGAL_DIRECTOR">法务主管</option>
            <option value="LEADER">分管领导</option>
          </select>
          <select v-model="node.mode" aria-label="审批方式" class="select select-sm">
            <option v-for="item in APPROVAL_MODES" :key="item.value" :value="item.value">
              {{ item.label }}
            </option>
          </select>
          <button class="btn btn-sm" :disabled="routeForm.nodes.length <= 1" @click="removeNode(index)">
            删除
          </button>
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
import { ICONS } from '../icons'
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

const shortLabels = { org: '账号', rules: '规则', routes: '路由', configs: '配置', audit: '审计' }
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

const scopeSaving = ref(false)
const scopeChange = ref(null)
function scopeName(scope) {
  return scope ? labelOf(DATA_SCOPES, scope) : '继承角色'
}
function askScope(user, input) {
  scopeChange.value = { user, scope: input.value }
  input.value = user.dataScope || ''
}
function cancelScope() {
  if (!scopeSaving.value) scopeChange.value = null
}
async function changeDataScope() {
  if (scopeSaving.value || !scopeChange.value) return
  const { user, scope } = scopeChange.value
  scopeSaving.value = true
  try {
    await api.org.updateUserDataScope(user.id, scope)
    user.dataScope = scope
    scopeChange.value = null
    toast('数据范围已更新', 'success')
  } catch (e) {
    toast(e.message, 'error')
  } finally {
    scopeSaving.value = false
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
function topicName(code) {
  return legalTopics.value.find((topic) => topic.code === code)?.label || code
}

const samples = ref([])
const sampleVisible = ref(false)
const samplesLoading = ref(false)
let sampleRequest = 0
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
  loadLegalTopics()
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
  if (!canWriteRule.value || ruleSaving.value) return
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
  const requestId = ++sampleRequest
  samplesLoading.value = true
  samples.value = []
  sampleError.value = ''
  sampleVisible.value = true
  try {
    const data = await api.clauseRules.negativeSamples(rule.id)
    if (requestId === sampleRequest) samples.value = data || []
  } catch (e) {
    if (requestId === sampleRequest) sampleError.value = e.message
  } finally {
    if (requestId === sampleRequest) samplesLoading.value = false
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
    amountMin:
      conditions.amountMin === null || conditions.amountMin === undefined ? '' : String(conditions.amountMin),
    amountMax:
      conditions.amountMax === null || conditions.amountMax === undefined ? '' : String(conditions.amountMax),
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
const configSaving = ref(null)

async function loadConfigs() {
  configError.value = ''
  try {
    configs.value = ((await api.configs.list()) || []).map((item) => ({
      ...item,
      original: item.configValue
    }))
  } catch (e) {
    configError.value = e.message
  }
}

async function saveConfig(config) {
  if (configSaving.value !== null || config.configValue === config.original) return
  configSaving.value = config.configKey
  try {
    const updated = await api.configs.update(config.configKey, config.configValue)
    config.configValue = updated.configValue
    config.original = updated.configValue
    toast('配置已更新', 'success')
  } catch (e) {
    toast(e.message, 'error')
  } finally {
    configSaving.value = null
  }
}

// ---------- 操作审计 ----------
const auditLogs = ref([])
const auditTotal = ref(0)
const auditPage = ref(1)
const auditSize = ref(20)
const auditError = ref('')
const auditFilters = reactive({ action: '', targetType: '', userId: '', from: '', to: '' })

let auditRequest = 0
const appliedAudit = ref({})
async function loadAudit() {
  const requestId = ++auditRequest
  auditError.value = ''
  try {
    const data = await api.auditLogs.list({
      page: auditPage.value,
      size: auditSize.value,
      ...appliedAudit.value
    })
    if (requestId !== auditRequest) return
    auditTotal.value = data.total
    auditLogs.value = data.list || []
  } catch (e) {
    if (requestId !== auditRequest) return
    auditError.value = e.message
    auditLogs.value = []
    auditTotal.value = 0
  }
}

function searchAudit() {
  appliedAudit.value = { ...auditFilters }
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

// ---------- 列表筛选与分页 ----------
const keyword = ref('')
const filter = ref('')
const size = ref(8)
const page = ref(1)
const loading = ref(false)
const hints = {
  org: '搜索姓名、账号、部门或角色',
  rules: '搜索规则、触发条件或依据',
  routes: '搜索路由名称或审批节点',
  configs: '搜索配置项或说明'
}
const loadError = computed(
  () =>
    ({
      org: orgError.value,
      rules: ruleError.value,
      routes: routeError.value,
      configs: configError.value,
      audit: auditError.value
    })[active.value]
)
const filtered = computed(() => {
  const query = keyword.value.trim().toLowerCase()
  const matches = (...values) =>
    !query ||
    values.some((text) =>
      String(text ?? '')
        .toLowerCase()
        .includes(query)
    )
  switch (active.value) {
    case 'org':
      return users.value.filter(
        (u) =>
          (!filter.value || u.status === filter.value) &&
          matches(u.realName, u.username, u.deptName, u.post, u.roleNames)
      )
    case 'rules':
      return rules.value.filter(
        (r) =>
          (!filter.value || r.riskLevel === filter.value) &&
          matches(
            r.ruleName,
            r.triggerExpr,
            r.legalBasis,
            topicName(r.basisTopic),
            labelOf(CLAUSE_TYPES, r.clauseType)
          )
      )
    case 'routes':
      return routes.value.filter((r) => matches(r.name, ...(r.nodes || []).map((n) => n.nodeName)))
    case 'configs':
      return configs.value.filter((c) => matches(c.configKey, c.description))
    default:
      return []
  }
})
const rows = computed(() =>
  active.value === 'audit'
    ? auditLogs.value
    : filtered.value.slice((page.value - 1) * size.value, page.value * size.value)
)
function resetFilters() {
  keyword.value = ''
  filter.value = ''
  page.value = 1
}
function setSize(value) {
  size.value = value
  page.value = 1
}
watch([keyword, filter], () => {
  page.value = 1
})
watch(
  () => filtered.value.length,
  (count) => {
    page.value = Math.min(page.value, Math.max(1, Math.ceil(count / size.value)))
  }
)
let tabRequest = 0
async function loadTab(key) {
  const requestId = ++tabRequest
  const action = {
    org: loadOrg,
    rules: loadRules,
    routes: loadRoutes,
    configs: loadConfigs,
    audit: loadAudit
  }[key]
  if (!action) return
  loading.value = true
  try {
    await action()
  } finally {
    if (requestId === tabRequest) loading.value = false
  }
}
watch(active, (key) => {
  resetFilters()
  loadTab(key)
})

onMounted(() => {
  if (tabs.value.length) {
    active.value = tabs.value[0].key
  }
})
</script>

<style scoped>
.admin-body {
  padding: var(--gap) var(--gap) 0;
}
.admin-table td {
  padding: 6px 11px;
  white-space: normal;
  overflow-wrap: anywhere;
}
.admin-table td:last-child:not(.audit-ip) {
  width: 1%;
}
.admin-table .audit-ip {
  min-width: 120px;
}
.admin-table td:last-child .inline {
  flex-wrap: nowrap;
}
.admin-table .link-btn {
  white-space: nowrap;
  color: #284d70;
}
.admin-table strong,
.setting strong {
  font-weight: 550;
}
.admin-body small {
  display: block;
  font-size: 11.5px;
  color: var(--text-muted);
  margin-top: 2px;
}
.identity {
  display: flex;
  align-items: center;
  gap: 10px;
}
.initial {
  display: grid;
  place-items: center;
  flex: none;
  width: 30px;
  height: 30px;
  border-radius: 50%;
  background: var(--fill);
  font-size: 13px;
}
.rules-table td:first-child {
  width: 19%;
}
.rules-table td:nth-child(2) {
  width: 26%;
}
.rules-table code {
  font-size: 12px;
}
.route-step {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: 6px;
}
.route-step .muted {
  font-size: 12px;
}
.route-step + .route-step {
  margin-top: 6px;
}
.setting {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(120px, 28%) 62px;
  align-items: center;
  gap: var(--gap);
  padding: 14px 10px;
  border-bottom: 1px solid var(--line);
  overflow-wrap: anywhere;
}
.setting:first-child {
  padding-top: 0;
}
.audit-filters {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
  padding: var(--gap) var(--gap) 0;
}
.audit-filters :is(.select, .input) {
  width: 130px;
}
.audit-filters > input[type='number'] {
  width: 100px;
}
.date-range {
  gap: 7px;
}
.rule-fields {
  border: 0;
  margin: 0;
  min-width: 0;
  padding: 0;
}
.rule-fields:disabled :is(input, select, textarea) {
  opacity: 1;
  background: var(--fill);
  color: var(--text);
}
.rule-fields .muted {
  font-size: 12px;
  overflow-wrap: anywhere;
}
.node-row {
  display: grid;
  grid-template-columns: 64px minmax(0, 1fr) 140px 100px 60px;
  gap: 8px;
  padding-bottom: 6px;
}
.node-row :is(.input, .select) {
  min-width: 0;
  width: 100%;
}
.role-list {
  background: var(--fill);
  padding: 10px;
  border-radius: 6px;
}
.role-list input {
  accent-color: var(--ink);
}
.samples-table td {
  overflow-wrap: anywhere;
}
@media (max-width: 840px) {
  .admin-workspace .search-field {
    flex: 1;
    width: auto;
  }
  .admin-workspace .switcher {
    flex-wrap: wrap;
  }
  .admin-workspace .switcher button {
    flex: 1;
    justify-content: center;
  }
}
.tab-short {
  display: none;
}
@media (max-width: 500px) {
  .admin-workspace .switcher:not(:has(button:only-child)) {
    width: 100%;
  }
  .admin-workspace .switcher button:not(:only-child) {
    padding: 5px;
  }
  .switcher button:not(:only-child) .tab-name {
    display: none;
  }
  .switcher button:not(:only-child) .tab-short {
    display: inline;
  }
}
@media (max-width: 740px) {
  .admin-table tr:hover td {
    background: transparent;
  }
  .admin-table thead {
    position: absolute;
    width: 1px;
    height: 1px;
    overflow: hidden;
    clip-path: inset(50%);
  }
  .admin-table,
  .admin-table tbody {
    display: block;
  }
  .admin-table tr {
    display: grid;
    gap: 6px;
    padding: 14px 0;
    border-bottom: 1px solid var(--line);
  }
  .admin-table tr:first-child {
    padding-top: 0;
  }
  .admin-table tr td:nth-child(n) {
    display: grid;
    grid-template-columns: 76px minmax(0, 1fr);
    width: 100%;
    height: auto;
    border: none;
    gap: 2px;
    padding: 0;
    justify-items: start;
    align-items: center;
  }
  .admin-table td::before {
    content: attr(data-label);
    font-size: 12px;
    color: var(--text-muted);
  }
  .admin-table td > small {
    grid-column: 2;
  }
  .setting {
    grid-template-columns: minmax(0, 1fr) auto;
    gap: 8px;
    padding-inline: 0;
  }
  .setting label {
    grid-column: 1/-1;
  }
  .audit-filters > :is(.input, .select) {
    flex: 1;
    min-width: 105px;
  }
  .date-range {
    flex-wrap: nowrap;
    width: 100%;
  }
  .date-range .input {
    flex: 1;
    min-width: 0;
    padding-inline: 4px;
  }
  .node-row {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    background: var(--fill);
    padding: 8px;
    border-radius: 6px;
  }
  .node-row button {
    grid-column: 2;
  }
}
</style>
