package com.aiclm.service;

import com.aiclm.common.AuditService;
import com.aiclm.common.BizException;
import com.aiclm.common.Consts;
import com.aiclm.common.DateUtils;
import com.aiclm.common.FieldIssue;
import com.aiclm.common.JsonUtils;
import com.aiclm.common.PageResult;
import com.aiclm.common.Perms;
import com.aiclm.common.UserContextHolder;
import com.aiclm.dto.ContractDtos.AcceptancePlanItem;
import com.aiclm.dto.ContractDtos.ContractDetail;
import com.aiclm.dto.ContractDtos.ContractElements;
import com.aiclm.dto.ContractDtos.ContractListItem;
import com.aiclm.dto.ContractDtos.ContractQuery;
import com.aiclm.dto.ContractDtos.CreateContractRequest;
import com.aiclm.dto.ContractDtos.DeliveryPlanItem;
import com.aiclm.dto.ContractDtos.PaymentPlanItem;
import com.aiclm.dto.ContractDtos.UpdateContractRequest;
import com.aiclm.dto.ContractDtos.VersionVO;
import com.aiclm.dto.PerformanceDtos.ChangeRequest;
import com.aiclm.dto.PerformanceDtos.ChangeVO;
import com.aiclm.dto.PerformanceDtos.ContentUpdateRequest;
import com.aiclm.dto.PerformanceDtos.LedgerQuery;
import com.aiclm.dto.PerformanceDtos.NodeCreateRequest;
import com.aiclm.dto.PerformanceDtos.SealRequest;
import com.aiclm.dto.PerformanceDtos.SignCallbackRequest;
import com.aiclm.dto.PerformanceDtos.SignRequest;
import com.aiclm.dto.PerformanceDtos.TerminateRequest;
import com.aiclm.entity.Contract;
import com.aiclm.entity.ContractAttachment;
import com.aiclm.entity.ContractChange;
import com.aiclm.entity.ContractVersion;
import com.aiclm.entity.Party;
import com.aiclm.entity.PerformanceNode;
import com.aiclm.entity.ReviewTask;
import com.aiclm.entity.RiskItem;
import com.aiclm.entity.SysDept;
import com.aiclm.entity.SysUser;
import com.aiclm.entity.Template;
import com.aiclm.mapper.ContractAttachmentMapper;
import com.aiclm.mapper.ContractChangeMapper;
import com.aiclm.mapper.ContractMapper;
import com.aiclm.mapper.ContractVersionMapper;
import com.aiclm.mapper.PartyMapper;
import com.aiclm.mapper.SysDeptMapper;
import com.aiclm.mapper.TemplateMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 合同管理模块：合同主数据、版本、状态机、要素校验、归档锁定与检索导出
 */
@Service
@RequiredArgsConstructor
public class ContractService {

    private final ContractMapper contractMapper;
    private final ContractVersionMapper versionMapper;
    private final ContractChangeMapper changeMapper;
    private final ContractAttachmentMapper attachmentMapper;
    private final PartyMapper partyMapper;
    private final TemplateMapper templateMapper;
    private final SysDeptMapper deptMapper;
    private final OrgService orgService;
    private final ReviewService reviewService;
    private final ApprovalService approvalService;
    private final PerformanceService performanceService;
    private final DataScopeService dataScopeService;
    private final ConfigService configService;
    private final AuditService auditService;
    private final PasswordEncoder passwordEncoder;

    // ---------- 起草与修改 ----------

    public List<com.aiclm.dto.ContractDtos.PartyOption> parties() {
        return partyMapper.selectList(new QueryWrapper<Party>().orderByAsc("id")).stream()
                .map(p -> new com.aiclm.dto.ContractDtos.PartyOption(p.getId(), p.getName(),
                        Integer.valueOf(1).equals(p.getBlacklistFlag())))
                .toList();
    }

    @Transactional
    public ContractDetail create(CreateContractRequest request) {
        Party party = requireParty(request.partyId());
        Template template = null;
        if (request.templateId() != null) {
            template = templateMapper.selectById(request.templateId());
            if (template == null) {
                throw BizException.notFound("模板不存在：" + request.templateId());
            }
            if (!"ENABLED".equals(template.getStatus())) {
                throw BizException.badRequest("模板已停用：" + template.getName());
            }
        }
        Contract contract = new Contract();
        contract.setTitle(request.title());
        contract.setType(request.type());
        contract.setAmount(request.amount() == null ? BigDecimal.ZERO : request.amount());
        contract.setPartyId(party.getId());
        contract.setStatus(Consts.DRAFT);
        contract.setCurrentVersion(1);
        contract.setOwnerId(UserContextHolder.require().getUserId());
        contract.setDeptId(UserContextHolder.require().getDeptId());
        contract.setStartDate(DateUtils.parseDate(request.startDate(), "startDate"));
        contract.setExpireDate(DateUtils.parseDate(request.expireDate(), "expireDate"));
        contract.setElements(JsonUtils.toJson(request.elements() == null ? emptyElements() : request.elements()));
        contract.setPerformanceAbnormal(0);
        contract.setContractNo("DRAFT-" + java.util.UUID.randomUUID());
        contractMapper.insert(contract);
        contract.setContractNo(generateContractNo(contract.getId()));
        contractMapper.updateById(contract);

        String content;
        if (template != null) {
            content = render(template.getContent(), buildRenderMap(contract, request.elements(), party));
        } else {
            if (request.content() == null || request.content().isBlank()) {
                throw BizException.badRequest("未选择模板时必须提供合同正文文本");
            }
            content = request.content();
        }
        ContractVersion version = new ContractVersion();
        version.setContractId(contract.getId());
        version.setVersionNo(1);
        version.setContent(content);
        version.setTemplateId(template == null ? null : template.getId());
        version.setFrozen(0);
        version.setCreatedBy(contract.getOwnerId());
        versionMapper.insert(version);

        auditService.record(Consts.AUDIT_EDIT, "contract", contract.getId(),
                "创建合同草稿：" + contract.getContractNo());
        return getDetail(contract.getId());
    }

