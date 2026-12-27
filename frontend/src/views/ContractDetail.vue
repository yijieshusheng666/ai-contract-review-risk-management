<template>
  <div>
    <div v-if="loadError" class="error-box">{{ loadError }}</div>
    <div v-if="loading" class="empty">加载中…</div>

    <template v-else-if="detail">
      <Teleport to="#page-heading">
        <div class="inline muted"><router-link to="/contracts">合同列表</router-link> / {{ contract.contractNo }}</div>
        <div class="inline">
          <h1 class="topbar-title cut" :title="contract.title">{{ contract.title }}</h1>
          <span class="pill status">{{ labelOf(CONTRACT_STATUS,contract.status) }}</span>
          <span class="pill" :class="contract.riskLevel">{{ riskText(contract.riskLevel) }}</span>
        </div>
      </Teleport>
      <Teleport to="#page-actions">
        <button v-if="review?.status==='SUCCESS'" class="btn" @click="downloadReport"><span class="icon" v-html="ICONS.download"></span>导出审查报告</button>
        <button v-if="desk && mayPass" class="btn btn-primary" :disabled="busy || detail.pendingRiskCount>0 || (needsDirector && !riskAcceptNote.trim())"
          @click="reviewPass"><span class="icon" v-html="ICONS.check"></span>提交审批</button>
        <button v-else-if="review?.status==='SUCCESS' && !desk" class="btn btn-primary" @click="desk=true">审查视图</button>
        <button v-else-if="desk" class="btn btn-primary" @click="showDetails">{{ contract.status==='APPROVING' ? '审批流转' : '业务办理' }}</button>
      </Teleport>
      <ReviewDesk v-if="desk && review?.status==='SUCCESS'" :detail="detail" :review="review" :attachments="attachments"
        :can-review="can('RISK_REVIEW')" :upload="canUploadAttachment" :busy="busy" @decide="openRiskModal"
        @details="showDetails" @uploaded="loadAttachments">
        <div v-if="can('REVIEW_PASS') && needsDirector" class="notice-box">
          高风险项需修改正文并重新预审，或由法务主管填写风险接受说明。采纳建议不会直接改写正文。
          <textarea v-if="mayPass" class="textarea" v-model.trim="riskAcceptNote" aria-label="风险接受说明" placeholder="请填写风险接受说明"></textarea>
        </div>
        <button v-if="can('LEGAL_EDIT')" class="btn" @click="desk=false;tab='basic';startLegalEdit()">编辑合同正文</button>
      </ReviewDesk>
      <template v-else>
      <!-- 头部信息 -->
      <div class="panel">
        <div class="panel-head">
          <span class="panel-title">{{ contract.title }}</span>
          <div class="row">
            <span class="tag">{{ labelOf(CONTRACT_STATUS, contract.status) }}</span>
            <span class="tag" :class="{ 'tag-danger': contract.riskLevel === 'HIGH' }">
              {{ labelOf(RISK_LEVELS, contract.riskLevel) }}风险
            </span>
            <span v-if="contract.performanceAbnormal === 1" class="tag tag-strong">履约异常</span>
            <button class="btn btn-sm" @click="load">刷新</button>
            <router-link class="btn btn-sm" to="/contracts">返回列表</router-link>
          </div>
        </div>
        <div class="panel-body">
          <div class="desc">
            <div class="desc-item">
              <span class="desc-label">合同编号</span>
              <span class="desc-value">{{ contract.contractNo }}</span>
            </div>
            <div class="desc-item">
              <span class="desc-label">合同类型</span>
              <span class="desc-value">{{ labelOf(CONTRACT_TYPES, contract.type) }}</span>
            </div>
            <div class="desc-item">
              <span class="desc-label">合同金额</span>
              <span class="desc-value">{{ formatAmount(contract.amount) }} 元</span>
            </div>
            <div class="desc-item">
              <span class="desc-label">相对方</span>
              <span class="desc-value">{{ detail.partyName || '-' }}</span>
            </div>
            <div class="desc-item">
              <span class="desc-label">相对方联系人</span>
              <span class="desc-value">{{ detail.partyContact || '-' }}</span>
            </div>
            <div class="desc-item">
              <span class="desc-label">经办人</span>
              <span class="desc-value">{{ detail.ownerName || '-' }}</span>
            </div>
            <div class="desc-item">
              <span class="desc-label">所属部门</span>
              <span class="desc-value">{{ detail.deptName || '-' }}</span>
            </div>
            <div class="desc-item">
              <span class="desc-label">当前版本</span>
              <span class="desc-value">v{{ contract.currentVersion }}</span>
            </div>
            <div class="desc-item">
              <span class="desc-label">履行起始日</span>
              <span class="desc-value">{{ contract.startDate || '-' }}</span>
            </div>
            <div class="desc-item">
              <span class="desc-label">履行终止日</span>
              <span class="desc-value">{{ contract.expireDate || '-' }}</span>
            </div>
            <div class="desc-item">
              <span class="desc-label">签署日期</span>
              <span class="desc-value">{{ contract.signDate || '-' }}</span>
            </div>
            <div class="desc-item">
              <span class="desc-label">生效日</span>
              <span class="desc-value">{{ contract.effectiveDate || '-' }}</span>
            </div>
            <div class="desc-item">
              <span class="desc-label">最新审查状态</span>
              <span class="desc-value">{{ labelOf(REVIEW_STATUS, detail.latestReviewStatus) }}</span>
            </div>
            <div class="desc-item">
              <span class="desc-label">待复核风险项</span>
              <span class="desc-value">{{ detail.pendingRiskCount }}</span>
            </div>
            <div class="desc-item">
              <span class="desc-label">审批状态</span>
              <span class="desc-value">{{ labelOf(APPROVAL_STATUS, detail.approvalStatus) }}</span>
            </div>
            <div class="desc-item">
              <span class="desc-label">创建时间</span>
              <span class="desc-value">{{ contract.createdAt }}</span>
            </div>
          </div>
          <div v-if="contract.riskAcceptNote" class="notice-box" style="margin-top: 10px">
            带风险通过说明：{{ contract.riskAcceptNote }}
          </div>
          <div v-if="contract.status === 'AI_REVIEWING'" class="notice-box" style="margin-top: 10px">
            {{ detail.latestReviewStatus === 'FAILED' ? '预审未完成，请重新触发预审。' : '正在预审，完成后自动更新结果。' }}
          </div>
        </div>
      </div>

      <div class="tabs">
        <button class="tab" :class="{ active: tab === 'basic' }" @click="tab = 'basic'">
          基本信息与版本
        </button>
        <button class="tab" :class="{ active: tab === 'review' }" @click="tab = 'review'">
          AI 审查与风险项复核
        </button>
        <button class="tab" :class="{ active: tab === 'baseline' }" @click="openBaseline">
          示范文本比对
        </button>
        <button class="tab" :class="{ active: tab === 'approval' }" @click="tab = 'approval'">
          审批流转
        </button>
        <button class="tab" :class="{ active: tab === 'seal' }" @click="tab = 'seal'">
          用印签署
        </button>
        <button class="tab" :class="{ active: tab === 'performance' }" @click="tab = 'performance'">
          履约节点
        </button>
        <button class="tab" :class="{ active: tab === 'change' }" @click="tab = 'change'">
          变更与终止
        </button>
        <button class="tab" :class="{ active: tab === 'archive' }" @click="tab = 'archive'">归档</button>
      </div>

      <!-- 基本信息与版本 -->
      <div v-if="tab === 'basic'">
        <div v-if="submitIssues.length" class="error-box">
          <div>要素校验未通过，请修正后重新提交预审：</div>
          <ul class="issue-list">
            <li v-for="(issue, index) in submitIssues" :key="index">
              {{ issue.field }}：{{ issue.message }}
            </li>
          </ul>
        </div>

        <div v-if="editing">
          <ContractForm
            mode="edit"
            :contract-id="contract.id"
            :initial="detail"
            :issues="submitIssues"
            @saved="onDraftSaved"
            @cancel="editing = false"
          />
        </div>

        <template v-else>
          <div class="panel">
            <div class="panel-head">
              <span class="panel-title">合同正文（v{{ contract.currentVersion }}）</span>
              <div class="row">
                <button v-if="can('EDIT')" class="btn btn-sm" @click="editing = true">编辑草稿</button>
                <button v-if="can('LEGAL_EDIT') && !legalEditing" class="btn btn-sm" @click="startLegalEdit">
                  编辑条款正文
                </button>
                <button v-if="can('SUBMIT')" class="btn btn-primary btn-sm" :disabled="busy" @click="submitForReview">
                  提交预审
                </button>
                <button v-if="can('RETRY_REVIEW')" class="btn btn-sm" :disabled="busy" @click="startReview">
                  触发预审
                </button>
              </div>
            </div>
            <div class="panel-body">
              <div v-if="legalEditing">
                <div class="notice-box">
                  法务编辑条款正文将生成新版本并重新触发机器预审，形成“改—审—改”的收敛循环。
                </div>
                <textarea v-model="legalContent" class="textarea" style="min-height: 360px"></textarea>
                <div class="row-end" style="margin-top: 8px">
                  <button class="btn" @click="legalEditing = false">取消</button>
                  <button class="btn btn-primary" :disabled="busy" @click="submitLegalEdit">保存并重新预审</button>
                </div>
              </div>
              <div v-else class="doc-view">{{ detail.content }}</div>
            </div>
          </div>

          <div class="panel">
            <div class="panel-head">
              <span class="panel-title">合同要素</span>
              <span class="muted">模板占位符：{{ placeholderText }}</span>
            </div>
            <div class="panel-body">
              <div class="desc">
                <div v-for="key in extraKeys" :key="key" class="desc-item">
                  <span class="desc-label">{{ key }}</span>
                  <span class="desc-value">{{ (detail.elements.extra || {})[key] || '-' }}</span>
                </div>
              </div>
              <div v-if="!extraKeys.length" class="muted">无自由文本要素</div>

              <div class="form-label" style="margin-top: 12px">付款计划</div>
              <div v-if="!paymentPlan.length" class="muted">未登记</div>
              <table v-else class="table">
                <thead>
                  <tr>
                    <th class="num">比例（%）</th>
                    <th>约定日期</th>
                    <th>付款条件</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="(item, index) in paymentPlan" :key="index">
                    <td class="num">{{ item.ratio }}</td>
                    <td class="nowrap">{{ item.dueDate }}</td>
                    <td>{{ item.condition || '-' }}</td>
                  </tr>
                </tbody>
              </table>

              <div class="form-label" style="margin-top: 12px">交付计划</div>
              <div v-if="!deliveryPlan.length" class="muted">未登记</div>
              <table v-else class="table">
                <thead>
                  <tr>
                    <th>交付批次</th>
                    <th>约定日期</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="(item, index) in deliveryPlan" :key="index">
                    <td>{{ item.batch || '-' }}</td>
                    <td class="nowrap">{{ item.dueDate }}</td>
                  </tr>
                </tbody>
              </table>

              <div class="form-label" style="margin-top: 12px">验收计划</div>
              <div v-if="!acceptancePlan.length" class="muted">未登记</div>
              <table v-else class="table">
                <thead>
                  <tr>
                    <th>验收标准</th>
                    <th>约定日期</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="(item, index) in acceptancePlan" :key="index">
                    <td>{{ item.standard || '-' }}</td>
                    <td class="nowrap">{{ item.dueDate }}</td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>

          <div class="panel">
            <div class="panel-head">
              <span class="panel-title">版本记录</span>
              <span class="muted">提交预审时冻结当前版本，后续修改形成新版本</span>
            </div>
            <div class="panel-body tight">
              <table class="table">
                <thead>
                  <tr>
                    <th class="num">版本号</th>
                    <th>是否冻结</th>
                    <th>创建人</th>
                    <th>创建时间</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="item in detail.versions" :key="item.id">
                    <td class="num">v{{ item.versionNo }}</td>
                    <td class="nowrap">{{ item.frozen === 1 ? '已冻结' : '未冻结' }}</td>
                    <td class="nowrap">{{ item.createdByName }}</td>
                    <td class="nowrap">{{ item.createdAt }}</td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>

          <div class="panel">
            <div class="panel-body">
              <AttachmentPanel
                :contract-id="contract.id"
                :list="attachments"
                :can-upload="canUploadAttachment"
                @uploaded="loadAttachments"
              />
            </div>
          </div>
        </template>
      </div>

      <!-- AI 审查与风险项复核 -->
      <div v-if="tab === 'review'">
        <div v-if="!canReadReview" class="empty">当前账号无审查结果查看权限</div>
        <template v-else-if="review">
          <div class="panel">
            <div class="panel-head">
              <span class="panel-title">审查任务</span>
              <div class="row">
                <button v-if="can('RETRY_REVIEW')" class="btn btn-sm" :disabled="busy" @click="startReview">
                  触发预审
                </button>
                <button v-if="review.status === 'SUCCESS'" class="btn btn-sm" @click="downloadReport">下载审查报告</button>
              </div>
            </div>
            <div class="panel-body">
              <div v-if="review.semanticNotice" class="notice-box">{{ review.semanticNotice }}</div>
              <div v-if="review.errorMsg" class="error-box">预审失败原因：{{ review.errorMsg }}</div>
              <div class="desc">
                <div class="desc-item">
                  <span class="desc-label">任务状态</span>
                  <span class="desc-value">{{ labelOf(REVIEW_STATUS, review.status) }}</span>
                </div>
                <div class="desc-item">
                  <span class="desc-label">审查版本</span>
                  <span class="desc-value">v{{ review.versionNo }}</span>
                </div>
                <div class="desc-item">
                  <span class="desc-label">条款数</span>
                  <span class="desc-value">{{ review.clauseCount }}</span>
                </div>
                <div class="desc-item">
                  <span class="desc-label">语义分析</span>
                  <span class="desc-value">{{ review.semanticAvailable ? '已启用' : '不可用（降级为规则审查）' }}</span>
                </div>
                <div class="desc-item">
                  <span class="desc-label">模型</span>
                  <span class="desc-value">{{ review.modelName || '-' }}</span>
                </div>
                <div class="desc-item">
                  <span class="desc-label">重试次数</span>
                  <span class="desc-value">{{ review.retryCount }}</span>
                </div>
                <div class="desc-item">
                  <span class="desc-label">开始时间</span>
                  <span class="desc-value">{{ review.startedAt || '-' }}</span>
                </div>
                <div class="desc-item">
                  <span class="desc-label">完成时间</span>
                  <span class="desc-value">{{ review.finishedAt || '-' }}</span>
                </div>
                <div class="desc-item">
                  <span class="desc-label">未完成语义条款</span>
                  <span class="desc-value">{{ review.semanticIncompleteCount }}</span>
                </div>
              </div>
              <div class="stat-row" style="margin-top: 12px; margin-bottom: 0">
                <div class="stat-card">
                  <div class="stat-label">风险项 / 已复核</div>
                  <div class="stat-value">{{ review.stats.total }} / {{ review.stats.reviewed }}</div>
                </div>
                <div class="stat-card">
                  <div class="stat-label">采纳 / 修改 / 驳回</div>
                  <div class="stat-value">
                    {{ review.stats.accepted }} / {{ review.stats.modified }} / {{ review.stats.rejected }}
                  </div>
                </div>
                <div class="stat-card">
                  <div class="stat-label">采纳率</div>
                  <div class="stat-value">{{ adoptionRate }}%</div>
                </div>
              </div>
            </div>
          </div>

          <div class="panel">
            <div class="panel-head">
              <span class="panel-title">风险项（{{ review.riskItems.length }}）</span>
              <span class="muted">按风险等级排序；驳回必须填写理由</span>
            </div>
            <div class="panel-body">
              <div v-if="!review.riskItems.length" class="empty">本次审查未识别到风险项</div>
              <div v-for="item in review.riskItems" :key="item.id" class="panel" style="margin-bottom: 10px">
                <div class="panel-head">
                  <span class="panel-title">{{ item.clauseNo }} · 规则：{{ item.ruleName || '-' }}</span>
                  <div class="row">
                    <span class="tag" :class="{ 'tag-danger': item.riskLevel === 'HIGH' }">
                      {{ labelOf(RISK_LEVELS, item.riskLevel) }}风险
                    </span>
                    <span class="tag" :class="{ 'tag-strong': !!item.reviewResult }">
                      {{ item.reviewResult ? labelOf(REVIEW_RESULTS, item.reviewResult) : '未复核' }}
                    </span>
                  </div>
                </div>
                <div class="panel-body">
                  <div class="form-label">条款原文</div>
                  <div class="clause-text">{{ item.clauseText }}</div>
                  <div class="form-label">判断依据</div>
                  <div>{{ item.riskDesc }}</div>
                  <div v-if="item.legalBasis" class="form-label" style="margin-top: 6px">法律依据</div>
                  <div v-if="item.legalBasis">
                    {{ item.legalBasis }}
                    <a
                      v-if="item.basisUrl"
                      :href="item.basisUrl"
                      target="_blank"
                      rel="noopener"
                      style="margin-left: 6px"
                    >核对原文</a>
                  </div>
                  <div class="form-label" style="margin-top: 6px">修改建议</div>
                  <div>{{ item.suggestion }}</div>
                  <template v-if="item.reviewResult">
                    <div class="form-label" style="margin-top: 6px">复核记录</div>
                    <div>
                      {{ labelOf(REVIEW_RESULTS, item.reviewResult) }} · {{ item.reviewerName || '-' }} ·
                      {{ item.reviewedAt || '-' }}
                    </div>
                    <div v-if="item.modifiedText" class="form-label" style="margin-top: 6px">修改后的条款文本</div>
                    <div v-if="item.modifiedText" class="clause-text">{{ item.modifiedText }}</div>
                    <div v-if="item.rejectReason" class="form-label" style="margin-top: 6px">驳回理由</div>
                    <div v-if="item.rejectReason">{{ item.rejectReason }}</div>
                  </template>
                  <div v-if="can('RISK_REVIEW') && !item.reviewResult" class="row" style="margin-top: 10px">
                    <button class="btn btn-sm" :disabled="busy" @click="openRiskModal(item, 'ACCEPTED')">
                      采纳
                    </button>
                    <button class="btn btn-sm" :disabled="busy" @click="openRiskModal(item, 'MODIFIED')">
                      修改
                    </button>
                    <button class="btn btn-sm" :disabled="busy" @click="openRiskModal(item, 'REJECTED')">
                      驳回
                    </button>
                  </div>
                </div>
              </div>

              <div v-if="can('REVIEW_PASS') && needsDirector" class="notice-box">
                该版本存在高风险或已转人工审查。复核意见不会修改正文，请编辑正文重新预审，或由法务主管填写风险接受说明后通过。
              </div>
              <div v-if="can('REVIEW_PASS') && (!needsDirector || session.user.roles.includes('LEGAL_DIRECTOR'))" class="row-end" style="margin-top: 12px">
                <input
                  v-if="needsDirector"
                  v-model="riskAcceptNote"
                  class="input"
                  style="max-width: 360px"
                  placeholder="存在未消除的高风险项，请填写风险接受说明"
                />
                <button class="btn btn-primary" :disabled="busy || detail.pendingRiskCount > 0 || (needsDirector && !riskAcceptNote.trim())" @click="reviewPass">复核通过</button>
              </div>
            </div>
          </div>

          <div class="panel">
            <div class="panel-head">
              <span class="panel-title">条款切分结果（{{ review.clauses.length }}）</span>
              <span class="muted">按条款编号与语义边界切分，保留原文位置用于结果回显</span>
            </div>
            <div class="panel-body tight">
              <div class="table-wrap" style="max-height: 320px; overflow: auto">
                <table class="table">
                  <thead>
                    <tr>
                      <th class="num">序号</th>
                      <th>条款编号</th>
                      <th>条款类型</th>
                      <th>语义分析</th>
                      <th>条款原文</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr v-for="clause in review.clauses" :key="clause.seq">
                      <td class="num">{{ clause.seq }}</td>
                      <td class="nowrap">{{ clause.clauseNo }}</td>
                      <td class="nowrap">{{ labelOf(CLAUSE_TYPES, clause.clauseType) }}</td>
                      <td class="nowrap">{{ labelOf(SEMANTIC_STATUS, clause.semanticStatus) }}</td>
                      <td>{{ clause.clauseText }}</td>
                    </tr>
                  </tbody>
                </table>
              </div>
            </div>
          </div>

          <div class="panel">
            <div class="panel-head">
              <span class="panel-title">要素抽取结果（{{ review.elements.length }}）</span>
            </div>
            <div class="panel-body tight">
              <div v-if="!review.elements.length" class="empty">未抽取到结构化要素</div>
              <div v-else class="table-wrap" style="max-height: 280px; overflow: auto">
                <table class="table">
                  <thead>
                    <tr>
                      <th>条款编号</th>
                      <th>要素类型</th>
                      <th>要素值</th>
                      <th>来源</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr v-for="(element, index) in review.elements" :key="index">
                      <td class="nowrap">{{ element.clauseNo }}</td>
                      <td class="nowrap">{{ labelOf(ELEMENT_TYPES, element.elementType) }}</td>
                      <td>{{ element.elementValue }}</td>
                      <td class="nowrap">{{ labelOf(ELEMENT_SOURCES, element.source) }}</td>
                    </tr>
                  </tbody>
                </table>
              </div>
            </div>
          </div>
        </template>
        <div v-else class="empty">该合同暂无审查记录</div>
      </div>

      <!-- 示范文本比对 -->
      <div v-if="tab === 'baseline'">
        <div class="panel">
          <div class="panel-head">
            <span class="panel-title">示范文本比对</span>
            <div class="row">
              <button v-if="hasPerm('review:trigger')" class="btn btn-primary" :disabled="baselineBusy" @click="runBaseline">
                重新比对
              </button>
            </div>
          </div>
          <div class="panel-body">
            <div v-if="baselineError" class="error-box">{{ baselineError }}</div>
            <div v-else-if="baselineLoading" class="empty">加载中…</div>
            <div v-else-if="!baseline">
              <div class="empty">尚未执行比对，点击「重新比对」按当前版本生成结果</div>
            </div>
            <template v-else>
              <div class="desc">
                <div class="desc-item">
                  <span class="desc-label">比对基准</span>
                  <span class="desc-value">{{ baseline.baselineName || '未匹配到示范文本' }}</span>
                </div>
                <div class="desc-item">
                  <span class="desc-label">GF 编号</span>
                  <span class="desc-value">{{ baseline.gfNo || '-' }}</span>
                </div>
                <div class="desc-item">
                  <span class="desc-label">效力状态</span>
                  <span class="desc-value">{{ baseline.baselineValidityLabel || '-' }}</span>
                </div>
                <div class="desc-item">
                  <span class="desc-label">比对版本</span>
                  <span class="desc-value">v{{ baseline.versionNo }}</span>
                </div>
                <div class="desc-item">
                  <span class="desc-label">差异统计</span>
                  <span class="desc-value">
                    合计 {{ baseline.total }} 项（高 {{ baseline.highCount }}、中
                    {{ baseline.mediumCount }}、低 {{ baseline.lowCount }}）
                  </span>
                </div>
                <div v-if="baseline.obtainDept" class="desc-item">
                  <span class="desc-label">行业文本获取</span>
                  <span class="desc-value">{{ baseline.obtainDept }}</span>
                </div>
              </div>
              <div class="row" style="margin-top: 10px">
                <a
                  v-if="baseline.baselineUrl"
                  :href="baseline.baselineUrl"
                  target="_blank"
                  rel="noopener"
                  class="btn btn-sm"
                >打开示范文本原文</a>
              </div>
              <div v-if="baseline.baselineRemark" class="muted" style="margin-top: 8px">
                {{ baseline.baselineRemark }}
              </div>
              <div v-if="baseline.legalBasisNote" class="notice-box" style="margin-top: 10px">
                {{ baseline.legalBasisNote }}
              </div>
              <div v-if="baseline.riskNotice" class="notice-box" style="margin-top: 8px">
                官方风险提示：{{ baseline.riskNotice }}
              </div>
              <div v-if="baseline.keyClauses && baseline.keyClauses.length" class="muted" style="margin-top: 8px">
                重点条款：{{ baseline.keyClauses.join('、') }}
              </div>
            </template>
          </div>
          <div v-if="baseline && baseline.items.length" class="panel-body tight">
            <div class="table-wrap">
              <table class="table">
                <thead>
                  <tr>
                    <th class="nowrap">差异类型</th>
                    <th class="nowrap">规则类型</th>
                    <th class="nowrap">条款位置</th>
                    <th class="nowrap">风险等级</th>
                    <th>差异说明</th>
                    <th>修改建议</th>
                    <th>法律依据</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="item in baseline.items" :key="item.id">
                    <td class="nowrap">
                      <span class="tag" :class="{ 'tag-strong': item.diffType === 'UNEQUAL' }">
                        {{ item.diffTypeLabel }}
                      </span>
                    </td>
                    <td class="nowrap">{{ item.ruleTypeLabel }}</td>
                    <td class="nowrap">{{ item.clauseNo }}</td>
                    <td class="nowrap">{{ labelOf(RISK_LEVELS, item.riskLevel) }}</td>
                    <td>
                      <div>{{ item.diffDesc }}</div>
                      <div v-if="item.clauseText" class="muted">{{ item.clauseText }}</div>
                    </td>
                    <td>{{ item.suggestion }}</td>
                    <td>
                      <div>{{ item.legalBasis || '-' }}</div>
                      <a v-if="item.sourceUrl" :href="item.sourceUrl" target="_blank" rel="noopener">核对原文</a>
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>
          <div v-else-if="baseline" class="panel-body">
            <div class="empty">与示范文本比对未发现差异</div>
          </div>
        </div>
      </div>

      <!-- 审批流转 -->
      <div v-if="tab === 'approval'">
        <div v-if="!approval" class="empty">该合同暂无审批实例</div>
        <template v-else>
          <div class="panel">
            <div class="panel-head">
              <span class="panel-title">审批记录</span>
              <select v-if="approvalHistory.length > 1" v-model.number="round" class="select select-sm" aria-label="审批轮次">
                <option v-for="(item, i) in approvalHistory" :key="item.instanceId" :value="i">
                  第 {{ approvalHistory.length - i }} 轮 · {{ labelOf(APPROVAL_STATUS, item.status) }}{{ i === 0 ? '（最新）' : '' }}
                </option>
              </select>
              <div v-if="round === 0 && can('APPROVE') && myNodeId" class="row">
                <button class="btn btn-sm" :disabled="busy" @click="openDecision('APPROVE')">审批通过</button>
                <button class="btn btn-sm" :disabled="busy" @click="openDecision('REJECT')">审批驳回</button>
                <button class="btn btn-sm" :disabled="busy || !myNodeId" @click="openFlow('TRANSFER')">转办</button>
                <button class="btn btn-sm" :disabled="busy || !myNodeId" @click="openFlow('DELEGATE')">委托</button>
                <button class="btn btn-sm" :disabled="busy" @click="openFlow('ADD_SIGN')">加签</button>
              </div>
            </div>
            <div class="panel-body">
              <div class="desc">
                <div class="desc-item">
                  <span class="desc-label">审批状态</span>
                  <span class="desc-value">{{ labelOf(APPROVAL_STATUS, approval.status) }}</span>
                </div>
                <div class="desc-item">
                  <span class="desc-label">匹配路由</span>
                  <span class="desc-value">{{ approval.routeName || '-' }}</span>
                </div>
                <div class="desc-item">
                  <span class="desc-label">开始时间</span>
                  <span class="desc-value">{{ approval.startedAt || '-' }}</span>
                </div>
                <div class="desc-item">
                  <span class="desc-label">结束时间</span>
                  <span class="desc-value">{{ approval.finishedAt || '-' }}</span>
                </div>
              </div>
              <div v-if="round === 0 && can('APPROVE') && !myNodeId" class="notice-box" style="margin-top: 10px">
                当前没有流转到您的审批节点。
              </div>
            </div>
          </div>

          <div class="panel">
            <div class="panel-head">
              <span class="panel-title">审批节点（{{ approval.nodes.length }}）</span>
              <span class="muted">每条意见绑定审批人与时间</span>
            </div>
            <div class="panel-body tight">
              <div class="table-wrap">
                <table class="table">
                  <thead>
                    <tr>
                      <th class="num">顺序</th>
                      <th>节点名称</th>
                      <th>节点类型</th>
                      <th>模式</th>
                      <th>审批人</th>
                      <th>状态</th>
                      <th>动作</th>
                      <th>审批意见</th>
                      <th>处理时间</th>
                      <th>委托有效期</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr v-for="node in approval.nodes" :key="node.id">
                      <td class="num">{{ node.seq }}</td>
                      <td class="nowrap">{{ node.nodeName }}</td>
                      <td class="nowrap">{{ labelOf(APPROVAL_NODE_TYPES, node.nodeType) }}</td>
                      <td class="nowrap">{{ labelOf(APPROVAL_MODES, node.mode) }}</td>
                      <td class="nowrap">
                        {{ node.approverName }}
                        <span v-if="node.escalated === 1" class="tag">已升级</span>
                      </td>
                      <td class="nowrap">
                        <span class="tag" :class="{ 'tag-strong': node.status === 'PENDING' }">
                          {{ labelOf(APPROVAL_NODE_STATUS, node.status) }}
                        </span>
                      </td>
                      <td class="nowrap">{{ node.action || '-' }}</td>
                      <td>{{ node.comment || '-' }}</td>
                      <td class="nowrap">{{ node.actedAt || '-' }}</td>
                      <td class="nowrap">{{ node.delegateUntil || '-' }}</td>
                    </tr>
                  </tbody>
                </table>
              </div>
            </div>
          </div>
        </template>
      </div>

      <!-- 用印签署 -->
      <div v-if="tab === 'seal'">
        <div class="panel">
          <div class="panel-head">
            <span class="panel-title">用印与签署信息</span>
            <div class="row">
              <button v-if="can('SEAL')" class="btn btn-sm" @click="openSeal">用印登记</button>
              <button v-if="can('SIGN')" class="btn btn-sm" @click="openSign">签署登记</button>
            </div>
          </div>
          <div class="panel-body">
            <div class="desc">
              <div class="desc-item">
                <span class="desc-label">印章类型</span>
                <span class="desc-value">{{ contract.sealType || '-' }}</span>
              </div>
              <div class="desc-item">
                <span class="desc-label">用印份数</span>
                <span class="desc-value">{{ contract.sealCount === null || contract.sealCount === undefined ? '-' : contract.sealCount }}</span>
              </div>
              <div class="desc-item">
                <span class="desc-label">用印时间</span>
                <span class="desc-value">{{ contract.sealTime || '-' }}</span>
              </div>
              <div class="desc-item">
                <span class="desc-label">纸质件去向</span>
                <span class="desc-value">{{ contract.sealPaperLocation || '-' }}</span>
              </div>
              <div class="desc-item">
                <span class="desc-label">签署日期</span>
                <span class="desc-value">{{ contract.signDate || '-' }}</span>
              </div>
              <div class="desc-item">
                <span class="desc-label">生效日</span>
                <span class="desc-value">{{ contract.effectiveDate || '-' }}</span>
              </div>
            </div>
            <div class="notice-box" style="margin-top: 10px">
              用印登记与签署回写均完成后合同生效，系统自动生成履约节点计划。签署完成件可在下方附件中上传并关联。
            </div>
            <AttachmentPanel
              :contract-id="contract.id"
              :list="attachments"
              :can-upload="canUploadAttachment"
              @uploaded="loadAttachments"
            />
          </div>
        </div>
      </div>

      <!-- 履约节点 -->
      <div v-if="tab === 'performance'">
        <div class="panel">
          <div class="panel-head">
            <span class="panel-title">履约节点（{{ nodes.length }}）</span>
            <div class="row">
              <button v-if="can('PERFORMANCE_EDIT')" class="btn btn-sm" @click="openNodeCreate">新增节点</button>
            </div>
          </div>
          <div class="panel-body tight">
            <div v-if="!nodes.length" class="empty">暂无履约节点，合同生效后按付款、交付、验收与到期条款生成</div>
            <div v-else class="table-wrap">
              <table class="table">
                <thead>
                  <tr>
                    <th>节点类型</th>
                    <th>节点名称</th>
                    <th>到期日</th>
                    <th class="num">剩余天数</th>
                    <th class="num">金额（元）</th>
                    <th>责任人</th>
                    <th>状态</th>
                    <th>完成说明</th>
                    <th>完成时间</th>
                    <th>操作</th>
                  </tr>
                </thead>
                <tbody>
                  <tr
                    v-for="node in nodes"
                    :key="node.id"
                    :class="{ 'row-marked': isOverdue(node) || node.abnormal === 1 }"
                  >
                    <td class="nowrap">{{ labelOf(NODE_TYPES, node.nodeType) }}</td>
                    <td>{{ node.nodeName }}</td>
                    <td class="nowrap">{{ node.dueDate }}</td>
                    <td class="num">{{ node.daysUntilDue }}</td>
                    <td class="num">{{ formatAmount(node.amount) }}</td>
                    <td class="nowrap">{{ node.ownerName }}</td>
                    <td class="nowrap">
                      <span class="tag" :class="{ 'tag-strong': node.status === 'PENDING' }">
                        {{ labelOf(NODE_STATUS, node.status) }}
                      </span>
                      <span v-if="isOverdue(node)" class="tag tag-strong">已逾期</span>
                      <span v-if="node.abnormal === 1" class="tag tag-strong">履约异常</span>
                    </td>
                    <td>{{ node.finishNote || '-' }}</td>
                    <td class="nowrap">{{ node.finishedAt || '-' }}</td>
                    <td class="nowrap">
                      <button
                        v-if="node.status === 'PENDING' && (hasPerm('performance:write') || node.ownerId === session.user.id)"
                        class="btn btn-sm"
                        @click="openNodeFinish(node)"
                      >
                        登记完成
                      </button>
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>
        </div>
      </div>

      <!-- 变更与终止 -->
      <div v-if="tab === 'change'">
        <div class="panel">
          <div class="panel-head">
            <span class="panel-title">变更与终止记录（{{ changes.length }}）</span>
            <div class="row">
              <button v-if="can('CHANGE')" class="btn btn-sm" @click="openChange">登记变更</button>
              <button v-if="can('TERMINATE')" class="btn btn-sm" @click="openTerminate">登记终止</button>
            </div>
          </div>
          <div class="panel-body tight">
            <div v-if="!changes.length" class="empty">暂无变更记录</div>
            <div v-else class="table-wrap">
              <table class="table">
                <thead>
                  <tr>
                    <th>变更类型</th>
                    <th>标题</th>
                    <th>内容</th>
                    <th class="num">变更前金额</th>
                    <th class="num">变更后金额</th>
                    <th>变更前到期日</th>
                    <th>变更后到期日</th>
                    <th>登记人</th>
                    <th>登记时间</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="item in changes" :key="item.id">
                    <td class="nowrap">{{ labelOf(ALL_CHANGE_TYPES, item.changeType) }}</td>
                    <td>{{ item.title }}</td>
                    <td>{{ item.content || '-' }}</td>
                    <td class="num">{{ formatAmount(item.amountBefore) }}</td>
                    <td class="num">{{ formatAmount(item.amountAfter) }}</td>
                    <td class="nowrap">{{ item.expireBefore || '-' }}</td>
                    <td class="nowrap">{{ item.expireAfter || '-' }}</td>
                    <td class="nowrap">{{ item.createdByName }}</td>
                    <td class="nowrap">{{ item.createdAt }}</td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>
        </div>
      </div>

      <!-- 归档 -->
      <div v-if="tab === 'archive'">
        <div class="panel">
          <div class="panel-head">
            <span class="panel-title">归档</span>
            <button v-if="can('ARCHIVE')" class="btn btn-primary btn-sm" :disabled="busy" @click="archive">
              确认归档
            </button>
          </div>
          <div class="panel-body">
            <div class="desc">
              <div class="desc-item">
                <span class="desc-label">当前状态</span>
                <span class="desc-value">{{ labelOf(CONTRACT_STATUS, contract.status) }}</span>
              </div>
              <div class="desc-item">
                <span class="desc-label">归档时间</span>
                <span class="desc-value">{{ contract.archivedAt || '-' }}</span>
              </div>
            </div>
            <div class="notice-box" style="margin-top: 10px">
              全部履约节点完成后可确认归档；归档后正文、附件和履约节点锁定为只读。
            </div>
          </div>
        </div>
      </div>
      </template>
    </template>

    <!-- 风险项复核弹窗 -->
    <Modal :visible="riskModal.visible" :title="riskModalTitle" width="560px" @close="riskModal.visible = false">
      <div v-if="riskModal.error" class="error-box">{{ riskModal.error }}</div>
      <div v-if="riskModal.item" class="notice-box">
        {{ riskModal.item.clauseNo }} · {{ labelOf(RISK_LEVELS, riskModal.item.riskLevel) }}风险
      </div>
      <div v-if="riskModal.result === 'MODIFIED'" class="form-item">
        <label class="form-label">修改后的条款文本</label>
        <textarea v-model="riskModal.modifiedText" class="textarea" style="min-height: 160px"></textarea>
      </div>
      <div v-if="riskModal.result === 'REJECTED'" class="form-item">
        <label class="form-label">驳回理由（必填）</label>
        <textarea v-model="riskModal.rejectReason" class="textarea" style="min-height: 120px"></textarea>
      </div>
      <div v-if="riskModal.result === 'ACCEPTED'" class="notice-box">
        采纳会记录复核意见。需要修改正文时，请在基本信息页编辑条款并重新预审。
      </div>
      <template #footer>
        <button class="btn" @click="riskModal.visible = false">取消</button>
        <button class="btn btn-primary" :disabled="busy" @click="submitRiskReview">确认</button>
      </template>
    </Modal>

    <!-- 审批通过 / 驳回 -->
    <Modal
      :visible="decision.visible"
      :title="decision.type === 'REJECT' ? '审批驳回' : '审批通过'"
      width="480px"
      @close="decision.visible = false"
    >
      <div v-if="decision.error" class="error-box">{{ decision.error }}</div>
      <div class="form-item">
        <label class="form-label">审批意见{{ decision.type === 'REJECT' ? '（必填）' : '' }}</label>
        <textarea v-model="decision.comment" class="textarea"></textarea>
      </div>
      <template #footer>
        <button class="btn" @click="decision.visible = false">取消</button>
        <button class="btn btn-primary" :disabled="busy" @click="submitDecision">确认</button>
      </template>
    </Modal>

    <!-- 转办 / 委托 / 加签 -->
    <Modal :visible="flow.visible" :title="flowTitle" width="480px" @close="flow.visible = false">
      <div v-if="flow.error" class="error-box">{{ flow.error }}</div>
      <div class="form-item">
        <label class="form-label">角色</label>
        <select v-model="flow.roleCode" class="select" @change="loadCandidates">
          <option value="">请选择角色</option>
          <option v-for="code in roleOptions" :key="code" :value="code">{{ roleLabel(code) }}</option>
        </select>
      </div>
      <div class="form-item">
        <label class="form-label">人员</label>
        <select v-model="flow.userId" class="select">
          <option value="">请选择人员</option>
          <option v-for="user in flow.candidates" :key="user.id" :value="user.id">
            {{ user.realName }}（{{ user.deptName || '-' }}）
          </option>
        </select>
      </div>
      <div v-if="flow.type === 'DELEGATE'" class="form-item">
        <label class="form-label">委托有效期至</label>
        <input v-model="flow.until" class="input" type="datetime-local" />
      </div>
      <div class="form-item">
        <label class="form-label">说明</label>
        <input v-model="flow.comment" class="input" />
      </div>
      <template #footer>
        <button class="btn" @click="flow.visible = false">取消</button>
        <button class="btn btn-primary" :disabled="busy" @click="submitFlow">确认</button>
      </template>
    </Modal>

    <!-- 用印登记 -->
    <Modal :visible="seal.visible" title="用印登记" width="480px" @close="seal.visible = false">
      <div v-if="seal.error" class="error-box">{{ seal.error }}</div>
      <div class="form-item">
        <label class="form-label">印章类型</label>
        <input v-model.trim="seal.sealType" class="input" placeholder="如：合同专用章" />
      </div>
      <div class="grid-2">
        <div class="form-item">
          <label class="form-label">用印份数</label>
          <input v-model="seal.sealCount" class="input" type="number" min="1" />
        </div>
        <div class="form-item">
          <label class="form-label">用印时间</label>
          <input v-model="seal.sealTime" class="input" type="datetime-local" />
        </div>
      </div>
      <div class="form-item">
        <label class="form-label">纸质件去向</label>
        <input v-model.trim="seal.paperLocation" class="input" />
      </div>
      <div class="form-item">
        <label class="form-label">操作密码</label>
        <input v-model="seal.operationPassword" class="input" type="password" />
      </div>
      <template #footer>
        <button class="btn" @click="seal.visible = false">取消</button>
        <button class="btn btn-primary" :disabled="busy" @click="submitSeal">确认登记</button>
      </template>
    </Modal>

    <!-- 签署登记 -->
    <Modal :visible="sign.visible" title="签署登记" width="480px" @close="sign.visible = false">
      <div v-if="sign.error" class="error-box">{{ sign.error }}</div>
      <div class="form-item">
        <label class="form-label">签署日期</label>
        <input v-model="sign.signDate" class="input" type="date" />
      </div>
      <div class="form-item">
        <label class="form-label">签署完成件（必选，请先在附件中上传）</label>
        <select v-model="sign.attachmentId" class="select">
          <option value="">请选择签署完成件</option>
          <option v-for="item in attachments" :key="item.id" :value="item.id">{{ item.fileName }}</option>
        </select>
      </div>
      <template #footer>
        <button class="btn" @click="sign.visible = false">取消</button>
        <button class="btn btn-primary" :disabled="busy || !sign.signDate || !sign.attachmentId" @click="submitSign">确认登记</button>
      </template>
    </Modal>

    <!-- 新增履约节点 -->
    <Modal :visible="nodeCreate.visible" title="新增履约节点" width="480px" @close="nodeCreate.visible = false">
      <div v-if="nodeCreate.error" class="error-box">{{ nodeCreate.error }}</div>
      <div class="form-item">
        <label class="form-label">节点类型</label>
        <select v-model="nodeCreate.nodeType" class="select">
          <option v-for="item in NODE_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="form-item">
        <label class="form-label">节点名称</label>
        <input v-model.trim="nodeCreate.nodeName" class="input" />
      </div>
      <div class="grid-2">
        <div class="form-item">
          <label class="form-label">到期日</label>
          <input v-model="nodeCreate.dueDate" class="input" type="date" />
        </div>
        <div class="form-item">
          <label class="form-label">金额（元，可选）</label>
          <input v-model="nodeCreate.amount" class="input" type="number" min="0" step="0.01" />
        </div>
      </div>
      <template #footer>
        <button class="btn" @click="nodeCreate.visible = false">取消</button>
        <button class="btn btn-primary" :disabled="busy" @click="submitNodeCreate">确认新增</button>
      </template>
    </Modal>

    <!-- 节点完成登记 -->
    <Modal :visible="nodeFinish.visible" title="登记节点完成" width="480px" @close="nodeFinish.visible = false">
      <div v-if="nodeFinish.error" class="error-box">{{ nodeFinish.error }}</div>
      <div v-if="nodeFinish.node" class="notice-box">{{ nodeFinish.node.nodeName }}</div>
      <div class="form-item">
        <label class="form-label">完成说明</label>
        <textarea v-model="nodeFinish.finishNote" class="textarea"></textarea>
      </div>
      <div class="form-item">
        <label class="form-label">凭证附件（可选）</label>
        <div class="row">
          <input ref="evidenceInput" type="file" style="display: none" @change="onEvidenceChange" />
          <button class="btn btn-sm" :disabled="nodeFinish.uploading" @click="pickEvidence">
            {{ nodeFinish.uploading ? '上传中…' : '上传凭证' }}
          </button>
          <span class="muted">{{ nodeFinish.evidenceName || '未上传' }}</span>
        </div>
      </div>
      <template #footer>
        <button class="btn" @click="nodeFinish.visible = false">取消</button>
        <button class="btn btn-primary" :disabled="busy" @click="submitNodeFinish">确认完成</button>
      </template>
    </Modal>

    <!-- 登记变更 -->
    <Modal :visible="change.visible" title="登记合同变更" width="640px" @close="change.visible = false">
      <div v-if="change.error" class="error-box">{{ change.error }}</div>
      <div class="grid-2">
        <div class="form-item">
          <label class="form-label">变更类型</label>
          <select v-model="change.changeType" class="select">
            <option v-for="item in CHANGE_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="form-item">
          <label class="form-label">变更标题</label>
          <input v-model.trim="change.title" class="input" />
        </div>
      </div>
      <div class="form-item">
        <label class="form-label">变更内容</label>
        <textarea v-model="change.content" class="textarea"></textarea>
      </div>
      <p v-if="contract.status === 'ARCHIVED'" class="notice-box">归档后仅可追加变更说明或补充协议。原合同及履约计划保持只读。</p>
      <div v-else class="grid-2">
        <div class="form-item">
          <label class="form-label">变更后金额（元，可选）</label>
          <input v-model="change.amount" class="input" type="number" min="0" step="0.01" />
        </div>
        <div class="form-item">
          <label class="form-label">变更后履行终止日（可选）</label>
          <input v-model="change.expireDate" class="input" type="date" />
        </div>
      </div>
      <div v-if="contract.status !== 'ARCHIVED'" class="form-item">
        <label class="form-label">追加履约节点（可选）</label>
        <div v-for="(row, index) in change.newNodes" :key="index" class="plan-row delivery">
          <select v-model="row.nodeType" class="select">
            <option v-for="item in NODE_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
          <input v-model="row.nodeName" class="input" placeholder="节点名称" />
          <input v-model="row.dueDate" class="input" type="date" />
          <button class="btn btn-sm" @click="change.newNodes.splice(index, 1)">删除</button>
        </div>
        <button class="btn btn-sm" @click="addChangeNode">添加节点</button>
      </div>
      <template #footer>
        <button class="btn" @click="change.visible = false">取消</button>
        <button class="btn btn-primary" :disabled="busy" @click="submitChange">确认登记</button>
      </template>
    </Modal>

    <!-- 登记终止 -->
    <Modal :visible="terminate.visible" title="登记合同终止" width="480px" @close="terminate.visible = false">
      <div v-if="terminate.error" class="error-box">{{ terminate.error }}</div>
      <div class="notice-box">登记终止协议后，剩余履约节点作废，合同状态置为已终止。</div>
      <div class="form-item">
        <label class="form-label">终止协议标题</label>
        <input v-model.trim="terminate.title" class="input" />
      </div>
      <div class="form-item">
        <label class="form-label">终止协议内容</label>
        <textarea v-model="terminate.content" class="textarea"></textarea>
      </div>
      <template #footer>
        <button class="btn" @click="terminate.visible = false">取消</button>
        <button class="btn btn-primary" :disabled="busy" @click="submitTerminate">确认终止</button>
      </template>
    </Modal>
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ICONS } from '../icons'
import { riskText } from '../constants'
import ReviewDesk from '../components/ReviewDesk.vue'
import Modal from '../components/Modal.vue'
import ContractForm from '../components/ContractForm.vue'
import AttachmentPanel from '../components/AttachmentPanel.vue'
import { api } from '../api'
import { session, hasPerm, hasAnyPerm } from '../session'
import {
  APPROVAL_MODES,
  APPROVAL_NODE_STATUS,
  APPROVAL_NODE_TYPES,
  APPROVAL_STATUS,
  CHANGE_TYPES,
  CLAUSE_TYPES,
  CONTRACT_STATUS,
  CONTRACT_TYPES,
  ELEMENT_SOURCES,
  ELEMENT_TYPES,
  NODE_STATUS,
  NODE_TYPES,
  REVIEW_RESULTS,
  REVIEW_STATUS,
  RISK_LEVELS,
  SEMANTIC_STATUS,
  formatAmount,
  labelOf,
  roleLabel
} from '../constants'
import { toast } from '../ui'

