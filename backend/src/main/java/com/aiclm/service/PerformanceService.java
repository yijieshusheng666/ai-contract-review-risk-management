package com.aiclm.service;

import com.aiclm.common.AuditService;
import com.aiclm.common.BizException;
import com.aiclm.common.Consts;
import com.aiclm.common.DateUtils;
import com.aiclm.common.JsonUtils;
import com.aiclm.common.PageResult;
import com.aiclm.common.Perms;
import com.aiclm.common.UserContextHolder;
import com.aiclm.dto.ContractDtos.AcceptancePlanItem;
import com.aiclm.dto.ContractDtos.ContractElements;
import com.aiclm.dto.ContractDtos.DeliveryPlanItem;
import com.aiclm.dto.ContractDtos.PaymentPlanItem;
import com.aiclm.dto.PerformanceDtos.LedgerQuery;
import com.aiclm.dto.PerformanceDtos.NodeCreateRequest;
import com.aiclm.dto.PerformanceDtos.NodeUpdateRequest;
import com.aiclm.dto.PerformanceDtos.NodeVO;
import com.aiclm.entity.Contract;
import com.aiclm.entity.ContractAttachment;
import com.aiclm.entity.PerformanceNode;
import com.aiclm.mapper.ContractAttachmentMapper;
import com.aiclm.mapper.ContractMapper;
import com.aiclm.mapper.PerformanceNodeMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 履约与预警模块：节点生成、节点维护与完成登记、台账查询
 */
@Service
@RequiredArgsConstructor
public class PerformanceService {

    private final PerformanceNodeMapper nodeMapper;
    private final ContractMapper contractMapper;
    private final ContractAttachmentMapper attachmentMapper;
    private final ConfigService configService;
    private final DataScopeService dataScopeService;
    private final OrgService orgService;
    private final NotificationService notificationService;
    private final AuditService auditService;

    /** 合同生效后依据付款、交付、验收条款与到期日生成节点计划 */
    @Transactional
    public void generateNodes(Contract contract) {
        ContractElements elements = JsonUtils.fromJson(contract.getElements(), ContractElements.class);
        String policy = defaultPolicy();
        List<PerformanceNode> nodes = new ArrayList<>();

        if (elements != null && elements.paymentPlan() != null) {
            int index = 1;
            BigDecimal allocated = BigDecimal.ZERO;
            BigDecimal cumulativeRatio = BigDecimal.ZERO;
            for (PaymentPlanItem item : elements.paymentPlan()) {
                PerformanceNode node = baseNode(contract, Consts.PERF_PAYMENT,
                        "付款节点" + index++ + "（" + (item.ratio() == null ? "" : item.ratio().toPlainString())
                                + "%）", item.dueDate(), policy);
                node.setRatio(item.ratio());
                if (contract.getAmount() != null && item.ratio() != null) {
                    // 按累计比例舍入到分，再取差额，避免各期合计偏离总金额。
                    cumulativeRatio = cumulativeRatio.add(item.ratio());
                    BigDecimal cumulativeAmount = contract.getAmount().multiply(cumulativeRatio)
                            .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
                    node.setAmount(cumulativeAmount.subtract(allocated));
                    allocated = cumulativeAmount;
                }
                nodes.add(node);
            }
        }
        if (elements != null && elements.deliveryPlan() != null) {
            int index = 1;
            for (DeliveryPlanItem item : elements.deliveryPlan()) {
                String name = "交付节点" + index++ + (item.batch() == null || item.batch().isBlank()
                        ? "" : "（" + item.batch() + "）");
                nodes.add(baseNode(contract, Consts.PERF_DELIVERY, name, item.dueDate(), policy));
            }
        }
        if (elements != null && elements.acceptancePlan() != null) {
            int index = 1;
            for (AcceptancePlanItem item : elements.acceptancePlan()) {
                String name = "验收节点" + index++ + (item.standard() == null || item.standard().isBlank()
                        ? "" : "（" + item.standard() + "）");
                nodes.add(baseNode(contract, Consts.PERF_ACCEPTANCE, name, item.dueDate(), policy));
            }
        }
        if (contract.getExpireDate() != null) {
            PerformanceNode expiry = baseNode(contract, Consts.PERF_EXPIRY, "合同到期",
                    DateUtils.format(contract.getExpireDate()), policy);
            nodes.add(expiry);
        }
        for (PerformanceNode node : nodes) {
            nodeMapper.insert(node);
        }
    }