    @Transactional
    public ContractDetail update(Long id, UpdateContractRequest request) {
        Contract contract = contractMapper.lock(id);
        dataScopeService.assertContractAccess(contract);
        assertOwner(contract);
        assertEditable(contract);

        Party party = requireParty(request.partyId() == null ? contract.getPartyId() : request.partyId());
        if (request.title() != null) {
            contract.setTitle(request.title());
        }
        if (request.type() != null) {
            contract.setType(request.type());
        }
        if (request.partyId() != null) {
            contract.setPartyId(party.getId());
        }
        if (request.amount() != null) {
            contract.setAmount(request.amount());
        }
        if (request.startDate() != null) {
            contract.setStartDate(DateUtils.parseDate(request.startDate(), "startDate"));
        }
        if (request.expireDate() != null) {
            contract.setExpireDate(DateUtils.parseDate(request.expireDate(), "expireDate"));
        }
        ContractElements elements = request.elements() != null ? request.elements() : parseElements(contract);
        contract.setElements(JsonUtils.toJson(elements));

        ContractVersion current = requireCurrentVersion(contract);
        Long templateId = request.templateId() != null ? request.templateId()
                : request.content() != null ? null : current.getTemplateId();
        if (templateId == null && request.content() != null && request.content().isBlank()) {
            throw BizException.badRequest("合同正文不能为空");
        }
        Template template = templateId == null ? null : templateMapper.selectById(templateId);
        if (templateId != null && (template == null || (!templateId.equals(current.getTemplateId())
                && !"ENABLED".equals(template.getStatus())))) {
            throw BizException.badRequest("模板不存在或已停用");
        }
        String content;
        if (template != null) {
            content = render(template.getContent(), buildRenderMap(contract, elements, party));
        } else if (request.content() != null && !request.content().isBlank()) {
            content = request.content();
        } else {
            content = current.getContent();
        }

        if (current.getFrozen() != null && current.getFrozen() == 1) {
            // 已冻结版本不可修改，后续修改形成新版本
            ContractVersion next = new ContractVersion();
            next.setContractId(contract.getId());
            next.setVersionNo(contract.getCurrentVersion() + 1);
            next.setContent(content);
            next.setTemplateId(templateId);
            next.setFrozen(0);
            next.setCreatedBy(UserContextHolder.require().getUserId());
            versionMapper.insert(next);
            contract.setCurrentVersion(next.getVersionNo());
        } else {
            current.setContent(content);
            current.setTemplateId(templateId);
            versionMapper.updateById(current);
        }
        contractMapper.updateById(contract);
        auditService.record(Consts.AUDIT_EDIT, "contract", contract.getId(),
                "修改合同草稿：" + contract.getContractNo());
        return getDetail(id);
    }

    /** 法务直接编辑条款：形成新版本并重新触发机器预审 */
    @Transactional
    public ContractDetail updateContentByLegal(Long id, ContentUpdateRequest request) {
        Contract contract = contractMapper.lock(id);
        dataScopeService.assertContractAccess(contract);
        if (!Consts.LEGAL_REVIEW.equals(contract.getStatus())) {
            throw BizException.conflict("仅法务复核阶段可编辑条款");
        }
        ContractVersion current = requireCurrentVersion(contract);
        ContractVersion next = new ContractVersion();
        next.setContractId(contract.getId());
        next.setVersionNo(contract.getCurrentVersion() + 1);
        if (!TemplateService.extractPlaceholders(request.content()).isEmpty()) {
            throw BizException.badRequest("请替换正文中的全部占位符");
        }
        next.setContent(request.content());
        next.setTemplateId(current.getTemplateId());
        next.setFrozen(1);
        next.setCreatedBy(UserContextHolder.require().getUserId());
        versionMapper.insert(next);

        String from = contract.getStatus();
        contract.setCurrentVersion(next.getVersionNo());
        contract.setStatus(Consts.AI_REVIEWING);
        contractMapper.updateById(contract);
        auditService.record(Consts.AUDIT_EDIT, "contract", contract.getId(),
                "法务编辑条款，生成版本 v" + next.getVersionNo());
        auditService.record(Consts.AUDIT_STATUS_CHANGE, "contract", contract.getId(),
                from + " -> " + Consts.AI_REVIEWING + "（条款编辑后重新预审）");
        ReviewTask task = reviewService.createTask(contract.getId(), next.getId());
        reviewService.startAfterCommit(task);
        return getDetail(id);
    }

    // ---------- 提交预审与要素校验 ----------

    @Transactional
    public ContractDetail submit(Long id) {
        Contract contract = contractMapper.lock(id);
        dataScopeService.assertContractAccess(contract);
        assertOwner(contract);
        if (!Consts.DRAFT.equals(contract.getStatus())) {
            throw BizException.conflict("当前状态不可提交预审：" + contract.getStatus());
        }
        ContractVersion version = requireCurrentVersion(contract);
        List<FieldIssue> issues = validate(contract, version);
        if (!issues.isEmpty()) {
            throw BizException.validation(issues);
        }
        if (Integer.valueOf(1).equals(version.getFrozen())) {
            throw BizException.conflict("合同已被退回，请编辑并保存新版本后再提交");
        }
        version.setFrozen(1);
        versionMapper.updateById(version);

        String from = contract.getStatus();
        contract.setStatus(Consts.AI_REVIEWING);
        contractMapper.updateById(contract);
        auditService.record(Consts.AUDIT_STATUS_CHANGE, "contract", contract.getId(),
                from + " -> " + Consts.AI_REVIEWING + "（提交预审，冻结版本 v" + version.getVersionNo() + "）");
        ReviewTask task = reviewService.createTask(contract.getId(), version.getId());
        reviewService.startAfterCommit(task);
        return getDetail(id);
    }

    /** 要素校验：必备要素非空、金额大于零、起止日期先后、付款比例合计 100%、相对方存在且非黑名单 */
    private void validateDueDate(List<FieldIssue> issues, String field, String name, String date) {
        try {
            if (DateUtils.parseDate(date, field) == null) {
                issues.add(new FieldIssue(field, name + "约定日期不能为空"));
            }
        } catch (BizException ex) {
            issues.add(new FieldIssue(field, name + "日期无效，请检查年月日"));
        }
    }