const ALL_CHANGE_TYPES = [
  ...CHANGE_TYPES,
  { value: 'TERMINATION', label: '合同终止' }
]

const route = useRoute()
const contractId = computed(() => Number(route.params.id))

const detail = ref(null)
const review = ref(null)
const approvalHistory = ref([])
const round = ref(0)
const approval = computed(() => approvalHistory.value[round.value] || null)
const nodes = ref([])
const changes = ref([])
const attachments = ref([])
const loading = ref(true)
const loadError = ref('')
const busy = ref(false)
const tab = ref(['approval', 'review', 'performance','change','seal','archive'].includes(route.query.tab) ? route.query.tab : 'basic')
const desk = ref(false)
let firstLoad = true
const mayPass = computed(() => can('REVIEW_PASS') && (!needsDirector.value || session.user.roles.includes('LEGAL_DIRECTOR')))
function showDetails() {
  desk.value = false
  tab.value = ({APPROVING:'approval',SIGNING:'seal',PERFORMING:'performance',ARCHIVED:'archive'})[contract.value.status] || 'basic'
}

/** 示范文本比对状态：首次打开页签读取已保存结果，不自动重算 */
const baseline = ref(null)
const baselineLoading = ref(false)
const baselineBusy = ref(false)
const baselineError = ref('')