    private PerformanceNode baseNode(Contract contract, String nodeType, String nodeName, String dueDate,
                                     String policy) {
        PerformanceNode node = new PerformanceNode();
        node.setContractId(contract.getId());
        node.setNodeType(nodeType);
        node.setNodeName(nodeName);
        node.setDueDate(DateUtils.parseDate(dueDate, "dueDate"));
        node.setOwnerId(contract.getOwnerId());
        node.setStatus(Consts.PERF_PENDING);
        node.setRemindPolicy(policy);
        return node;
    }

    private String defaultPolicy() {
        List<String> channels = Arrays.stream(configService.getString("alert.channels", Consts.CHANNEL_INNER)
                        .split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        boolean sms = configService.getBoolean("alert.sms_enabled", false);
        return JsonUtils.toJson(Map.of("channels", channels, "sms", sms));
    }

    public List<PerformanceNode> listByContract(Long contractId) {
        return nodeMapper.selectList(new QueryWrapper<PerformanceNode>()
                .eq("contract_id", contractId).orderByAsc("due_date", "id"));
    }

    /** 合同履约节点查询（按数据范围校验） */
    public List<NodeVO> listNodeVOs(Long contractId) {
        Contract contract = requireContract(contractId);
        dataScopeService.assertContractAccess(contract);
        return listByContract(contractId).stream().map(node -> toVO(node, contract)).toList();
    }

    /** 履约节点维护：新增节点 */
    @Transactional
    public NodeVO createNode(Long contractId, NodeCreateRequest request) {
        Contract contract = contractMapper.lock(contractId);
        dataScopeService.assertContractAccess(contract);
        if (!Consts.PERFORMING.equals(contract.getStatus())) {
            throw BizException.conflict("仅履约中的合同可维护节点");
        }
        PerformanceNode node = new PerformanceNode();
        node.setContractId(contractId);
        node.setNodeType(request.nodeType());
        node.setNodeName(request.nodeName());
        node.setDueDate(DateUtils.parseDate(request.dueDate(), "dueDate"));
        node.setAmount(request.amount());
        if (request.ownerId() != null) orgService.requireUser(request.ownerId());
        node.setOwnerId(request.ownerId() == null ? contract.getOwnerId() : request.ownerId());
        node.setStatus(Consts.PERF_PENDING);
        node.setRemindPolicy(request.remindPolicy() == null ? defaultPolicy() : request.remindPolicy());
        nodeMapper.insert(node);
        auditService.record(Consts.AUDIT_EDIT, "performance_node", node.getId(),
                "新增履约节点：" + node.getNodeName());
        return toVO(node, contract);
    }

    /** 节点维护与完成登记：责任人或财务人员可操作 */
    @Transactional
    public NodeVO updateNode(Long nodeId, NodeUpdateRequest request) {
        PerformanceNode node = requireNode(nodeId);
        Contract contract = contractMapper.lock(node.getContractId());
        node = nodeMapper.selectOne(new QueryWrapper<PerformanceNode>().eq("id", nodeId).last("FOR UPDATE"));
        dataScopeService.assertContractAccess(contract);
        var user = UserContextHolder.require();
        if (!Consts.PERFORMING.equals(contract.getStatus()) || !Consts.PERF_PENDING.equals(node.getStatus())) {
            throw BizException.conflict("仅可处理履约中合同的待处理节点");
        }
        boolean owner = node.getOwnerId().equals(user.getUserId());
        if (!owner && !user.hasPerm(Perms.PERFORMANCE_WRITE)) {
            throw BizException.forbidden("仅节点责任人或财务人员可登记");
        }
        if (request.ownerId() != null) orgService.requireUser(request.ownerId());
        if (request.dueDate() != null && request.dueDate().isBlank()) {
            throw BizException.badRequest("履约日期不能为空");
        }
        if (request.dueDate() != null) {
            node.setDueDate(DateUtils.parseDate(request.dueDate(), "dueDate"));
        }
        if (request.ownerId() != null) {
            node.setOwnerId(request.ownerId());
        }
        if (request.remindPolicy() != null) {
            node.setRemindPolicy(request.remindPolicy());
        }
        if (request.status() != null) {
            if (Consts.PERF_FINISHED.equals(request.status())) {
                if (request.evidence() != null) {
                    ContractAttachment attachment = attachmentMapper.selectById(request.evidence());
                    if (attachment == null || !attachment.getContractId().equals(contract.getId())) {
                        throw BizException.badRequest("凭证附件不属于该合同");
                    }
                    node.setEvidence(String.valueOf(request.evidence()));
                }
                node.setStatus(Consts.PERF_FINISHED);
                node.setFinishNote(request.finishNote());
                node.setFinishedAt(LocalDateTime.now());
                auditService.record(Consts.AUDIT_EDIT, "performance_node", node.getId(),
                        "登记节点完成：" + node.getNodeName());
            } else if (Consts.PERF_CANCELLED.equals(request.status())) {
                node.setStatus(Consts.PERF_CANCELLED);
            } else {
                throw BizException.badRequest("节点状态只能变更为完成或取消");
            }
        }
        nodeMapper.updateById(node);

        List<PerformanceNode> nodes = listByContract(contract.getId());
        boolean overdue = nodes.stream().anyMatch(n -> Consts.PERF_PENDING.equals(n.getStatus())
                && n.getDueDate().isBefore(LocalDate.now()));
        contract.setPerformanceAbnormal(overdue ? 1 : 0);
        contractMapper.updateById(contract);
        if (!Consts.PERF_PENDING.equals(node.getStatus())) {
            boolean allDone = nodes.stream().noneMatch(n -> Consts.PERF_PENDING.equals(n.getStatus()));
            if (allDone && !notificationService.exists(Consts.NOTIFY_ARCHIVE_READY, "contract", contract.getId(),
                    contract.getOwnerId())) {
                notificationService.create(contract.getOwnerId(), Consts.NOTIFY_ARCHIVE_READY, "合同可归档",
                        "合同 " + contract.getContractNo() + " 全部履约节点已完成，请确认归档。",
                        "contract", contract.getId());
            }
        }
        return toVO(node, contract);
    }

    @Transactional
    public void cancelPendingNodes(Long contractId) {
        nodeMapper.update(null, new UpdateWrapper<PerformanceNode>()
                .eq("contract_id", contractId)
                .eq("status", Consts.PERF_PENDING)
                .set("status", Consts.PERF_CANCELLED));
    }

    /** 变更时保留实付和手工指定金额，按未完成分期的相对比例分摊余额。 */
    static List<PerformanceNode> reallocatePayments(BigDecimal total, List<PerformanceNode> nodes) {
        BigDecimal balance = total;
        BigDecimal weights = BigDecimal.ZERO;
        List<PerformanceNode> pending = new ArrayList<>();
        for (PerformanceNode node : nodes) {
            if (!Consts.PERF_PAYMENT.equals(node.getNodeType()) || Consts.PERF_CANCELLED.equals(node.getStatus())) {
                continue;
            }
            if (Consts.PERF_PENDING.equals(node.getStatus()) && node.getRatio() != null && node.getRatio().signum() > 0) {
                pending.add(node);
                weights = weights.add(node.getRatio());
            } else if (node.getAmount() != null) {
                balance = balance.subtract(node.getAmount());
            }
        }
        if (balance.signum() < 0) {
            throw BizException.badRequest("新合同金额低于已付金额与固定付款金额合计");
        }
        BigDecimal cumulative = BigDecimal.ZERO;
        BigDecimal allocated = BigDecimal.ZERO;
        for (PerformanceNode node : pending) {
            cumulative = cumulative.add(node.getRatio());
            BigDecimal amount = balance.multiply(cumulative).divide(weights, 2, RoundingMode.HALF_UP);
            node.setAmount(amount.subtract(allocated));
            allocated = amount;
        }
        return pending;
    }

    @Transactional
    public void applyChange(Contract contract, List<NodeCreateRequest> newNodes, boolean recalculate) {
        List<PerformanceNode> nodes = listByContract(contract.getId());
        if (recalculate) {
            BigDecimal total = contract.getAmount();
            if (newNodes != null) {
                for (NodeCreateRequest item : newNodes) {
                    if (Consts.PERF_PAYMENT.equals(item.nodeType()) && item.amount() != null) {
                        total = total.subtract(item.amount());
                    }
                }
            }
            for (PerformanceNode payment : reallocatePayments(total, nodes)) {
                nodeMapper.updateById(payment);
            }
        }
        for (PerformanceNode node : nodes) {
            if (Consts.PERF_PENDING.equals(node.getStatus()) && Consts.PERF_EXPIRY.equals(node.getNodeType())
                    && contract.getExpireDate() != null && !contract.getExpireDate().equals(node.getDueDate())) {
                node.setDueDate(contract.getExpireDate());
                nodeMapper.updateById(node);
            }
        }
        if (newNodes != null) {
            for (NodeCreateRequest request : newNodes) {
                createNode(contract.getId(), request);
            }
        }
    }

    private QueryWrapper<PerformanceNode> ledgerScope(LedgerQuery query) {
        var wrapper = new QueryWrapper<PerformanceNode>();
        if (query.contractId() != null) wrapper.eq("contract_id", query.contractId());
        if (query.nodeType() != null && !query.nodeType().isBlank()) wrapper.eq("node_type", query.nodeType());
        if (query.keyword() != null && !query.keyword().isBlank()) {
            String kw = "%" + query.keyword().trim() + "%";
            wrapper.and(w -> w.like("node_name", query.keyword().trim())
                    .or().apply("contract_id IN (SELECT id FROM contract WHERE contract_no LIKE {0} OR title LIKE {0})", kw)
                    .or().apply("owner_id IN (SELECT id FROM sys_user WHERE real_name LIKE {0})", kw));
        }
        List<Long> scopedIds = scopedContractIds(Boolean.TRUE.equals(query.abnormalOnly()));
        if (scopedIds != null) {
            if (scopedIds.isEmpty()) wrapper.apply("1=0");
            else wrapper.in("contract_id", scopedIds);
        }
        return wrapper;
    }

    public Map<String, Object> summary(LedgerQuery query) {
        // 共用列表的数据权限，汇总不受分页和选中的状态标签影响。
        LocalDate today = LocalDate.now();
        LocalDate first = today.withDayOfMonth(1);
        String due = "status='PENDING' AND due_date ";
        String month = " BETWEEN '" + first + "' AND '" + first.plusMonths(1).minusDays(1) + "'";
        var fields = ledgerScope(query).select("COUNT(*) AS total",
                "COUNT(IF(status='PENDING',1,NULL)) AS pending",
                "COUNT(IF(status='FINISHED',1,NULL)) AS finished",
                "COUNT(IF(" + due + "< '" + today + "',1,NULL)) AS overdue",
                "COUNT(IF(" + due + "BETWEEN '" + today + "' AND '" + today.plusDays(7) + "',1,NULL)) AS soon",
                "COUNT(IF(" + due + "BETWEEN '" + today + "' AND '" + today.plusDays(14) + "',1,NULL)) AS fortnight",
                "COUNT(IF(" + due + month + ",1,NULL)) AS pendingMonth",
                "COUNT(IF(status='FINISHED' AND DATE(finished_at)" + month + ",1,NULL)) AS doneMonth",
                "COUNT(IF(status='FINISHED' AND due_date" + month + ",1,NULL)) AS completedPlan");
        return nodeMapper.selectMaps(fields).get(0);
    }

    public PageResult<NodeVO> ledger(LedgerQuery query) {
        QueryWrapper<PerformanceNode> wrapper = ledgerScope(query);
        if (query.status() != null && !query.status().isBlank()) wrapper.eq("status", query.status());
        if (Boolean.TRUE.equals(query.overdueOnly())) {
            wrapper.lt("due_date", LocalDate.now()).eq("status", Consts.PERF_PENDING);
        }
        if (query.dueIn() != null) {
            wrapper.eq("status", Consts.PERF_PENDING).between("due_date", LocalDate.now(),
                    LocalDate.now().plusDays(Math.max(0, Math.min(query.dueIn(), 365))));
        }
        wrapper.orderByAsc("due_date", "id");
        int page = query.page() == null || query.page() < 1 ? 1 : query.page();
        int size = query.size() == null || query.size() < 1 ? 20 : Math.min(query.size(), 200);
        Page<PerformanceNode> result = nodeMapper.selectPage(new Page<>(page, size), wrapper);
        if (result.getRecords().isEmpty()) {
            return new PageResult<>(result.getTotal(), List.of());
        }
        Map<Long, Contract> contracts = contractMapper.selectBatchIds(
                        result.getRecords().stream().map(PerformanceNode::getContractId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Contract::getId, c -> c, (a, b) -> a));
        List<NodeVO> list = result.getRecords().stream()
                .map(node -> toVO(node, contracts.get(node.getContractId())))
                .toList();
        return new PageResult<>(result.getTotal(), list);
    }

    private List<Long> scopedContractIds(boolean abnormalOnly) {
        var user = UserContextHolder.require();
        List<Long> ids = null;
        if (!Consts.SCOPE_ALL.equals(user.getDataScope())) {
            QueryWrapper<Contract> scopeWrapper = new QueryWrapper<Contract>().select("id");
            dataScopeService.applyScope(scopeWrapper);
            ids = contractMapper.selectList(scopeWrapper).stream().map(Contract::getId).toList();
        }
        if (abnormalOnly) {
            List<Long> abnormalIds = contractMapper.selectList(new QueryWrapper<Contract>()
                            .select("id").eq("performance_abnormal", 1)).stream()
                    .map(Contract::getId).toList();
            ids = ids == null ? abnormalIds : ids.stream().filter(abnormalIds::contains).toList();
        }
        return ids;
    }

    public PerformanceNode requireNode(Long id) {
        PerformanceNode node = nodeMapper.selectById(id);
        if (node == null) {
            throw BizException.notFound("履约节点不存在：" + id);
        }
        return node;
    }

    private Contract requireContract(Long contractId) {
        Contract contract = contractMapper.selectById(contractId);
        if (contract == null) {
            throw BizException.notFound("合同不存在：" + contractId);
        }
        return contract;
    }

    private NodeVO toVO(PerformanceNode node, Contract contract) {
        Long days = node.getDueDate() == null ? null
                : ChronoUnit.DAYS.between(LocalDate.now(), node.getDueDate());
        return new NodeVO(node.getId(), node.getContractId(),
                contract == null ? null : contract.getContractNo(),
                contract == null ? null : contract.getTitle(),
                node.getNodeType(), node.getNodeName(), DateUtils.format(node.getDueDate()), node.getAmount(),
                node.getRatio(), node.getOwnerId(), orgService.userName(node.getOwnerId()), node.getStatus(),
                node.getRemindPolicy(), node.getFinishNote(), node.getEvidence(),
                DateUtils.format(node.getFinishedAt()),
                contract == null || contract.getPerformanceAbnormal() == null
                        ? 0 : contract.getPerformanceAbnormal(), days);
    }
}