    public List<FieldIssue> validate(Contract contract, ContractVersion version) {
        List<FieldIssue> issues = new ArrayList<>();
        if (contract.getTitle() == null || contract.getTitle().isBlank()) {
            issues.add(new FieldIssue("title", "合同标题不能为空"));
        }
        Party party = contract.getPartyId() == null ? null : partyMapper.selectById(contract.getPartyId());
        if (party == null) {
            issues.add(new FieldIssue("partyId", "相对方不存在"));
        } else if (party.getBlacklistFlag() != null && party.getBlacklistFlag() == 1) {
            issues.add(new FieldIssue("partyId", "相对方已被列入黑名单，请联系法务解除"));
        }

        Template template = version.getTemplateId() == null ? null
                : templateMapper.selectById(version.getTemplateId());
        List<String> placeholders = template == null ? List.of() : parsePlaceholders(template);
        ContractElements elements = parseElements(contract);

        boolean amountRequired = template == null || placeholders.contains("合同金额");
        boolean paymentRequired = template == null || placeholders.contains("付款计划");
        boolean datesRequired = template == null || placeholders.contains("履行起始日")
                || placeholders.contains("履行终止日");

        if (template != null && !template.getCategory().equals(contract.getType())) {
            issues.add(new FieldIssue("type", "合同类型应与所选模板一致"));
        }
        if (!Set.of(Consts.TYPE_PURCHASE, Consts.TYPE_SALES, Consts.TYPE_SERVICE, Consts.TYPE_LEASE,
                Consts.TYPE_CONFIDENTIAL, Consts.TYPE_LABOR, Consts.TYPE_FOREIGN).contains(contract.getType())) {
            issues.add(new FieldIssue("type", "请选择有效合同类型"));
        }
        if (amountRequired && (contract.getAmount() == null
                || contract.getAmount().compareTo(BigDecimal.ZERO) <= 0)) {
            issues.add(new FieldIssue("amount", "合同金额必须大于零"));
        }
        if (datesRequired) {
            if (contract.getStartDate() == null) {
                issues.add(new FieldIssue("startDate", "履行起始日不能为空"));
            }
            if (contract.getExpireDate() == null) {
                issues.add(new FieldIssue("expireDate", "履行终止日不能为空"));
            }
        }
        if (contract.getStartDate() != null && contract.getExpireDate() != null
                && contract.getStartDate().isAfter(contract.getExpireDate())) {
            issues.add(new FieldIssue("expireDate", "履行终止日不能早于履行起始日"));
        }

        Map<String, String> renderMap = buildRenderMap(contract, elements, party);
        for (String placeholder : placeholders) {
            String value = renderMap.get(placeholder);
            if (value == null || value.isBlank()) {
                issues.add(new FieldIssue("elements." + placeholder, "必备要素未填写：" + placeholder));
            }
        }

        if (paymentRequired || (elements.paymentPlan() != null && !elements.paymentPlan().isEmpty())) {
            List<PaymentPlanItem> plan = elements.paymentPlan();
            if (plan == null || plan.isEmpty()) {
                issues.add(new FieldIssue("paymentPlan", "付款计划不能为空"));
            } else {
                BigDecimal total = BigDecimal.ZERO;
                for (int i = 0; i < plan.size(); i++) {
                    PaymentPlanItem item = plan.get(i);
                    if (item.ratio() == null || item.ratio().compareTo(BigDecimal.ZERO) <= 0) {
                        issues.add(new FieldIssue("paymentPlan[" + i + "].ratio", "付款比例必须大于零"));
                    } else {
                        total = total.add(item.ratio());
                    }
                    validateDueDate(issues, "paymentPlan[" + i + "].dueDate", "付款", item.dueDate());
                }
                if (total.compareTo(new BigDecimal("100")) != 0) {
                    issues.add(new FieldIssue("paymentPlan",
                            "付款比例合计必须等于 100%，当前为 " + total.toPlainString() + "%"));
                }
            }
        }
        if (elements.deliveryPlan() != null) {
            for (int i = 0; i < elements.deliveryPlan().size(); i++) {
                DeliveryPlanItem item = elements.deliveryPlan().get(i);
                validateDueDate(issues, "deliveryPlan[" + i + "].dueDate", "交付", item.dueDate());
            }
        }
        if (elements.acceptancePlan() != null) {
            for (int i = 0; i < elements.acceptancePlan().size(); i++) {
                AcceptancePlanItem item = elements.acceptancePlan().get(i);
                validateDueDate(issues, "acceptancePlan[" + i + "].dueDate", "验收", item.dueDate());
            }
        }

        List<String> remaining = TemplateService.extractPlaceholders(version.getContent());
        if (!remaining.isEmpty()) {
            issues.add(new FieldIssue("content", "正文存在未替换的占位符：" + String.join("、", remaining)));
        }
        return issues;
    }

    // ---------- 法务复核通过 ----------