const editing = ref(false)
const legalEditing = ref(false)
const legalContent = ref('')
const submitIssues = ref([])
const riskAcceptNote = ref('')
const myNodeId = ref(null)

const evidenceInput = ref(null)

const riskModal = reactive({ visible: false, item: null, result: 'ACCEPTED', modifiedText: '', rejectReason: '', error: '' })
const decision = reactive({ visible: false, type: 'APPROVE', comment: '', error: '' })
const flow = reactive({ visible: false, type: 'TRANSFER', roleCode: '', candidates: [], userId: '', until: '', comment: '', error: '' })
const seal = reactive({ visible: false, sealType: '', sealCount: 2, sealTime: '', paperLocation: '', operationPassword: '', error: '' })
const sign = reactive({ visible: false, signDate: '', attachmentId: '', error: '' })
const nodeCreate = reactive({ visible: false, nodeType: 'PAYMENT', nodeName: '', dueDate: '', amount: '', error: '' })
const nodeFinish = reactive({ visible: false, node: null, finishNote: '', evidence: null, evidenceName: '', uploading: false, error: '' })
const change = reactive({ visible: false, changeType: 'AMOUNT', title: '', content: '', amount: '', expireDate: '', newNodes: [], error: '' })
const terminate = reactive({ visible: false, title: '', content: '', error: '' })

