package com.aiclm.service;

import com.aiclm.ai.ClauseSplitter;
import com.aiclm.ai.ClauseUnit;
import com.aiclm.ai.ElementExtractor;
import com.aiclm.ai.LlmClient;
import com.aiclm.ai.MaskingService;
import com.aiclm.ai.ModelOutputValidator;
import com.aiclm.ai.ReportBuilder;
import com.aiclm.ai.RuleEngine;
import com.aiclm.common.AuditService;
import com.aiclm.common.BizException;
import com.aiclm.common.Consts;
import com.aiclm.common.DateUtils;
import com.aiclm.common.PageResult;
import com.aiclm.common.UserContextHolder;
import com.aiclm.config.AppProperties;
import com.aiclm.dto.ReviewDtos.ClauseVO;
import com.aiclm.dto.ReviewDtos.ElementVO;
import com.aiclm.dto.ReviewDtos.PendingReviewVO;
import com.aiclm.dto.ReviewDtos.ReviewDetail;
import com.aiclm.dto.ReviewDtos.ReviewStats;
import com.aiclm.dto.ReviewDtos.RiskItemVO;
import com.aiclm.dto.ReviewDtos.RiskReviewRequest;
import com.aiclm.entity.ClauseRule;
import com.aiclm.entity.Contract;
import com.aiclm.entity.ContractVersion;
import com.aiclm.entity.Party;
import com.aiclm.entity.ReviewClause;
import com.aiclm.entity.ReviewElement;
import com.aiclm.entity.ReviewTask;
import com.aiclm.entity.RiskItem;
import com.aiclm.entity.RuleNegativeSample;
import com.aiclm.mapper.ClauseRuleMapper;
import com.aiclm.mapper.ContractMapper;
import com.aiclm.mapper.ContractVersionMapper;
import com.aiclm.mapper.PartyMapper;
import com.aiclm.mapper.ReviewClauseMapper;
import com.aiclm.mapper.ReviewElementMapper;
import com.aiclm.mapper.ReviewTaskMapper;
import com.aiclm.mapper.RiskItemMapper;
import com.aiclm.mapper.RuleNegativeSampleMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.annotation.Resource;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

/**
 * AI 审查模块：切分、抽取、比对、报告生成与人工复核。
 * 模型不可用或单条款校验失败时降级为规则比对，并在报告中标注“语义分析未完成”。
 */
@Service
@RequiredArgsConstructor
public class ReviewService {

    private static final Logger log = LoggerFactory.getLogger(ReviewService.class);

    private final TransactionTemplate transactions;
    private final ReviewTaskMapper taskMapper;
    private final ReviewClauseMapper clauseMapper;
    private final ReviewElementMapper elementMapper;
    private final RiskItemMapper riskItemMapper;
    private final ClauseRuleMapper ruleMapper;
    private final RuleNegativeSampleMapper negativeSampleMapper;
    private final ContractMapper contractMapper;
    private final ContractVersionMapper versionMapper;
    private final PartyMapper partyMapper;
    private final ClauseSplitter splitter;
    private final ElementExtractor extractor;
    private final RuleEngine ruleEngine;
    private final MaskingService maskingService;
    private final ModelOutputValidator validator;
    private final LlmClient llmClient;
    private final ReportBuilder reportBuilder;
    private final ConfigService configService;
    private final DataScopeService dataScopeService;
    private final OrgService orgService;
    private final ApprovalService approvalService;
    private final AuditService auditService;
    private final AppProperties props;

    @Resource(name = "reviewExecutor")
    private Executor reviewExecutor;

    @Resource(name = "clauseExecutor")
    private Executor clauseExecutor;

    private record ClauseModelResult(ClauseUnit unit, List<ElementExtractor.ElementResult> elements,
                                     List<RuleEngine.MatchedRule> matched, String semanticStatus) {
    }

    // ---------- 任务创建与触发 ----------