    @Transactional
    public ContractDetail reviewPass(Long id, String riskAcceptNote) {
        Contract contract = contractMapper.lock(id);
        dataScopeService.assertContractAccess(contract);
        if (!Consts.LEGAL_REVIEW.equals(contract.getStatus())) {
            throw BizException.conflict("当前不在法务复核阶段");
        }
        ReviewTask latest = reviewService.latestTask(id);
        if (latest == null || !List.of(Consts.REVIEW_SUCCESS, Consts.REVIEW_MANUAL).contains(latest.getStatus())
                || !requireCurrentVersion(contract).getId().equals(latest.getVersionId())) {
            throw BizException.conflict("预审尚未完成，无法通过复核");
        }
        List<RiskItem> risks = reviewService.sortedRisks(latest.getId());
        if (risks.stream().anyMatch(r -> r.getReviewResult() == null)) {
            throw BizException.conflict("存在未复核的风险项，请先完成全部风险项复核");
        }
        // 复核意见不会修改冻结正文。只有新版本重审才能确认原高风险已消除。
        boolean highRiskRemains = Consts.REVIEW_MANUAL.equals(latest.getStatus())
                || risks.stream().anyMatch(r -> Consts.RISK_HIGH.equals(r.getRiskLevel()));
        if (highRiskRemains) {
            if (!UserContextHolder.require().hasRole("LEGAL_DIRECTOR")) {
                throw BizException.forbidden("高风险或转人工审查的合同需法务主管确认并填写说明");
            }
            if (riskAcceptNote == null || riskAcceptNote.isBlank()) {
                throw BizException.badRequest("带风险通过必须填写风险接受说明");
            }
            contract.setRiskAcceptNote(riskAcceptNote);
            contract.setRiskAcceptBy(UserContextHolder.require().getUserId());
            contract.setRiskAcceptAt(LocalDateTime.now());
        }
        ContractVersion version = requireCurrentVersion(contract);
        approvalService.createInstance(contract, version.getId());
        String from = contract.getStatus();
        contract.setStatus(Consts.APPROVING);
        contractMapper.updateById(contract);
        auditService.record(Consts.AUDIT_STATUS_CHANGE, "contract", contract.getId(),
                from + " -> " + Consts.APPROVING + "（法务复核通过" + (highRiskRemains ? "，带风险通过" : "") + "）");
        return getDetail(id);
    }

    // ---------- 用印与签署 ----------

    @Transactional
    public ContractDetail seal(Long id, SealRequest request) {
        Contract contract = contractMapper.lock(id);
        dataScopeService.assertContractAccess(contract);
        assertOwner(contract);
        if (!Consts.SIGNING.equals(contract.getStatus())) {
            throw BizException.conflict("当前状态不可用印登记：" + contract.getStatus());
        }
        verifyOperationPassword(request.operationPassword());
        contract.setSealType(request.sealType());
        contract.setSealCount(request.sealCount());
        contract.setSealUserId(UserContextHolder.require().getUserId());
        contract.setSealTime(request.sealTime() == null || request.sealTime().isBlank()
                ? LocalDateTime.now() : DateUtils.parseDateTime(request.sealTime(), "sealTime"));
        contract.setSealPaperLocation(request.paperLocation());
        contractMapper.updateById(contract);
        auditService.record(Consts.AUDIT_SEAL, "contract", contract.getId(),
                "用印登记：" + request.sealType() + "，" + request.sealCount() + " 份");
        tryActivate(contract);
        return getDetail(id);
    }

    @Transactional
    public ContractDetail sign(Long id, SignRequest request) {
        Contract contract = contractMapper.lock(id);
        dataScopeService.assertContractAccess(contract);
        assertOwner(contract);
        if (!Consts.SIGNING.equals(contract.getStatus())) {
            throw BizException.conflict("当前状态不可登记签署：" + contract.getStatus());
        }
        if (request.attachmentId() != null) {
            ContractAttachment attachment = attachmentMapper.selectById(request.attachmentId());
            if (attachment == null || !attachment.getContractId().equals(contract.getId())) {
                throw BizException.badRequest("签署完成件不属于该合同");
            }
            attachment.setCategory(Consts.SIGNED_FILE);
            attachmentMapper.updateById(attachment);
        }
        contract.setSignDate(DateUtils.parseDate(request.signDate(), "signDate"));
        contractMapper.updateById(contract);
        auditService.record(Consts.AUDIT_EDIT, "contract", contract.getId(),
                "手工登记签署完成，签署日期：" + request.signDate());
        tryActivate(contract);
        return getDetail(id);
    }

    /** 第三方签署平台回写签署完成状态 */
    @Transactional
    public ContractDetail signCallback(Long id, SignCallbackRequest request) {
        Contract contract = contractMapper.lock(id);
        dataScopeService.assertContractAccess(contract);
        if (!"FAILED".equalsIgnoreCase(request.status()) && (!"SUCCESS".equalsIgnoreCase(request.status())
                || request.signDate() == null || request.signDate().isBlank())) {
            throw BizException.badRequest("请提供有效的签署结果及日期");
        }
        assertOwner(contract);
        if (!Consts.SIGNING.equals(contract.getStatus())) {
            throw BizException.conflict("当前状态不可回写签署结果：" + contract.getStatus());
        }
        if ("FAILED".equalsIgnoreCase(request.status())) {
            auditService.record(Consts.AUDIT_EDIT, "contract", contract.getId(),
                    "签署平台回写签署失败：" + request.fileUrl());
            return getDetail(id);
        }
        if (request.attachmentId() == null) {
            throw BizException.badRequest("签署回写需先上传签署完成件并提供附件编号");
        }
        return sign(id, new SignRequest(request.signDate(), request.attachmentId()));
    }

    /** 用印登记与签署回写均完成后合同生效，自动生成履约节点计划 */
    private void tryActivate(Contract contract) {
        if (!Consts.SIGNING.equals(contract.getStatus())
                || contract.getSealUserId() == null || contract.getSignDate() == null) {
            return;
        }
        String from = contract.getStatus();
        contract.setEffectiveDate(contract.getSignDate());
        contract.setStatus(Consts.PERFORMING);
        contractMapper.updateById(contract);
        performanceService.generateNodes(contract);
        auditService.record(Consts.AUDIT_STATUS_CHANGE, "contract", contract.getId(),
                from + " -> " + Consts.PERFORMING + "（合同生效，生效日 " + DateUtils.format(contract.getSignDate()) + "）");
    }

    // ---------- 履约完成、归档、变更与终止 ----------