const contract = computed(() => (detail.value ? detail.value.contract : {}))
const allowed = computed(() => (detail.value && detail.value.allowedActions) || [])
const canReadReview = computed(() => hasPerm('review:read'))
const canUploadAttachment = computed(() =>
  !['TERMINATED', 'ARCHIVED'].includes(contract.value.status) && hasAnyPerm(['contract:draft:write', 'seal:write', 'performance:write', 'risk:review:write'])
)

const extraKeys = computed(() => Object.keys((detail.value && detail.value.elements && detail.value.elements.extra) || {}))
const paymentPlan = computed(() => (detail.value && detail.value.elements && detail.value.elements.paymentPlan) || [])
const deliveryPlan = computed(() => (detail.value && detail.value.elements && detail.value.elements.deliveryPlan) || [])
const acceptancePlan = computed(() => (detail.value && detail.value.elements && detail.value.elements.acceptancePlan) || [])
const placeholderText = computed(() => {
  const list = (detail.value && detail.value.placeholders) || []
  return list.length ? list.join('、') : '无'
})
const adoptionRate = computed(() => {
  const rate = review.value && review.value.stats ? review.value.stats.adoptionRate : 0
  return Math.round(Number(rate) * 1000) / 10
})
const needsDirector = computed(() => {
  const items = (review.value && review.value.riskItems) || []
  return review.value?.status === 'MANUAL' || items.some((item) => item.riskLevel === 'HIGH')
})
const roleOptions = computed(() => {
  const codes = new Set()
  ;((approval.value && approval.value.nodes) || []).forEach((node) => {
    if (node.approverRole && node.approverRole !== 'ADD_SIGN') {
      codes.add(node.approverRole)
    }
  })
  if (!codes.size) {
    ;['DEPT_HEAD', 'LEGAL_REVIEWER', 'LEGAL_DIRECTOR', 'LEADER'].forEach((code) => codes.add(code))
  }
  return Array.from(codes)
})