    /**
     * 创建审查任务
     *
     * owner_id 记录触发人：模型配置按用户隔离（BYOK），
     * 而审查在异步线程池中执行、拿不到 ThreadLocal 的当前用户，
     * 因此必须把触发人落到任务上，供 runReview 解析该用户的模型配置。
     */
    public ReviewTask createTask(Long contractId, Long versionId) {
        Long ownerId = UserContextHolder.currentUserId();
        ReviewTask task = new ReviewTask();
        task.setContractId(contractId);
        task.setVersionId(versionId);
        task.setOwnerId(ownerId);
        task.setStatus(Consts.REVIEW_PENDING);
        task.setRetryCount(0);
        boolean modelAvailable = llmClient.available(ownerId);
        task.setSemanticAvailable(modelAvailable ? 1 : 0);
        task.setModelName(modelAvailable ? llmClient.modelName(ownerId) : null);
        taskMapper.insert(task);
        return task;
    }

    public void startAsync(ReviewTask task) {
        reviewExecutor.execute(() -> runReview(task.getId()));
    }

    /** 事务提交后再启动异步预审，避免异步线程读取到未提交的任务与合同数据 */
    public void startAfterCommit(ReviewTask task) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    startAsync(task);
                }
            });
        } else {
            startAsync(task);
        }
    }

    /** 手动触发或重试预审（重复预审用于验证等级一致性） */
    @Transactional
    public ReviewDetail startManually(Long contractId) {
        Contract contract = contractMapper.lock(contractId);
        dataScopeService.assertContractAccess(contract);
        if (!List.of(Consts.AI_REVIEWING, Consts.LEGAL_REVIEW).contains(contract.getStatus())) {
            throw BizException.conflict("当前阶段不可触发预审，合同状态：" + contract.getStatus());
        }
        ReviewTask latest = latestTask(contractId);
        if (latest != null && List.of(Consts.REVIEW_PENDING, Consts.REVIEW_RUNNING).contains(latest.getStatus())) {
            throw BizException.conflict("审查任务正在进行中");
        }
        if (latest != null && Consts.REVIEW_SUCCESS.equals(latest.getStatus())
                && sortedRisks(latest.getId()).stream().anyMatch(item -> item.getReviewResult() != null)) {
            throw BizException.conflict("已有人工复核意见，如需重新预审，请由法务编辑正文生成新版本");
        }
        if (latest != null && Consts.REVIEW_MANUAL.equals(latest.getStatus())) {
            throw BizException.conflict("预审已转人工审查，请由法务直接复核");
        }
        ContractVersion version = requireCurrentVersion(contract);
        // 每次尝试单独留痕，防止上一次的部分条款或风险污染本次结果。
        ReviewTask task = createTask(contractId, version.getId());
        if (latest != null && Consts.REVIEW_FAILED.equals(latest.getStatus())
                && latest.getVersionId().equals(version.getId())) {
            task.setRetryCount(latest.getRetryCount());
            taskMapper.updateById(task);
        }
        String from = contract.getStatus();
        contract.setStatus(Consts.AI_REVIEWING);
        contractMapper.updateById(contract);
        auditService.record(Consts.AUDIT_STATUS_CHANGE, "contract", contract.getId(),
                from + " -> " + Consts.AI_REVIEWING + "（触发预审）");
        startAfterCommit(task);
        return getDetail(contractId, null);
    }

    // ---------- 预审执行 ----------

    private void runReview(Long taskId) {
        ReviewTask task = taskMapper.selectById(taskId);
        if (task == null) {
            log.warn("审查任务不存在：{}", taskId);
            return;
        }
        Contract contract = contractMapper.selectById(task.getContractId());
        ContractVersion version = versionMapper.selectById(task.getVersionId());
        if (contract == null || version == null) {
            log.warn("审查任务 {} 关联的合同或版本不存在", taskId);
            task.setStatus(Consts.REVIEW_FAILED);
            task.setErrorMsg("关联的合同或版本不存在");
            task.setFinishedAt(LocalDateTime.now());
            taskMapper.updateById(task);
            return;
        }
        long start = System.currentTimeMillis();
        // 模型配置按用户隔离，异步线程拿不到 ThreadLocal，统一从任务的 owner_id 取
        Long ownerId = task.getOwnerId();
        task.setStatus(Consts.REVIEW_RUNNING);
        task.setStartedAt(LocalDateTime.now());
        task.setModelName(llmClient.available(ownerId) ? llmClient.modelName(ownerId) : null);
        taskMapper.updateById(task);
        try {
            List<ClauseUnit> units = splitter.split(version.getContent());
            Map<Integer, String> semanticStates = new LinkedHashMap<>();
            List<ClauseRule> enabledRules = ruleMapper.selectList(
                    new QueryWrapper<ClauseRule>().eq("enabled", 1));
            Map<Long, ClauseRule> ruleById = enabledRules.stream()
                    .collect(Collectors.toMap(ClauseRule::getId, r -> r, (a, b) -> a, LinkedHashMap::new));
            List<ClauseRule> ruleModeRules = enabledRules.stream()
                    .filter(r -> Consts.MATCH_RULE.equals(r.getMatchMode())).toList();
            List<ClauseRule> semanticRules = enabledRules.stream()
                    .filter(r -> Consts.MATCH_SEMANTIC.equals(r.getMatchMode())).toList();

            List<ElementExtractor.ElementResult> elements = new ArrayList<>(extractor.extract(units));
            List<RuleEngine.MatchedRule> matched = new ArrayList<>();

            boolean modelAvailable = llmClient.available(ownerId);
            if (modelAvailable) {
                List<String> sensitive = sensitiveValues(contract);
                Semaphore semaphore = new Semaphore(Math.max(1, props.getLlm().getClauseConcurrency()));
                List<CompletableFuture<ClauseModelResult>> futures = new ArrayList<>();
                for (ClauseUnit unit : units) {
                    try {
                        futures.add(CompletableFuture.supplyAsync(
                            () -> analyzeClause(ownerId, unit, semanticRules, ruleById, sensitive, semaphore),
                                clauseExecutor));
                    } catch (java.util.concurrent.RejectedExecutionException full) {
                        break;
                    }
                }
                // 给确定性比对和结果落库预留时间，单个模型请求超时不丢弃规则结果。
                long budget = Math.max(1L, props.getLlm().getTaskTimeoutSeconds() * 1000L
                        - 3000L - (System.currentTimeMillis() - start));
                try {
                    CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]))
                            .get(budget, TimeUnit.MILLISECONDS);
                } catch (TimeoutException | java.util.concurrent.ExecutionException e) {
                    log.warn("预审任务 {} 部分语义分析未完成，保留已完成结果", taskId);
                }
                for (CompletableFuture<ClauseModelResult> future : futures) {
                    if (!future.isDone() || future.isCompletedExceptionally()) {
                        future.cancel(true);
                        continue;
                    }
                    ClauseModelResult result = future.join();
                    elements.addAll(result.elements());
                    matched.addAll(result.matched());
                    semanticStates.put(result.unit().seq(), result.semanticStatus());
                }
            }
            for (ClauseUnit unit : units) {
                matched.addAll(ruleEngine.matchClauseRules(ruleModeRules, unit));
            }
            matched.addAll(ruleEngine.matchGroupAbsentRules(ruleModeRules, units));
            matched.addAll(ruleEngine.matchMissingRules(ruleModeRules, units));

            transactions.executeWithoutResult(status -> {
                for (ClauseUnit unit : units) {
                    ReviewClause clause = new ReviewClause();
                    clause.setReviewTaskId(taskId);
                    clause.setSeq(unit.seq());
                    clause.setClauseNo(unit.clauseNo());
                    clause.setClauseText(unit.text());
                    clause.setStartOffset(unit.startOffset());
                    clause.setEndOffset(unit.endOffset());
                    clause.setClauseType(unit.clauseType());
                    clause.setSemanticStatus(semanticStates.getOrDefault(unit.seq(),
                            modelAvailable ? Consts.SEMANTIC_FAILED : Consts.SEMANTIC_SKIPPED));
                    clauseMapper.insert(clause);
                }

                List<RiskItem> riskItems = new ArrayList<>();
                for (RuleEngine.MatchedRule hit : matched) {
                    RiskItem item = new RiskItem();
                    item.setReviewTaskId(taskId);
                    item.setClauseNo(hit.clauseNo());
                    item.setClauseText(hit.clauseText());
                    item.setRuleId(hit.rule().getId());
                    item.setRiskLevel(hit.rule().getRiskLevel());
                    item.setRiskDesc(hit.rule().getRiskDesc());
                    item.setSuggestion(hit.rule().getSuggestion());
                    // 法律依据随风险项落库快照：规则库后续调整依据不会改变历史审查结论的解释口径
                    item.setLegalBasis(hit.rule().getLegalBasis());
                    item.setBasisUrl(hit.rule().getSourceUrl());
                    riskItemMapper.insert(item);
                    riskItems.add(item);
                }

                Set<String> seen = new HashSet<>();
                for (ElementExtractor.ElementResult element : elements) {
                    String key = element.clauseNo() + "|" + element.elementType() + "|" + element.elementValue();
                    if (!seen.add(key)) {
                        continue;
                    }
                    ReviewElement entity = new ReviewElement();
                    entity.setReviewTaskId(taskId);
                    entity.setClauseNo(element.clauseNo());
                    entity.setElementType(element.elementType());
                    entity.setElementValue(element.elementValue());
                    entity.setSource(element.source());
                    elementMapper.insert(entity);
                }

                long elapsedSeconds = (System.currentTimeMillis() - start) / 1000;
                if (elapsedSeconds > props.getLlm().getTaskTimeoutSeconds()) {
                    throw new IllegalStateException("整份合同预审超时（耗时 " + elapsedSeconds + " 秒）");
                }

                int incomplete = countSemanticIncomplete(taskId);
                task.setStatus(Consts.REVIEW_SUCCESS);
                task.setSemanticAvailable(modelAvailable && incomplete == 0 ? 1 : 0);
                task.setFinishedAt(LocalDateTime.now());
                task.setErrorMsg(null);
                taskMapper.updateById(task);

                contract.setRiskLevel(maxLevel(riskItems));
                routeAfterReview(contract, version, riskItems, modelAvailable && incomplete == 0, incomplete);
            });
        } catch (Exception e) {
            log.warn("预审失败，合同 {}，原因：{}", contract.getId(), e.getMessage());
            transactions.executeWithoutResult(status -> handleFailure(task, contract, e));
        }
    }

    private ClauseModelResult analyzeClause(Long ownerId, ClauseUnit unit, List<ClauseRule> semanticRules,
                                            Map<Long, ClauseRule> ruleById, List<String> sensitive,
                                            Semaphore semaphore) {
        try {
            semaphore.acquire();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new ClauseModelResult(unit, List.of(), List.of(), Consts.SEMANTIC_FAILED);
        }
        try {
            List<ClauseRule> candidates = semanticRules.stream()
                    .filter(r -> Consts.CLAUSE_ANY.equals(r.getClauseType())
                            || r.getClauseType().equals(unit.clauseType()))
                    .toList();
            if (candidates.isEmpty()) {
                return new ClauseModelResult(unit, List.of(), List.of(), Consts.SEMANTIC_DONE);
            }
            MaskingService.Masked masked = maskingService.mask(unit.text(), sensitive);
            String json = llmClient.analyze(ownerId, masked.text(), candidates);
            ModelOutputValidator.ModelOutput output = validator.validateAndParse(json,
                    candidates.stream().map(ClauseRule::getId).collect(Collectors.toSet()));
            List<ElementExtractor.ElementResult> elements = output.elements().stream()
                    .map(e -> new ElementExtractor.ElementResult(unit.clauseNo(), e.elementType(),
                            maskingService.unmask(e.elementValue(), masked.mapping()), Consts.SOURCE_MODEL))
                    .toList();
            List<RuleEngine.MatchedRule> matched = output.matchedRuleIds().stream()
                    .filter(ruleById::containsKey)
                    .map(id -> new RuleEngine.MatchedRule(ruleById.get(id), unit.clauseNo(), unit.text()))
                    .toList();
            return new ClauseModelResult(unit, elements, matched, Consts.SEMANTIC_DONE);
        } catch (Exception e) {
            // 单条款模型调用或结构化校验失败：降级为规则比对，不静默丢弃
            log.warn("条款 {} 语义分析未完成：{}", unit.clauseNo(), e.getMessage());
            return new ClauseModelResult(unit, List.of(), List.of(), Consts.SEMANTIC_FAILED);
        } finally {
            semaphore.release();
        }
    }

    private void handleFailure(ReviewTask task, Contract contract, Exception e) {
        int retries = (task.getRetryCount() == null ? 0 : task.getRetryCount()) + 1;
        int maxRetry = configService.getInt("review.max_retry", 2);
        task.setRetryCount(retries);
        task.setFinishedAt(LocalDateTime.now());
        task.setErrorMsg(e instanceof BizException ? truncate(e.getMessage(), 900) : "预审未完成，请重试或联系管理员");
        if (retries > maxRetry) {
            contract.setRiskLevel(Consts.RISK_HIGH);
            task.setStatus(Consts.REVIEW_MANUAL);
            taskMapper.updateById(task);
            String from = contract.getStatus();
            contract.setStatus(Consts.LEGAL_REVIEW);
            contractMapper.updateById(contract);
            auditService.recordAs(null, Consts.AUDIT_STATUS_CHANGE, "contract", contract.getId(),
                    from + " -> " + Consts.LEGAL_REVIEW + "（预审重试 " + maxRetry + " 次仍失败，转人工审查）");
        } else {
            task.setStatus(Consts.REVIEW_FAILED);
            taskMapper.updateById(task);
        }
    }

    /** 预审完成后的路由：快速通道或法务复核 */
    private void routeAfterReview(Contract contract, ContractVersion version, List<RiskItem> riskItems,
                                  boolean modelAvailable, int incomplete) {
        String from = contract.getStatus();
        String to;
        if (modelAvailable && incomplete == 0 && fastChannelApplicable(contract, riskItems)) {
            approvalService.createInstance(contract, version.getId());
            to = Consts.APPROVING;
        } else {
            to = Consts.LEGAL_REVIEW;
        }
        contract.setStatus(to);
        contractMapper.updateById(contract);
        auditService.recordAs(null, Consts.AUDIT_STATUS_CHANGE, "contract", contract.getId(),
                from + " -> " + to + "（预审完成，语义分析" + (modelAvailable ? "已启用" : "不可用")
                        + "，未完成条款 " + incomplete + " 个）");
    }

    private boolean fastChannelApplicable(Contract contract, List<RiskItem> riskItems) {
        if (!configService.getBoolean("fast_channel.enabled", false)) {
            return false;
        }
        if (List.of(Consts.TYPE_CONFIDENTIAL, Consts.TYPE_LABOR, Consts.TYPE_FOREIGN)
                .contains(contract.getType())) {
            return false;
        }
        BigDecimal threshold = new BigDecimal(configService.getString("fast_channel.amount_threshold", "500000"));
        if (contract.getAmount() == null || contract.getAmount().compareTo(threshold) >= 0) {
            return false;
        }
        return riskItems.stream().allMatch(item -> Consts.RISK_LOW.equals(item.getRiskLevel()));
    }

    // ---------- 查询 ----------

    public ReviewTask latestTask(Long contractId) {
        return taskMapper.selectOne(new QueryWrapper<ReviewTask>()
                .eq("contract_id", contractId)
                .orderByDesc("id")
                .last("limit 1"));
    }

    public ReviewDetail getDetail(Long contractId, Integer versionNo) {
        Contract contract = requireContract(contractId);
        dataScopeService.assertContractAccess(contract);
        ReviewTask task;
        if (versionNo != null) {
            ContractVersion version = versionMapper.selectOne(new QueryWrapper<ContractVersion>()
                    .eq("contract_id", contractId).eq("version_no", versionNo));
            if (version == null) {
                throw BizException.notFound("合同版本不存在：" + versionNo);
            }
            task = taskMapper.selectOne(new QueryWrapper<ReviewTask>()
                    .eq("contract_id", contractId).eq("version_id", version.getId())
                    .orderByDesc("id").last("limit 1"));
        } else {
            task = latestTask(contractId);
            if (task != null && !task.getVersionId().equals(requireCurrentVersion(contract).getId())) {
                throw BizException.notFound("当前合同版本暂无审查记录");
            }
        }
        if (task == null) {
            throw BizException.notFound("该合同暂无审查记录");
        }
        ContractVersion version = versionMapper.selectById(task.getVersionId());
        List<ReviewClause> clauses = clauseMapper.selectList(new QueryWrapper<ReviewClause>()
                .eq("review_task_id", task.getId()).orderByAsc("seq"));
        List<ReviewElement> elements = elementMapper.selectList(new QueryWrapper<ReviewElement>()
                .eq("review_task_id", task.getId()).orderByAsc("id"));
        List<RiskItem> risks = sortedRisks(task.getId());
        Map<Long, String> ruleNames = ruleNameMap(risks);
        int incomplete = (int) clauses.stream()
                .filter(c -> !Consts.SEMANTIC_DONE.equals(c.getSemanticStatus()))
                .count();
        ReviewStats stats = stats(risks);
        return new ReviewDetail(task.getId(), contractId, task.getVersionId(),
                version == null ? null : version.getVersionNo(), task.getStatus(), task.getRetryCount(),
                task.getSemanticAvailable() != null && task.getSemanticAvailable() == 1, task.getModelName(),
                task.getErrorMsg(), DateUtils.format(task.getStartedAt()), DateUtils.format(task.getFinishedAt()),
                (int) clauses.stream().filter(c -> c.getClauseNo() != null && c.getClauseNo().startsWith("第")).count(),
                clauses.stream().map(this::toClauseVO).toList(),
                elements.stream().map(this::toElementVO).toList(),
                risks.stream().map(r -> toRiskVO(r, ruleNames)).toList(),
                stats, incomplete, semanticNotice(task, incomplete));
    }

    public String buildReport(Long contractId) {
        Contract contract = requireContract(contractId);
        dataScopeService.assertContractAccess(contract);
        ReviewTask task = latestTask(contractId);
        if (task == null) {
            throw BizException.notFound("该合同暂无审查记录");
        }
        if (!task.getVersionId().equals(requireCurrentVersion(contract).getId())
                || !Consts.REVIEW_SUCCESS.equals(task.getStatus())) {
            throw BizException.conflict("当前版本尚无完整的预审报告");
        }
        auditService.record(Consts.AUDIT_VIEW_CONTRACT, "contract", contractId, "下载审查报告");
        ContractVersion version = versionMapper.selectById(task.getVersionId());
        Party party = contract.getPartyId() == null ? null : partyMapper.selectById(contract.getPartyId());
        List<ReviewClause> clauses = clauseMapper.selectList(new QueryWrapper<ReviewClause>()
                .eq("review_task_id", task.getId()).orderByAsc("seq"));
        List<ReviewElement> elements = elementMapper.selectList(new QueryWrapper<ReviewElement>()
                .eq("review_task_id", task.getId()).orderByAsc("id"));
        List<RiskItem> risks = sortedRisks(task.getId());
        int incomplete = (int) clauses.stream()
                .filter(c -> !Consts.SEMANTIC_DONE.equals(c.getSemanticStatus()))
                .count();
        return reportBuilder.build(contract, party == null ? null : party.getName(), version, task, clauses,
                elements, risks, ruleNameMap(risks), stats(risks), incomplete, semanticNotice(task, incomplete));
    }

    /** 法务待复核队列 */
    public PageResult<PendingReviewVO> pendingQueue(int page, int size) {
        QueryWrapper<Contract> wrapper = new QueryWrapper<Contract>().eq("status", Consts.LEGAL_REVIEW);
        dataScopeService.applyScope(wrapper);
        wrapper.orderByAsc("updated_at");
        Page<Contract> result = contractMapper.selectPage(new Page<>(Math.max(1, page), Math.max(1, Math.min(200, size))), wrapper);
        List<PendingReviewVO> list = new ArrayList<>();
        for (Contract contract : result.getRecords()) {
            ReviewTask task = latestTask(contract.getId());
            if (task == null) {
                continue;
            }
            List<RiskItem> risks = riskItemMapper.selectList(new QueryWrapper<RiskItem>()
                    .eq("review_task_id", task.getId()));
            int unreviewed = (int) risks.stream().filter(r -> r.getReviewResult() == null).count();
            int high = (int) risks.stream().filter(r -> Consts.RISK_HIGH.equals(r.getRiskLevel())).count();
            list.add(new PendingReviewVO(contract.getId(), contract.getContractNo(), contract.getTitle(),
                    contract.getType(), contract.getAmount(), contract.getRiskLevel(), unreviewed, high,
                    orgService.userName(contract.getOwnerId()), DateUtils.format(contract.getUpdatedAt())));
        }
        return new PageResult<>(result.getTotal(), list);
    }

    // ---------- 人工复核 ----------

    @Transactional
    public RiskItemVO reviewRiskItem(Long riskItemId, RiskReviewRequest request) {
        RiskItem item = riskItemMapper.selectById(riskItemId);
        if (item == null) {
            throw BizException.notFound("风险项不存在：" + riskItemId);
        }
        ReviewTask task = taskMapper.selectById(item.getReviewTaskId());
        Contract contract = contractMapper.lock(task.getContractId());
        dataScopeService.assertContractAccess(contract);
        if (!Consts.LEGAL_REVIEW.equals(contract.getStatus())) {
            throw BizException.conflict("当前不在法务复核阶段，无法复核风险项");
        }
        ReviewTask latest = latestTask(contract.getId());
        if (latest == null || !latest.getId().equals(task.getId())) {
            throw BizException.conflict("仅可复核最新一次审查的风险项");
        }
        String result = request.reviewResult();
        if (!List.of(Consts.REVIEW_ACCEPTED, Consts.REVIEW_MODIFIED, Consts.REVIEW_REJECTED).contains(result)) {
            throw BizException.badRequest("复核结论必须为 ACCEPTED、MODIFIED 或 REJECTED");
        }
        if (Consts.REVIEW_REJECTED.equals(result)
                && (request.rejectReason() == null || request.rejectReason().isBlank())) {
            throw BizException.badRequest("驳回必须填写理由");
        }
        if (Consts.REVIEW_MODIFIED.equals(result)
                && (request.modifiedText() == null || request.modifiedText().isBlank())) {
            throw BizException.badRequest("修改必须填写修改后的条款文本");
        }
        item.setReviewResult(result);
        item.setRejectReason(Consts.REVIEW_REJECTED.equals(result) ? request.rejectReason() : null);
        item.setModifiedText(Consts.REVIEW_MODIFIED.equals(result) ? request.modifiedText() : null);
        item.setReviewerId(UserContextHolder.require().getUserId());
        item.setReviewedAt(LocalDateTime.now());
        riskItemMapper.updateById(item);

        negativeSampleMapper.delete(new QueryWrapper<RuleNegativeSample>().eq("risk_item_id", item.getId()));
        if (Consts.REVIEW_REJECTED.equals(result) || Consts.REVIEW_MODIFIED.equals(result)) {
            RuleNegativeSample sample = new RuleNegativeSample();
            sample.setRuleId(item.getRuleId());
            sample.setRiskItemId(item.getId());
            sample.setClauseText(item.getClauseText());
            sample.setRejectReason(item.getRejectReason());
            sample.setModifiedText(item.getModifiedText());
            sample.setCreatedBy(item.getReviewerId());
            negativeSampleMapper.insert(sample);
        }
        auditService.record(Consts.AUDIT_RISK_REVIEW, "risk_item", item.getId(),
                "复核结论：" + result + "（合同 " + contract.getContractNo() + "）");
        return toRiskVO(item, ruleNameMap(List.of(item)));
    }

    public ReviewStats stats(List<RiskItem> risks) {
        int total = risks.size();
        int accepted = (int) risks.stream().filter(r -> Consts.REVIEW_ACCEPTED.equals(r.getReviewResult())).count();
        int modified = (int) risks.stream().filter(r -> Consts.REVIEW_MODIFIED.equals(r.getReviewResult())).count();
        int rejected = (int) risks.stream().filter(r -> Consts.REVIEW_REJECTED.equals(r.getReviewResult())).count();
        int reviewed = accepted + modified + rejected;
        double adoptionRate = reviewed == 0 ? 0d : (double) accepted / reviewed;
        return new ReviewStats(total, reviewed, accepted, modified, rejected, adoptionRate);
    }

    public List<RiskItem> sortedRisks(Long taskId) {
        List<RiskItem> risks = riskItemMapper.selectList(new QueryWrapper<RiskItem>()
                .eq("review_task_id", taskId));
        return risks.stream()
                .sorted(Comparator.comparingInt((RiskItem r) -> levelRank(r.getRiskLevel()))
                        .thenComparing(RiskItem::getId))
                .toList();
    }

    public List<RiskItem> risksOfLatestTask(Long contractId) {
        ReviewTask task = latestTask(contractId);
        return task == null ? List.of() : sortedRisks(task.getId());
    }

    // ---------- 内部工具 ----------

    private String semanticNotice(ReviewTask task, int incomplete) {
        boolean available = task.getSemanticAvailable() != null && task.getSemanticAvailable() == 1;
        if (Consts.REVIEW_MANUAL.equals(task.getStatus())) return "预审失败，已转人工审查，请法务主管核对全文并记录结论。";
        if (!available) {
            return "语义分析不可用：模型服务未配置或调用失败，本次审查已降级为规则审查，语义类条款未识别。";
        }
        if (incomplete > 0) {
            return "共 " + incomplete + " 个条款语义分析未完成，已降级为规则比对。";
        }
        return null;
    }

    private List<String> sensitiveValues(Contract contract) {
        List<String> values = new ArrayList<>();
        Party party = contract.getPartyId() == null ? null : partyMapper.selectById(contract.getPartyId());
        if (party != null) {
            values.add(party.getName());
            values.add(party.getContact());
        }
        return values;
    }

    private ContractVersion requireCurrentVersion(Contract contract) {
        ContractVersion version = versionMapper.selectOne(new QueryWrapper<ContractVersion>()
                .eq("contract_id", contract.getId())
                .eq("version_no", contract.getCurrentVersion()));
        if (version == null) {
            throw BizException.notFound("合同版本不存在：" + contract.getCurrentVersion());
        }
        return version;
    }

    private Contract requireContract(Long contractId) {
        Contract contract = contractMapper.selectById(contractId);
        if (contract == null) {
            throw BizException.notFound("合同不存在：" + contractId);
        }
        return contract;
    }

    private String maxLevel(List<RiskItem> riskItems) {
        String max = Consts.RISK_NONE;
        for (RiskItem item : riskItems) {
            if (levelRank(item.getRiskLevel()) < levelRank(max)) {
                max = item.getRiskLevel();
            }
        }
        return max;
    }

    private int levelRank(String level) {
        if (Consts.RISK_HIGH.equals(level)) {
            return 0;
        }
        if (Consts.RISK_MEDIUM.equals(level)) {
            return 1;
        }
        if (Consts.RISK_LOW.equals(level)) {
            return 2;
        }
        return 3;
    }

    private int countSemanticIncomplete(Long taskId) {
        Long count = clauseMapper.selectCount(new QueryWrapper<ReviewClause>()
                .eq("review_task_id", taskId)
                .ne("semantic_status", Consts.SEMANTIC_DONE));
        return count == null ? 0 : count.intValue();
    }

    private Map<Long, String> ruleNameMap(List<RiskItem> risks) {
        Set<Long> ids = risks.stream().map(RiskItem::getRuleId).collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Map.of();
        }
        return ruleMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(ClauseRule::getId, ClauseRule::getRuleName, (a, b) -> a));
    }

    private ClauseVO toClauseVO(ReviewClause clause) {
        return new ClauseVO(clause.getSeq(), clause.getClauseNo(), clause.getClauseText(), clause.getStartOffset(),
                clause.getEndOffset(), clause.getClauseType(), clause.getSemanticStatus());
    }

    private ElementVO toElementVO(ReviewElement element) {
        return new ElementVO(element.getClauseNo(), element.getElementType(), element.getElementValue(),
                element.getSource());
    }

    private RiskItemVO toRiskVO(RiskItem item, Map<Long, String> ruleNames) {
        return new RiskItemVO(item.getId(), item.getClauseNo(), item.getClauseText(), item.getRuleId(),
                ruleNames.get(item.getRuleId()), item.getRiskLevel(), item.getRiskDesc(), item.getSuggestion(),
                item.getReviewResult(), item.getModifiedText(), orgService.userName(item.getReviewerId()),
                item.getRejectReason(), DateUtils.format(item.getReviewedAt()),
                item.getLegalBasis(), item.getBasisUrl());
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() > max ? value.substring(0, max) : value;
    }
}