    @Transactional
    public ContractDetail archive(Long id) {
        Contract contract = contractMapper.lock(id);
        dataScopeService.assertContractAccess(contract);
        assertOwner(contract);
        if (!Consts.PERFORMING.equals(contract.getStatus())) {
            throw BizException.conflict("当前状态不可归档：" + contract.getStatus());
        }
        List<PerformanceNode> nodes = performanceService.listByContract(contract.getId());
        boolean allDone = nodes.stream().allMatch(n -> !Consts.PERF_PENDING.equals(n.getStatus()));
        if (!allDone) {
            throw BizException.conflict("存在未完成的履约节点，无法归档");
        }
        String from = contract.getStatus();
        contract.setStatus(Consts.ARCHIVED);
        contract.setArchivedAt(LocalDateTime.now());
        contractMapper.updateById(contract);
        auditService.record(Consts.AUDIT_STATUS_CHANGE, "contract", contract.getId(),
                from + " -> " + Consts.ARCHIVED + "（归档确认，正文与附件锁定为只读）");
        return getDetail(id);
    }

    @Transactional
    public ContractDetail terminate(Long id, TerminateRequest request) {
        Contract contract = contractMapper.lock(id);
        dataScopeService.assertContractAccess(contract);
        if (!Consts.PERFORMING.equals(contract.getStatus())) {
            throw BizException.conflict("仅履约中的合同可登记终止：" + contract.getStatus());
        }
        ContractChange change = new ContractChange();
        change.setContractId(contract.getId());
        change.setChangeType(Consts.CHANGE_TERMINATION);
        change.setTitle(request.title());
        change.setContent(request.content());
        change.setCreatedBy(UserContextHolder.require().getUserId());
        changeMapper.insert(change);

        performanceService.cancelPendingNodes(contract.getId());
        String from = contract.getStatus();
        contract.setStatus(Consts.TERMINATED);
        contractMapper.updateById(contract);
        auditService.record(Consts.AUDIT_STATUS_CHANGE, "contract", contract.getId(),
                from + " -> " + Consts.TERMINATED + "（登记终止协议，剩余节点作废）");
        return getDetail(id);
    }

    @Transactional
    public ContractDetail createChange(Long id, ChangeRequest request) {
        Contract contract = contractMapper.lock(id);
        dataScopeService.assertContractAccess(contract);
        boolean archived = Consts.ARCHIVED.equals(contract.getStatus());
        if (!archived && !Consts.PERFORMING.equals(contract.getStatus())) {
            throw BizException.conflict("当前合同状态不可登记变更");
        }
        boolean addsNodes = request.newNodes() != null && !request.newNodes().isEmpty();
        if (archived && (request.amount() != null || request.expireDate() != null || addsNodes)) {
            throw BizException.conflict("已归档合同仅可追加记录，不能修改原合同或履约计划");
        }
        if (!archived && ((Consts.CHANGE_AMOUNT.equals(request.changeType()) && request.amount() == null)
                || (Consts.CHANGE_TERM.equals(request.changeType()) && request.expireDate() == null)
                || (Consts.CHANGE_NODE.equals(request.changeType()) && !addsNodes))) {
            throw BizException.badRequest("请填写对应的金额、期限或新增节点");
        }
        if ((archived || Consts.CHANGE_SUPPLEMENT.equals(request.changeType()))
                && (request.content() == null || request.content().isBlank())) {
            throw BizException.badRequest("请填写变更内容");
        }
        ContractChange change = new ContractChange();
        change.setContractId(contract.getId());
        change.setChangeType(request.changeType());
        change.setTitle(request.title());
        change.setContent(request.content());
        change.setAmountBefore(contract.getAmount());
        change.setExpireBefore(contract.getExpireDate());
        change.setCreatedBy(UserContextHolder.require().getUserId());
        if (request.amount() != null) {
            contract.setAmount(request.amount());
            change.setAmountAfter(request.amount());
        }
        if (request.expireDate() != null) {
            contract.setExpireDate(DateUtils.parseDate(request.expireDate(), "expireDate"));
            if (contract.getExpireDate() == null || (contract.getStartDate() != null
                    && contract.getExpireDate().isBefore(contract.getStartDate()))) {
                throw BizException.badRequest("变更后的履行终止日无效");
            }
            change.setExpireAfter(contract.getExpireDate());
        }
        changeMapper.insert(change);
        if (!archived) {
            contractMapper.updateById(contract);
            performanceService.applyChange(contract, request.newNodes(), request.amount() != null);
        }
        auditService.record(Consts.AUDIT_EDIT, "contract", contract.getId(),
                "登记合同变更：" + request.changeType() + "，" + request.title());
        return getDetail(id);
    }

    public List<ChangeVO> listChanges(Long contractId) {
        Contract contract = requireContract(contractId);
        dataScopeService.assertContractAccess(contract);
        return changeMapper.selectList(new QueryWrapper<ContractChange>()
                        .eq("contract_id", contractId).orderByAsc("id")).stream()
                .map(c -> new ChangeVO(c.getId(), c.getChangeType(), c.getTitle(), c.getContent(),
                        c.getAmountBefore(), c.getAmountAfter(), DateUtils.format(c.getExpireBefore()),
                        DateUtils.format(c.getExpireAfter()), orgService.userName(c.getCreatedBy()),
                        DateUtils.format(c.getCreatedAt())))
                .toList();
    }

    // ---------- 查询、检索与导出 ----------

    public ContractDetail getDetail(Long id) {
        Contract contract = requireContract(id);
        dataScopeService.assertContractAccess(contract);
        auditService.record(Consts.AUDIT_VIEW_CONTRACT, "contract", contract.getId(),
                "查看合同详情：" + contract.getContractNo());
        Party party = contract.getPartyId() == null ? null : partyMapper.selectById(contract.getPartyId());
        ContractVersion version = requireCurrentVersion(contract);
        Template template = version.getTemplateId() == null ? null
                : templateMapper.selectById(version.getTemplateId());
        List<VersionVO> versions = versionMapper.selectList(new QueryWrapper<ContractVersion>()
                        .eq("contract_id", id).orderByAsc("version_no")).stream()
                .map(v -> new VersionVO(v.getId(), v.getVersionNo(), v.getTemplateId(), v.getFrozen(),
                        orgService.userName(v.getCreatedBy()), DateUtils.format(v.getCreatedAt())))
                .toList();
        ReviewTask latestTask = reviewService.latestTask(id);
        if (latestTask != null && !version.getId().equals(latestTask.getVersionId())) {
            latestTask = null;
        }
        int pendingRisks = latestTask == null ? 0
                : (int) reviewService.sortedRisks(latestTask.getId()).stream()
                .filter(r -> r.getReviewResult() == null).count();
        return new ContractDetail(contract, party == null ? null : party.getName(),
                party == null ? null : party.getContact(), orgService.userName(contract.getOwnerId()),
                deptName(contract.getDeptId()), version.getContent(), parseElements(contract),
                template == null ? List.of() : parsePlaceholders(template), versions,
                latestTask == null ? null : latestTask.getStatus(), pendingRisks,
                approvalService.currentStatus(id), allowedActions(contract, version, latestTask == null ? null : latestTask.getStatus()));
    }