const riskModalTitle = computed(() => {
  if (riskModal.result === 'MODIFIED') {
    return '修改风险项结论'
  }
  if (riskModal.result === 'REJECTED') {
    return '驳回风险项'
  }
  return '采纳风险项'
})

const flowTitle = computed(() => {
  if (flow.type === 'TRANSFER') {
    return '转办'
  }
  if (flow.type === 'DELEGATE') {
    return '委托'
  }
  return '加签'
})

function can(action) {
  if (action === 'RETRY_REVIEW' && review.value?.stats?.reviewed) return false
  return allowed.value.includes(action)
}

function isOverdue(node) {
  return node.status === 'PENDING' && node.daysUntilDue !== null && node.daysUntilDue < 0
}

let timer
let disposed = false
onUnmounted(() => {
  disposed = true
  clearTimeout(timer)
})

async function load(background = false) {
  clearTimeout(timer)
  loading.value = background !== true
  baseline.value = null
  loadError.value = ''
  try {
    detail.value = await api.contracts.detail(contractId.value)
  } catch (e) {
    loadError.value = e.message
    loading.value = false
    return
  }
  await Promise.all([loadReview(), loadApproval(), loadNodes(), loadChanges(), loadAttachments()])
  if (firstLoad && (!route.query.tab || route.query.tab==='review')) {
    desk.value = review.value?.status==='SUCCESS'
  }
  if (review.value?.status==='SUCCESS') firstLoad = false
  else desk.value = false
  loading.value = false
  if (!disposed && ['PENDING', 'RUNNING'].includes(detail.value.latestReviewStatus)) {
    timer = setTimeout(() => load(true), 2500)
  }
}

async function loadReview() {
  if (!hasPerm('review:read') || !detail.value.latestReviewStatus) {
    review.value = null
    return
  }
  try {
    review.value = await api.reviews.detail(contractId.value)
  } catch (e) {
    review.value = null
    toast('审查结果加载失败，请刷新重试', 'error')
  }
}

/** 打开比对页签：优先读取已保存结果，未比对过则保持空状态等待手动触发 */
async function openBaseline() {
  tab.value = 'baseline'
  if (baseline.value || baselineLoading.value) {
    return
  }
  baselineLoading.value = true
  baselineError.value = ''
  try {
    baseline.value = await api.legal.baselineResult(contractId.value)
  } catch (e) {
    baseline.value = null
    baselineError.value = '读取比对结果失败：' + e.message
  } finally {
    baselineLoading.value = false
  }
}

/** 重新比对：按当前版本重算并覆盖该版本的旧结果 */
async function runBaseline() {
  if (baselineBusy.value) {
    return
  }
  baselineBusy.value = true
  baselineError.value = ''
  try {
    baseline.value = await api.legal.baselineCompare(contractId.value)
    toast('示范文本比对已完成，共 ' + (baseline.value ? baseline.value.total : 0) + ' 项差异', 'success')
  } catch (e) {
    baselineError.value = '比对失败：' + e.message
  } finally {
    baselineBusy.value = false
  }
}