    public PageResult<ContractListItem> list(ContractQuery query) {
        QueryWrapper<Contract> wrapper = buildQuery(query);
        int page = query.page() == null || query.page() < 1 ? 1 : query.page();
        int size = query.size() == null || query.size() < 1 ? 20 : Math.min(query.size(), 200);
        Page<Contract> result = contractMapper.selectPage(new Page<>(page, size), wrapper);
        return new PageResult<>(result.getTotal(), toListItems(result.getRecords()));
    }

    /** 导出：二次校验操作密码、记录审计、单次上限 1000 条 */
    public byte[] exportCsv(ContractQuery query, String operationPassword) {
        verifyOperationPassword(operationPassword);
        int maxRows = Math.max(1, Math.min(configService.getInt("export.max_rows", 1000), 1000));
        QueryWrapper<Contract> wrapper = buildQuery(query);
        wrapper.last("limit " + (maxRows + 1));
        List<Contract> contracts = contractMapper.selectList(wrapper);
        if (contracts.size() > maxRows) {
            throw BizException.conflict("单次导出上限 " + maxRows + " 条，超限需管理员审批");
        }
        List<ContractListItem> items = toListItems(contracts);
        StringBuilder csv = new StringBuilder();
        csv.append('\uFEFF');
        csv.append("合同编号,合同标题,合同类型,相对方,合同金额,状态,风险等级,经办人,所属部门,签署日期,履行终止日,履约异常\n");
        for (ContractListItem item : items) {
            csv.append(join(item.contractNo())).append(',')
                    .append(join(item.title())).append(',')
                    .append(join(item.type())).append(',')
                    .append(join(item.partyName())).append(',')
                    .append(item.amount() == null ? "" : item.amount().toPlainString()).append(',')
                    .append(join(item.status())).append(',')
                    .append(join(item.riskLevel())).append(',')
                    .append(join(item.ownerName())).append(',')
                    .append(join(item.deptName())).append(',')
                    .append(join(item.signDate())).append(',')
                    .append(join(item.expireDate())).append(',')
                    .append(item.performanceAbnormal() != null && item.performanceAbnormal() == 1 ? "是" : "否")
                    .append('\n');
        }
        auditService.record(Consts.AUDIT_EXPORT, "contract", null, "导出合同列表 " + items.size() + " 条");
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    public Map<String, Long> counts(ContractQuery query) {
        var wrapper = buildQuery(query, false);
        var rows = contractMapper.selectMaps(wrapper.select("status", "COUNT(*) AS qty").groupBy("status"));
        Map<String, Long> counts = new LinkedHashMap<>();
        for (var row : rows) {
            long count = ((Number) row.get("qty")).longValue();
            counts.put((String) row.get("status"), count);
            counts.merge("ALL", count, Long::sum);
        }
        return counts;
    }

    public byte[] exportLedger(LedgerQuery query, String operationPassword) {
        verifyOperationPassword(operationPassword);
        int limit = Math.max(1, Math.min(configService.getInt("export.max_rows", 1000), 1000));
        StringBuilder csv = new StringBuilder("\uFEFF合同编号,合同名称,节点,计划日期,节点金额,负责人,状态\n");
        long total;
        int page = 1;
        do {
            var data = performanceService.ledger(new LedgerQuery(page, 200,
                    query.status(), query.overdueOnly(), query.abnormalOnly(), query.contractId(),
                    query.nodeType(), query.keyword(), query.dueIn()));
            total = data.total();
            if (total > limit) throw BizException.conflict("请缩小范围至 " + limit + " 个节点以内");
            for (var row : data.list()) {
                csv.append(join(row.contractNo())).append(',').append(join(row.contractTitle())).append(',')
                        .append(join(row.nodeName())).append(',').append(join(row.dueDate())).append(',')
                        .append(row.amount() == null ? "" : row.amount().toPlainString()).append(',')
                        .append(join(row.ownerName())).append(',').append(join(row.status())).append('\n');
            }
        } while (page++ * 200 < total);
        auditService.record(Consts.AUDIT_EXPORT, "performance_node", null, "导出履约台账 " + total + " 条");
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    private QueryWrapper<Contract> buildQuery(ContractQuery query) {
        return buildQuery(query, true);
    }

    private QueryWrapper<Contract> buildQuery(ContractQuery query, boolean filterStatus) {
        if (query.amountMin() != null && query.amountMax() != null
                && query.amountMin().compareTo(query.amountMax()) > 0) {
            throw BizException.badRequest("金额下限不能大于上限");
        }
        LocalDate from = DateUtils.parseDate(query.signDateFrom(), "signDateFrom");
        LocalDate to = DateUtils.parseDate(query.signDateTo(), "signDateTo");
        if (from != null && to != null && from.isAfter(to)) {
            throw BizException.badRequest("签署起始日期不能晚于结束日期");
        }
        QueryWrapper<Contract> wrapper = new QueryWrapper<>();
        dataScopeService.applyScope(wrapper);
        if (query.keyword() != null && !query.keyword().isBlank()) {
            String kw = query.keyword().trim();
            wrapper.and(w -> w.like("contract_no", kw).or().like("title", kw)
                    .or().apply("party_id IN (SELECT id FROM party WHERE name LIKE {0})", "%" + kw + "%"));
        }
        if (query.contractNo() != null && !query.contractNo().isBlank()) {
            wrapper.like("contract_no", query.contractNo());
        }
        if (query.partyName() != null && !query.partyName().isBlank()) {
            List<Long> partyIds = partyMapper.selectList(new QueryWrapper<Party>()
                            .like("name", query.partyName())).stream().map(Party::getId).toList();
            if (partyIds.isEmpty()) {
                wrapper.eq("party_id", -1L);
            } else {
                wrapper.in("party_id", partyIds);
            }
        }
        if (query.amountMin() != null) {
            wrapper.ge("amount", query.amountMin());
        }
        if (query.amountMax() != null) {
            wrapper.le("amount", query.amountMax());
        }
        if (query.signDateFrom() != null && !query.signDateFrom().isBlank()) {
            wrapper.ge("sign_date", DateUtils.parseDate(query.signDateFrom(), "signDateFrom"));
        }
        if (query.signDateTo() != null && !query.signDateTo().isBlank()) {
            wrapper.le("sign_date", DateUtils.parseDate(query.signDateTo(), "signDateTo"));
        }
        if (query.type() != null && !query.type().isBlank()) {
            wrapper.eq("type", query.type());
        }
        if (filterStatus && query.status() != null && !query.status().isBlank()) {
            wrapper.eq("status", query.status());
        }
        if (query.riskLevel() != null && !query.riskLevel().isBlank()) {
            if (Consts.RISK_NONE.equals(query.riskLevel())) {
                wrapper.and(w -> w.eq("risk_level", Consts.RISK_NONE).or().isNull("risk_level"));
            } else {
                wrapper.eq("risk_level", query.riskLevel());
            }
        }
        if (filterStatus) wrapper.orderByDesc("updated_at", "id");
        return wrapper;
    }

    private List<ContractListItem> toListItems(List<Contract> contracts) {
        if (contracts.isEmpty()) {
            return List.of();
        }
        Set<Long> partyIds = contracts.stream().map(Contract::getPartyId).collect(Collectors.toSet());
        Set<Long> deptIds = contracts.stream().map(Contract::getDeptId).collect(Collectors.toSet());
        Map<Long, String> partyNames = partyMapper.selectBatchIds(partyIds).stream()
                .collect(Collectors.toMap(Party::getId, Party::getName, (a, b) -> a));
        Map<Long, String> deptNames = deptMapper.selectBatchIds(deptIds).stream()
                .collect(Collectors.toMap(SysDept::getId, SysDept::getName, (a, b) -> a));
        return contracts.stream()
                .map(c -> new ContractListItem(c.getId(), c.getContractNo(), c.getTitle(), c.getType(),
                        c.getAmount(), partyNames.get(c.getPartyId()), c.getStatus(), c.getRiskLevel(),
                        orgService.userName(c.getOwnerId()), deptNames.get(c.getDeptId()),
                        DateUtils.format(c.getSignDate()), DateUtils.format(c.getExpireDate()),
                        c.getPerformanceAbnormal(), DateUtils.format(c.getCreatedAt()), DateUtils.format(c.getUpdatedAt())))
                .toList();
    }

    // ---------- 内部工具 ----------

    private List<String> allowedActions(Contract contract, ContractVersion version, String latestStatus) {
        List<String> actions = new ArrayList<>();
        var user = UserContextHolder.require();
        boolean owner = contract.getOwnerId().equals(user.getUserId());
        String status = contract.getStatus();
        if (Consts.DRAFT.equals(status) && owner && user.hasPerm(Perms.CONTRACT_DRAFT_WRITE)) {
            actions.add("EDIT");
            if (!Integer.valueOf(1).equals(version.getFrozen())) actions.add("SUBMIT");
        }
        if (Consts.AI_REVIEWING.equals(status) && user.hasPerm(Perms.REVIEW_TRIGGER)
                && Consts.REVIEW_FAILED.equals(latestStatus)) {
            actions.add("RETRY_REVIEW");
        }
        if (Consts.LEGAL_REVIEW.equals(status)) {
            if (user.hasPerm(Perms.RISK_REVIEW_WRITE)) {
                actions.add("RISK_REVIEW");
            }
            if (user.hasPerm(Perms.CONTRACT_CONTENT_WRITE)) {
                actions.add("LEGAL_EDIT");
            }
            if (user.hasPerm(Perms.REVIEW_PASS_WRITE)) {
                actions.add("REVIEW_PASS");
            }
            if (user.hasPerm(Perms.REVIEW_TRIGGER) && !Consts.REVIEW_MANUAL.equals(latestStatus)) {
                actions.add("RETRY_REVIEW");
            }
        }
        if (Consts.APPROVING.equals(status) && user.hasPerm(Perms.APPROVAL_WRITE)) {
            actions.add("APPROVE");
        }
        if (Consts.SIGNING.equals(status) && owner && user.hasPerm(Perms.SEAL_WRITE)) {
            actions.add("SEAL");
            actions.add("SIGN");
        }
        if (Consts.PERFORMING.equals(status)) {
            if (owner && user.hasPerm(Perms.ARCHIVE_WRITE)) {
                actions.add("ARCHIVE");
            }
            if (user.hasPerm(Perms.CHANGE_WRITE)) {
                actions.add("CHANGE");
                actions.add("TERMINATE");
            }
            if (user.hasPerm(Perms.PERFORMANCE_WRITE)) {
                actions.add("PERFORMANCE_EDIT");
            }
        }
        if (Consts.ARCHIVED.equals(status) && user.hasPerm(Perms.CHANGE_WRITE)) {
            actions.add("CHANGE");
        }
        if (user.hasPerm(Perms.EXPORT_WRITE)) {
            actions.add("EXPORT");
        }
        return actions;
    }

    private void assertOwner(Contract contract) {
        Long userId = UserContextHolder.require().getUserId();
        if (!userId.equals(contract.getOwnerId())) {
            auditService.denied("contract", contract.getId(),
                    "非经办人尝试修改或提交合同：" + contract.getContractNo());
            throw BizException.forbidden("仅合同经办人可执行该操作");
        }
    }

    /** 归档后正文与附件锁定为只读（AC-12） */
    private void assertEditable(Contract contract) {
        if (Consts.ARCHIVED.equals(contract.getStatus())) {
            throw BizException.conflict("合同已归档，正文与附件已锁定为只读");
        }
        if (Consts.TERMINATED.equals(contract.getStatus())) {
            throw BizException.conflict("合同已终止，不可修改");
        }
        if (!Consts.DRAFT.equals(contract.getStatus())) {
            throw BizException.conflict("仅草稿状态可修改，当前状态：" + contract.getStatus());
        }
    }

    private void verifyOperationPassword(String operationPassword) {
        if (operationPassword == null || operationPassword.isBlank()) {
            throw BizException.badRequest("敏感操作需输入操作密码");
        }
        SysUser user = orgService.requireUser(UserContextHolder.require().getUserId());
        if (!passwordEncoder.matches(operationPassword, user.getOperationPassword())) {
            auditService.denied("user", user.getId(), "敏感操作密码校验失败");
            throw BizException.forbidden("操作密码不正确");
        }
    }

    public Contract requireContract(Long id) {
        Contract contract = contractMapper.selectById(id);
        if (contract == null) {
            throw BizException.notFound("合同不存在：" + id);
        }
        return contract;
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

    private Party requireParty(Long partyId) {
        if (partyId == null) {
            throw BizException.badRequest("相对方不能为空");
        }
        Party party = partyMapper.selectById(partyId);
        if (party == null) {
            throw BizException.notFound("相对方不存在：" + partyId);
        }
        return party;
    }

    public ContractElements parseElements(Contract contract) {
        ContractElements elements = JsonUtils.fromJson(contract.getElements(), ContractElements.class);
        return elements == null ? emptyElements() : elements;
    }

    private ContractElements emptyElements() {
        return new ContractElements(new LinkedHashMap<>(), List.of(), List.of(), List.of());
    }

    private List<String> parsePlaceholders(Template template) {
        List<String> placeholders = JsonUtils.fromJson(template.getPlaceholders(),
                new TypeReference<List<String>>() {
                });
        return placeholders == null ? List.of() : placeholders;
    }

    /** 渲染要素映射：结构化字段自动推导，其余取自由文本要素 */
    private Map<String, String> buildRenderMap(Contract contract, ContractElements elements, Party party) {
        Map<String, String> map = new LinkedHashMap<>();
        if (elements != null && elements.extra() != null) {
            map.putAll(elements.extra());
        }
        map.put("合同编号", contract.getContractNo());
        map.put("签订日期", DateUtils.format(LocalDate.now()));
        map.put("甲方名称", configService.getString("company.name", ""));
        if (party != null) {
            map.put("相对方名称", party.getName());
            map.put("相对方联系人", party.getContact() == null ? "" : party.getContact());
        }
        map.put("合同金额", contract.getAmount() == null ? "" : contract.getAmount().toPlainString());
        map.put("履行起始日", DateUtils.format(contract.getStartDate()));
        map.put("履行终止日", DateUtils.format(contract.getExpireDate()));
        map.put("付款计划", renderPaymentPlan(elements));
        map.put("交付计划", renderDeliveryPlan(elements));
        map.put("验收计划", renderAcceptancePlan(elements));
        return map;
    }

    private String renderPaymentPlan(ContractElements elements) {
        if (elements == null || elements.paymentPlan() == null || elements.paymentPlan().isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        int index = 1;
        for (PaymentPlanItem item : elements.paymentPlan()) {
            builder.append("第").append(index++).append("期 ")
                    .append(item.ratio() == null ? "" : item.ratio().toPlainString()).append("%");
            if (item.dueDate() != null && !item.dueDate().isBlank()) {
                builder.append("（").append(item.dueDate()).append("）");
            }
            if (item.condition() != null && !item.condition().isBlank()) {
                builder.append("，条件：").append(item.condition());
            }
            builder.append("；");
        }
        return builder.toString();
    }

    private String renderDeliveryPlan(ContractElements elements) {
        if (elements == null || elements.deliveryPlan() == null || elements.deliveryPlan().isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        int index = 1;
        for (DeliveryPlanItem item : elements.deliveryPlan()) {
            builder.append("第").append(index++).append("批 ");
            if (item.batch() != null && !item.batch().isBlank()) {
                builder.append(item.batch()).append(" ");
            }
            if (item.dueDate() != null && !item.dueDate().isBlank()) {
                builder.append(item.dueDate());
            }
            builder.append("；");
        }
        return builder.toString();
    }

    private String renderAcceptancePlan(ContractElements elements) {
        if (elements == null || elements.acceptancePlan() == null || elements.acceptancePlan().isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        for (AcceptancePlanItem item : elements.acceptancePlan()) {
            builder.append(item.standard() == null ? "" : item.standard());
            if (item.dueDate() != null && !item.dueDate().isBlank()) {
                builder.append("（").append(item.dueDate()).append("）");
            }
            builder.append("；");
        }
        return builder.toString();
    }

    /** 占位符替换：未提供值的占位符保持原样，由要素校验拦截 */
    private String render(String templateContent, Map<String, String> values) {
        String content = templateContent;
        for (Map.Entry<String, String> entry : values.entrySet()) {
            String value = entry.getValue();
            if (value != null && !value.isBlank()) {
                content = content.replace("{{" + entry.getKey() + "}}", value);
            }
        }
        return content;
    }

    private String generateContractNo(Long id) {
        return "CLM" + LocalDate.now().format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE)
                + String.format("%04d", id);
    }

    private String deptName(Long deptId) {
        if (deptId == null) {
            return null;
        }
        SysDept dept = deptMapper.selectById(deptId);
        return dept == null ? null : dept.getName();
    }

    private String join(String value) {
        if (value == null) {
            return "";
        }
        String text = value.replace("\"", "\"\"").replace("\n", " ");
        text = text.replace("\r", " ");
        if (!text.stripLeading().isEmpty() && "=+-@".indexOf(text.stripLeading().charAt(0)) >= 0) {
            text = "'" + text;
        }
        return text.contains(",") || text.contains("\"") ? "\"" + text + "\"" : text;
    }
}