async function loadApproval() {
  approvalHistory.value = []
  round.value = 0
  myNodeId.value = null
  if (!hasPerm('approval:read') || !detail.value.approvalStatus) {
    return
  }
  try {
    approvalHistory.value = await api.contracts.approvalHistory(contractId.value)
  } catch (e) {
    toast('审批记录加载失败，请刷新重试', 'error')
  }
  if (can('APPROVE') && approval.value) {
    const pending = approval.value.nodes.filter(node => node.status === 'PENDING')
    const seq = Math.min(...pending.map(node => node.seq))
    myNodeId.value = pending.find(node => node.seq === seq && node.approverId === session.user.id)?.id ?? null
  }
}

async function loadNodes() {
  nodes.value = []
  if (!hasPerm('performance:read')) {
    return
  }
  try {
    nodes.value = await api.contracts.performance(contractId.value)
  } catch (e) {
    nodes.value = []
  }
}

async function loadChanges() {
  try {
    changes.value = await api.contracts.changes(contractId.value)
  } catch (e) {
    changes.value = []
  }
}

async function loadAttachments() {
  try {
    attachments.value = await api.contracts.attachments(contractId.value)
  } catch (e) {
    attachments.value = []
  }
}

async function run(action, successMessage) {
  busy.value = true
  try {
    await action()
    if (successMessage) {
      toast(successMessage, 'success')
    }
    await load()
    return true
  } catch (e) {
    toast(e.message, 'error')
    return false
  } finally {
    busy.value = false
  }
}

function onDraftSaved() {
  editing.value = false
  submitIssues.value = []
  load()
}

async function submitForReview() {
  busy.value = true
  try {
    await api.contracts.submit(contractId.value)
    submitIssues.value = []
    tab.value = 'review'
    toast('已提交预审', 'success')
    await load()
  } catch (e) {
    submitIssues.value = e.issues || []
    toast(e.message, 'error')
    if (submitIssues.value.length && can('EDIT')) {
      editing.value = true
    }
  } finally {
    busy.value = false
  }
}

function startLegalEdit() {
  legalContent.value = detail.value ? detail.value.content : ''
  legalEditing.value = true
}

async function submitLegalEdit() {
  const ok = await run(
    () => api.contracts.updateContent(contractId.value, legalContent.value),
    '条款已保存，已生成新版本并重新触发预审'
  )
  if (ok) {
    legalEditing.value = false
  }
}

async function startReview() {
  await run(() => api.reviews.start(contractId.value), '已触发预审')
}

async function downloadReport() {
  try {
    await api.reviews.report(contractId.value)
  } catch (e) {
    toast(e.message, 'error')
  }
}

function openRiskModal(item, result) {
  riskModal.item = item
  riskModal.result = result
  riskModal.modifiedText = item.modifiedText || item.clauseText || ''
  riskModal.rejectReason = item.rejectReason || ''
  riskModal.error = ''
  riskModal.visible = true
}

async function submitRiskReview() {
  riskModal.error = ''
  const body = { reviewResult: riskModal.result }
  if (riskModal.result === 'MODIFIED') {
    body.modifiedText = riskModal.modifiedText
  }
  if (riskModal.result === 'REJECTED') {
    body.rejectReason = riskModal.rejectReason
  }
  busy.value = true
  try {
    await api.riskItems.review(riskModal.item.id, body)
    toast('复核结论已保存', 'success')
    riskModal.visible = false
    await loadReview()
    if (review.value) detail.value.pendingRiskCount = review.value.stats.total - review.value.stats.reviewed
  } catch (e) {
    riskModal.error = e.message
  } finally {
    busy.value = false
  }
}

async function reviewPass() {
  const ok = await run(
    () => api.contracts.reviewPass(contractId.value, riskAcceptNote.value),
    '复核已通过，合同进入审批'
  )
  if (ok) {
    riskAcceptNote.value = ''
    showDetails()
  }
}

function openDecision(type) {
  decision.type = type
  decision.comment = ''
  decision.error = ''
  decision.visible = true
}

async function submitDecision() {
  decision.error = ''
  busy.value = true
  try {
    if (decision.type === 'REJECT') {
      await api.contracts.reject(contractId.value, decision.comment)
      toast('已驳回，合同退回发起人', 'success')
    } else {
      await api.contracts.approve(contractId.value, decision.comment)
      toast('审批已通过', 'success')
    }
    decision.visible = false
    await load()
  } catch (e) {
    decision.error = e.message
  } finally {
    busy.value = false
  }
}

function openFlow(type) {
  flow.type = type
  flow.roleCode = roleOptions.value[0] || ''
  flow.userId = ''
  flow.until = ''
  flow.comment = ''
  flow.error = ''
  flow.candidates = []
  flow.visible = true
  if (flow.roleCode) {
    loadCandidates()
  }
}

async function loadCandidates() {
  flow.candidates = []
  flow.userId = ''
  if (!flow.roleCode) {
    return
  }
  try {
    const deptId = flow.type === 'TRANSFER' && session.user ? session.user.deptId : null
    flow.candidates = await api.org.candidates(flow.roleCode, deptId)
  } catch (e) {
    flow.error = e.message
  }
}

async function submitFlow() {
  flow.error = ''
  busy.value = true
  try {
    if (flow.type === 'TRANSFER') {
      await api.approvals.transfer(myNodeId.value, { toUserId: Number(flow.userId), comment: flow.comment })
    } else if (flow.type === 'DELEGATE') {
      await api.approvals.delegate(myNodeId.value, {
        toUserId: Number(flow.userId),
        until: flow.until ? flow.until.replace('T', ' ') + ':00' : '',
        comment: flow.comment
      })
    } else {
      await api.approvals.addSigner(contractId.value, { userId: Number(flow.userId), comment: flow.comment })
    }
    toast(flowTitle.value + '成功', 'success')
    flow.visible = false
    await load()
  } catch (e) {
    flow.error = e.message
  } finally {
    busy.value = false
  }
}

function openSeal() {
  seal.sealType = contract.value.sealType || ''
  seal.sealCount = contract.value.sealCount || 2
  seal.sealTime = ''
  seal.paperLocation = contract.value.sealPaperLocation || ''
  seal.operationPassword = ''
  seal.error = ''
  seal.visible = true
}

async function submitSeal() {
  seal.error = ''
  busy.value = true
  try {
    await api.contracts.seal(contractId.value, {
      sealType: seal.sealType,
      sealCount: Number(seal.sealCount),
      sealTime: seal.sealTime ? seal.sealTime.replace('T', ' ') + ':00' : null,
      paperLocation: seal.paperLocation,
      operationPassword: seal.operationPassword
    })
    toast('用印登记完成', 'success')
    seal.visible = false
    await load()
  } catch (e) {
    seal.error = e.message
  } finally {
    busy.value = false
  }
}

function openSign() {
  sign.signDate = contract.value.signDate || ''
  sign.attachmentId = ''
  sign.error = ''
  sign.visible = true
}

async function submitSign() {
  sign.error = ''
  busy.value = true
  try {
    await api.contracts.sign(contractId.value, {
      signDate: sign.signDate,
      attachmentId: sign.attachmentId === '' ? null : Number(sign.attachmentId)
    })
    toast('签署登记完成', 'success')
    sign.visible = false
    await load()
  } catch (e) {
    sign.error = e.message
  } finally {
    busy.value = false
  }
}

function openNodeCreate() {
  nodeCreate.nodeType = 'PAYMENT'
  nodeCreate.nodeName = ''
  nodeCreate.dueDate = ''
  nodeCreate.amount = ''
  nodeCreate.error = ''
  nodeCreate.visible = true
}

async function submitNodeCreate() {
  nodeCreate.error = ''
  busy.value = true
  try {
    await api.contracts.createNode(contractId.value, {
      nodeType: nodeCreate.nodeType,
      nodeName: nodeCreate.nodeName,
      dueDate: nodeCreate.dueDate,
      amount: nodeCreate.amount === '' ? null : Number(nodeCreate.amount)
    })
    toast('履约节点已新增', 'success')
    nodeCreate.visible = false
    await load()
  } catch (e) {
    nodeCreate.error = e.message
  } finally {
    busy.value = false
  }
}

function openNodeFinish(node) {
  nodeFinish.node = node
  nodeFinish.finishNote = ''
  nodeFinish.evidence = null
  nodeFinish.evidenceName = ''
  nodeFinish.error = ''
  nodeFinish.visible = true
}

function pickEvidence() {
  if (evidenceInput.value) {
    evidenceInput.value.click()
  }
}

async function onEvidenceChange(event) {
  const file = event.target.files && event.target.files[0]
  event.target.value = ''
  if (!file) {
    return
  }
  nodeFinish.uploading = true
  nodeFinish.error = ''
  try {
    const created = await api.contracts.uploadAttachment(contractId.value, file, 'EVIDENCE')
    nodeFinish.evidence = created.id
    nodeFinish.evidenceName = created.fileName
    toast('凭证已上传', 'success')
    loadAttachments()
  } catch (e) {
    nodeFinish.error = e.message
  } finally {
    nodeFinish.uploading = false
  }
}

async function submitNodeFinish() {
  if (!nodeFinish.node) {
    return
  }
  nodeFinish.error = ''
  busy.value = true
  try {
    await api.performance.updateNode(nodeFinish.node.id, {
      status: 'FINISHED',
      finishNote: nodeFinish.finishNote,
      evidence: nodeFinish.evidence
    })
    toast('节点已完成登记', 'success')
    nodeFinish.visible = false
    await load()
  } catch (e) {
    nodeFinish.error = e.message
  } finally {
    busy.value = false
  }
}

function openChange() {
  change.changeType = contract.value.status === 'ARCHIVED' ? 'SUPPLEMENT' : 'AMOUNT'
  change.title = ''
  change.content = ''
  change.amount = ''
  change.expireDate = ''
  change.newNodes = []
  change.error = ''
  change.visible = true
}

function addChangeNode() {
  change.newNodes.push({ nodeType: 'PAYMENT', nodeName: '', dueDate: '' })
}

async function submitChange() {
  change.error = ''
  busy.value = true
  try {
    const newNodes = change.newNodes
      .filter((row) => row.nodeName || row.dueDate)
      .map((row) => ({ nodeType: row.nodeType, nodeName: row.nodeName, dueDate: row.dueDate }))
    await api.contracts.createChange(contractId.value, {
      changeType: change.changeType,
      title: change.title,
      content: change.content,
      amount: change.amount === '' ? null : Number(change.amount),
      expireDate: change.expireDate || null,
      newNodes: newNodes.length ? newNodes : null
    })
    toast('变更已登记', 'success')
    change.visible = false
    await load()
  } catch (e) {
    change.error = e.message
  } finally {
    busy.value = false
  }
}

function openTerminate() {
  terminate.title = ''
  terminate.content = ''
  terminate.error = ''
  terminate.visible = true
}

async function submitTerminate() {
  terminate.error = ''
  busy.value = true
  try {
    await api.contracts.terminate(contractId.value, { title: terminate.title, content: terminate.content })
    toast('合同已登记终止', 'success')
    terminate.visible = false
    await load()
  } catch (e) {
    terminate.error = e.message
  } finally {
    busy.value = false
  }
}

async function archive() {
  if (!window.confirm('确认归档该合同？归档后正文与附件锁定为只读。')) {
    return
  }
  await run(() => api.contracts.archive(contractId.value), '合同已归档')
}

onMounted(load)
</script>
