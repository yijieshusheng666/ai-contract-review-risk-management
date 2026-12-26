package com.aiclm.service;

import com.aiclm.common.AuditService;
import com.aiclm.common.BizException;
import com.aiclm.common.Consts;
import com.aiclm.common.DateUtils;
import com.aiclm.common.JsonUtils;
import com.aiclm.common.PageResult;
import com.aiclm.common.UserContextHolder;
import com.aiclm.dto.ApprovalDtos.AddSignerRequest;
import com.aiclm.dto.ApprovalDtos.ApprovalDetail;
import com.aiclm.dto.ApprovalDtos.DelegateRequest;
import com.aiclm.dto.ApprovalDtos.NodeVO;
import com.aiclm.dto.ApprovalDtos.PendingApprovalVO;
import com.aiclm.dto.ApprovalDtos.RouteConditions;
import com.aiclm.dto.ApprovalDtos.RouteNodeSpec;
import com.aiclm.dto.ApprovalDtos.RouteSaveRequest;
import com.aiclm.dto.ApprovalDtos.RouteVO;
import com.aiclm.dto.ApprovalDtos.TransferRequest;
import com.aiclm.entity.ApprovalInstance;
import com.aiclm.entity.ApprovalNode;
import com.aiclm.entity.ApprovalRoute;
import com.aiclm.entity.Contract;
import com.aiclm.entity.SysUser;
import com.aiclm.mapper.ApprovalInstanceMapper;
import com.aiclm.mapper.ApprovalNodeMapper;
import com.aiclm.mapper.ApprovalRouteMapper;
import com.aiclm.mapper.ContractMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 审批引擎：路由计算、节点流转、会签加签、转办委托与意见留痕
 */
@Service
@RequiredArgsConstructor
public class ApprovalService {

    private final ApprovalRouteMapper routeMapper;
    private final ApprovalInstanceMapper instanceMapper;
    private final ApprovalNodeMapper nodeMapper;
    private final ContractMapper contractMapper;
    private final OrgService orgService;
    private final DataScopeService dataScopeService;
    private final com.aiclm.security.LoginUserLoader loginUserLoader;
    private final AuditService auditService;
    private final NotificationService notificationService;

    // ---------- 路由规则管理 ----------

    public List<RouteVO> routes() {
        return routeMapper.selectList(new QueryWrapper<ApprovalRoute>().orderByAsc("priority", "id")).stream()
                .map(this::toRouteVO)
                .toList();
    }

    public RouteVO saveRoute(Long id, RouteSaveRequest request) {
        for (RouteNodeSpec spec : request.nodes()) {
            if (spec == null || spec.seq() == null || spec.seq() <= 0 || spec.nodeName() == null
                    || spec.nodeName().isBlank() || (!Consts.MODE_SERIAL.equals(spec.mode())
                    && !Consts.MODE_PARALLEL.equals(spec.mode()))) {
                throw BizException.badRequest("请填写审批节点名称、正整数顺序和 SERIAL 或 PARALLEL 模式");
            }
            if (spec.approverRole() == null || !orgService.roleExists(spec.approverRole())) {
                throw BizException.badRequest("审批角色不存在：" + spec.approverRole());
            }
        }
        ApprovalRoute route = id == null ? new ApprovalRoute() : routeMapper.selectById(id);
        if (route == null) {
            throw BizException.notFound("审批路由不存在：" + id);
        }
        route.setName(request.name());
        route.setPriority(request.priority());
        route.setConditions(JsonUtils.toJson(request.conditions()));
        route.setNodes(JsonUtils.toJson(request.nodes()));
        route.setEnabled(request.enabled() == null ? 1 : request.enabled());
        if (id == null) {
            routeMapper.insert(route);
        } else {
            routeMapper.updateById(route);
        }
        auditService.record(Consts.AUDIT_EDIT, "approval_route", route.getId(), "保存审批路由：" + route.getName());
        return toRouteVO(route);
    }

    // ---------- 实例创建与路由计算 ----------

    @Transactional
    public ApprovalInstance createInstance(Contract contract, Long versionId) {
        List<ApprovalRoute> routes = routeMapper.selectList(new QueryWrapper<ApprovalRoute>()
                .eq("enabled", 1).orderByAsc("priority", "id"));
        ApprovalRoute matched = null;
        for (ApprovalRoute route : routes) {
            if (matches(route, contract)) {
                matched = route;
                break;
            }
        }
        if (matched == null) {
            throw BizException.conflict("未匹配到审批路由规则，请联系管理员配置");
        }
        List<RouteNodeSpec> specs = JsonUtils.fromJson(matched.getNodes(),
                new TypeReference<List<RouteNodeSpec>>() {
                });
        if (specs == null || specs.isEmpty() || (Consts.RISK_HIGH.equals(contract.getRiskLevel())
                && specs.stream().noneMatch(spec -> "LEGAL_DIRECTOR".equals(spec.approverRole())))) {
            throw BizException.conflict("审批链不能为空，高风险合同必须包含法务主管");
        }
        ApprovalInstance instance = new ApprovalInstance();
        instance.setContractId(contract.getId());
        instance.setVersionId(versionId);
        instance.setRouteId(matched.getId());
        instance.setStatus(Consts.INSTANCE_RUNNING);
        instance.setStartedAt(LocalDateTime.now());
        instanceMapper.insert(instance);

        for (RouteNodeSpec spec : specs) {
            List<SysUser> approvers = resolveApprovers(spec.approverRole(), contract);
            if (approvers.isEmpty()) {
                throw BizException.conflict("审批节点未匹配到审批人：" + spec.nodeName());
            }
            boolean parallel = Consts.MODE_PARALLEL.equals(spec.mode());
            approvers = approvers.stream().sorted(java.util.Comparator.comparing(SysUser::getId))
                    .filter(u -> eligible(u.getId(), contract))
                    .limit(parallel ? Long.MAX_VALUE : 1L).toList();
            if (approvers.isEmpty()) {
                throw BizException.conflict("节点没有可处理本合同的审批人：" + spec.nodeName());
            }
            for (SysUser approver : approvers) {
                ApprovalNode node = new ApprovalNode();
                node.setInstanceId(instance.getId());
                node.setSeq(spec.seq());
                node.setNodeType(parallel ? Consts.NODE_TYPE_COUNTERSIGN : Consts.NODE_TYPE_APPROVAL);
                node.setNodeName(spec.nodeName());
                node.setApproverRole(spec.approverRole());
                node.setApproverId(approver.getId());
                node.setMode(parallel ? Consts.MODE_PARALLEL : Consts.MODE_SERIAL);
                node.setStatus(Consts.NODE_PENDING);
                node.setEscalated(0);
                nodeMapper.insert(node);
            }
        }
        return instance;
    }

    private boolean matches(ApprovalRoute route, Contract contract) {
        RouteConditions conditions = JsonUtils.fromJson(route.getConditions(), RouteConditions.class);
        if (conditions == null) {
            return false;
        }
        if (conditions.types() != null && !conditions.types().isEmpty()
                && !conditions.types().contains(contract.getType())) {
            return false;
        }
        if (conditions.amountMin() != null
                && (contract.getAmount() == null || contract.getAmount().compareTo(conditions.amountMin()) < 0)) {
            return false;
        }
        if (conditions.amountMax() != null
                && (contract.getAmount() == null || contract.getAmount().compareTo(conditions.amountMax()) >= 0)) {
            return false;
        }
        String risk = contract.getRiskLevel() == null ? Consts.RISK_NONE : contract.getRiskLevel();
        return conditions.riskLevels() == null || conditions.riskLevels().isEmpty()
                || conditions.riskLevels().contains(risk);
    }

    private List<SysUser> resolveApprovers(String roleCode, Contract contract) {
        if ("DEPT_HEAD".equals(roleCode)) {
            return orgService.findUsersByRole(roleCode, contract.getDeptId());
        }
        return orgService.findUsersByRole(roleCode, null);
    }

    // ---------- 审批动作 ----------

    @Transactional
    public ApprovalDetail approve(Long contractId, String comment) {
        Contract contract = contractMapper.lock(contractId);
        dataScopeService.assertContractAccess(contract);
        ApprovalInstance instance = runningInstance(contractId);
        ApprovalNode node = currentNodeOf(contractId, instance);
        node.setStatus(Consts.NODE_APPROVED);
        node.setAction(Consts.ACTION_APPROVE);
        node.setComment(comment);
        node.setActedAt(LocalDateTime.now());
        nodeMapper.updateById(node);
        auditService.record(Consts.AUDIT_APPROVAL, "approval_node", node.getId(),
                "审批通过（合同 " + contract.getContractNo() + "，节点 " + node.getNodeName() + "）");

        List<ApprovalNode> nodes = nodesOf(instance.getId());
        boolean groupDone = nodes.stream()
                .filter(n -> n.getSeq().equals(node.getSeq()))
                .allMatch(n -> Consts.NODE_APPROVED.equals(n.getStatus()));
        if (groupDone && nodes.stream().noneMatch(n -> Consts.NODE_PENDING.equals(n.getStatus()))) {
            instance.setStatus(Consts.INSTANCE_APPROVED);
            instance.setFinishedAt(LocalDateTime.now());
            instanceMapper.updateById(instance);
            String from = contract.getStatus();
            contract.setStatus(Consts.SIGNING);
            contractMapper.updateById(contract);
            auditService.record(Consts.AUDIT_STATUS_CHANGE, "contract", contract.getId(),
                    from + " -> " + Consts.SIGNING + "（审批链全部通过）");
        }
        return detail(contractId);
    }

    @Transactional
    public ApprovalDetail reject(Long contractId, String comment) {
        Contract contract = contractMapper.lock(contractId);
        dataScopeService.assertContractAccess(contract);
        ApprovalInstance instance = runningInstance(contractId);
        ApprovalNode node = currentNodeOf(contractId, instance);
        node.setStatus(Consts.NODE_REJECTED);
        node.setAction(Consts.ACTION_REJECT);
        node.setComment(comment);
        node.setActedAt(LocalDateTime.now());
        nodeMapper.updateById(node);
        nodeMapper.update(null, new UpdateWrapper<ApprovalNode>()
                .eq("instance_id", instance.getId())
                .eq("status", Consts.NODE_PENDING)
                .set("status", Consts.NODE_CANCELLED));
        instance.setStatus(Consts.INSTANCE_REJECTED);
        instance.setFinishedAt(LocalDateTime.now());
        instanceMapper.updateById(instance);

        String from = contract.getStatus();
        contract.setStatus(Consts.DRAFT);
        contract.setRiskLevel(null);
        contract.setRiskAcceptNote(null);
        contract.setRiskAcceptBy(null);
        contract.setRiskAcceptAt(null);
        contractMapper.updateById(contract);
        auditService.record(Consts.AUDIT_APPROVAL, "approval_node", node.getId(),
                "审批驳回（合同 " + contract.getContractNo() + "，节点 " + node.getNodeName() + "）");
        auditService.record(Consts.AUDIT_STATUS_CHANGE, "contract", contract.getId(),
                from + " -> " + Consts.DRAFT + "（审批驳回，退回发起人）");
        notificationService.create(contract.getOwnerId(), Consts.NOTIFY_APPROVAL_REJECTED,
                "合同被驳回", "合同 " + contract.getContractNo() + " 在节点 " + node.getNodeName() + " 被驳回，请修改后重新提交。",
                "contract", contract.getId());
        return detail(contractId);
    }

    /** 转办：仅可转办给同部门同角色人员 */
    @Transactional
    public NodeVO transfer(Long nodeId, TransferRequest request) {
        ApprovalNode node = requirePendingNode(nodeId);
        assertActor(node);
        SysUser current = orgService.requireUser(node.getApproverId());
        SysUser target = orgService.requireUser(request.toUserId());
        validateTarget(node, target);
        if (!current.getDeptId().equals(target.getDeptId())) {
            throw BizException.badRequest("仅可转办给同部门人员");
        }
        boolean sameRole = orgService.findUsersByRole(node.getApproverRole(), target.getDeptId()).stream()
                .anyMatch(u -> u.getId().equals(target.getId()));
        if (!sameRole) {
            throw BizException.badRequest("仅可转办给同角色人员");
        }
        node.setTransferFromId(node.getApproverId());
        node.setApproverId(target.getId());
        nodeMapper.updateById(node);
        auditService.record(Consts.AUDIT_APPROVAL, "approval_node", node.getId(),
                "转办给 " + target.getRealName() + (request.comment() == null ? "" : "，说明：" + request.comment()));
        return toNodeVO(node);
    }

    /** 委托：指定代理人并设定有效期 */
    @Transactional
    public NodeVO delegate(Long nodeId, DelegateRequest request) {
        ApprovalNode node = requirePendingNode(nodeId);
        assertActor(node);
        SysUser target = orgService.requireUser(request.toUserId());
        validateTarget(node, target);
        if (!DateUtils.parseDateTime(request.until(), "until").isAfter(LocalDateTime.now())) {
            throw BizException.badRequest("委托有效期必须晚于当前时间");
        }
        node.setDelegateFromId(node.getApproverId());
        node.setApproverId(target.getId());
        node.setDelegateUntil(DateUtils.parseDateTime(request.until(), "until"));
        nodeMapper.updateById(node);
        auditService.record(Consts.AUDIT_APPROVAL, "approval_node", node.getId(),
                "委托给 " + target.getRealName() + "，有效期至 " + request.until());
        return toNodeVO(node);
    }

    /** 临时加签：在当前节点追加审批人，全部通过后方可进入下一节点 */
    @Transactional
    public NodeVO addSigner(Long contractId, AddSignerRequest request) {
        Contract contract = contractMapper.lock(contractId);
        dataScopeService.assertContractAccess(contract);
        ApprovalInstance instance = runningInstance(contractId);
        ApprovalNode current = currentNodeOf(contractId, instance);
        SysUser target = orgService.requireUser(request.userId());
        if (!eligible(target.getId(), contract) || nodesOf(instance.getId()).stream()
                .anyMatch(n -> current.getSeq().equals(n.getSeq()) && target.getId().equals(effectiveActor(n)))) {
            throw BizException.badRequest("加签人无权审批本合同或已在当前环节");
        }
        ApprovalNode node = new ApprovalNode();
        node.setInstanceId(instance.getId());
        node.setSeq(current.getSeq());
        node.setNodeType(Consts.NODE_TYPE_ADD_SIGN);
        node.setNodeName("加签");
        node.setApproverRole("ADD_SIGN");
        node.setApproverId(target.getId());
        node.setMode(Consts.MODE_PARALLEL);
        node.setStatus(Consts.NODE_PENDING);
        node.setEscalated(0);
        nodeMapper.insert(node);
        auditService.record(Consts.AUDIT_APPROVAL, "approval_node", node.getId(),
                "加签 " + target.getRealName() + "（合同 " + contract.getContractNo() + "）");
        return toNodeVO(node);
    }

    // ---------- 查询 ----------

    private boolean eligible(Long userId, Contract contract) {
        var login = loginUserLoader.load(userId);
        return login != null && login.hasPerm(com.aiclm.common.Perms.APPROVAL_WRITE)
                && dataScopeService.canAccess(login, contract);
    }

    private void validateTarget(ApprovalNode node, SysUser target) {
        Contract contract = requireContract(instanceMapper.selectById(node.getInstanceId()).getContractId());
        if (!eligible(target.getId(), contract) || nodesOf(node.getInstanceId()).stream()
                .anyMatch(n -> node.getSeq().equals(n.getSeq()) && target.getId().equals(effectiveActor(n)))) {
            throw BizException.badRequest("目标用户无权审批本合同或已在当前环节");
        }
        if (node.getDelegateFromId() != null && node.getDelegateUntil() != null
                && node.getDelegateUntil().isAfter(LocalDateTime.now())) {
            throw BizException.conflict("委托期间不能再次转办或委托");
        }
    }

    private Long effectiveActor(ApprovalNode node) {
        if (Consts.NODE_PENDING.equals(node.getStatus()) && node.getDelegateFromId() != null
                && node.getDelegateUntil() != null && !node.getDelegateUntil().isAfter(LocalDateTime.now())) {
            return node.getDelegateFromId();
        }
        return node.getApproverId();
    }

    public ApprovalDetail detail(Long contractId) {
        dataScopeService.assertContractAccess(requireContract(contractId));
        ApprovalInstance instance = instanceMapper.selectOne(new QueryWrapper<ApprovalInstance>()
                .eq("contract_id", contractId).orderByDesc("id").last("limit 1"));
        if (instance == null) {
            throw BizException.notFound("该合同暂无审批实例");
        }
        return toDetail(instance);
    }

    public List<ApprovalDetail> history(Long contractId) {
        dataScopeService.assertContractAccess(requireContract(contractId));
        return instanceMapper.selectList(new QueryWrapper<ApprovalInstance>()
                .eq("contract_id", contractId).orderByDesc("id")).stream().map(this::toDetail).toList();
    }

    private ApprovalDetail toDetail(ApprovalInstance instance) {
        Long contractId = instance.getContractId();
        ApprovalRoute route = routeMapper.selectById(instance.getRouteId());
        return new ApprovalDetail(instance.getId(), contractId, instance.getStatus(),
                route == null ? null : route.getName(), DateUtils.format(instance.getStartedAt()),
                DateUtils.format(instance.getFinishedAt()), nodesOf(instance.getId()).stream()
                .map(this::toNodeVO).toList());
    }

    public String currentStatus(Long contractId) {
        ApprovalInstance instance = instanceMapper.selectOne(new QueryWrapper<ApprovalInstance>()
                .eq("contract_id", contractId).orderByDesc("id").last("limit 1"));
        return instance == null ? null : instance.getStatus();
    }

    /** 待我审批：仅当前流转中的节点 */
    public PageResult<PendingApprovalVO> pendingForCurrentUser(int page, int size) {
        Long userId = UserContextHolder.require().getUserId();
        List<ApprovalNode> pending = nodeMapper.selectList(new QueryWrapper<ApprovalNode>()
                .and(w -> w.eq("approver_id", userId).or().eq("delegate_from_id", userId))
                .eq("status", Consts.NODE_PENDING)
                .orderByAsc("id"));
        List<PendingApprovalVO> all = new ArrayList<>();
        for (ApprovalNode node : pending) {
            if (!userId.equals(effectiveActor(node))) continue;
            ApprovalInstance instance = instanceMapper.selectById(node.getInstanceId());
            if (instance == null || !Consts.INSTANCE_RUNNING.equals(instance.getStatus())) {
                continue;
            }
            List<ApprovalNode> nodes = nodesOf(instance.getId());
            Integer currentSeq = currentSeq(nodes);
            if (currentSeq == null || !currentSeq.equals(node.getSeq())) {
                continue;
            }
            Contract contract = contractMapper.selectById(instance.getContractId());
            if (contract == null || !dataScopeService.canAccess(UserContextHolder.require(), contract)) {
                continue;
            }
            all.add(new PendingApprovalVO(node.getId(), contract.getId(), contract.getContractNo(),
                    contract.getTitle(), contract.getType(), contract.getAmount(), contract.getRiskLevel(),
                    node.getNodeName(), node.getSeq(), DateUtils.format(instance.getStartedAt())));
        }
        size = Math.max(1, Math.min(200, size));
        int from = (int) Math.min(all.size(), (Math.max(1, page) - 1L) * size);
        int to = Math.min(all.size(), from + size);
        List<PendingApprovalVO> list = from >= all.size() ? List.of() : all.subList(from, to);
        return new PageResult<>(all.size(), list);
    }

    /** 审批超时巡检：返回停留超时的当前节点 */
    public List<ApprovalNode> timeoutNodes(int hours) {
        LocalDateTime deadline = LocalDateTime.now().minusHours(hours);
        List<ApprovalNode> result = new ArrayList<>();
        List<ApprovalInstance> running = instanceMapper.selectList(new QueryWrapper<ApprovalInstance>()
                .eq("status", Consts.INSTANCE_RUNNING));
        for (ApprovalInstance instance : running) {
            List<ApprovalNode> nodes = nodesOf(instance.getId());
            Integer currentSeq = currentSeq(nodes);
            if (currentSeq == null) {
                continue;
            }
            nodes.stream()
                    .filter(n -> n.getSeq().equals(currentSeq))
                    .filter(n -> n.getCreatedAt() != null && n.getCreatedAt().isBefore(deadline))
                    .forEach(result::add);
        }
        return result;
    }

    public void markEscalated(ApprovalNode node) {
        nodeMapper.update(null, new UpdateWrapper<ApprovalNode>()
                .eq("id", node.getId())
                .set("escalated", 1));
    }

    // ---------- 内部工具 ----------

    private ApprovalNode currentNodeOf(Long contractId, ApprovalInstance instance) {
        List<ApprovalNode> nodes = nodesOf(instance.getId());
        Integer currentSeq = currentSeq(nodes);
        if (currentSeq == null) {
            throw BizException.conflict("当前没有待处理节点");
        }
        Long userId = UserContextHolder.require().getUserId();
        ApprovalNode node = nodes.stream()
                .filter(n -> n.getSeq().equals(currentSeq))
                .filter(n -> Consts.NODE_PENDING.equals(n.getStatus()))
                .filter(n -> userId.equals(effectiveActor(n)))
                .findFirst()
                .orElseThrow(() -> BizException.forbidden("当前节点无您的审批任务"));
        node.setApproverId(userId);
        return node;
    }

    private Integer currentSeq(List<ApprovalNode> nodes) {
        return nodes.stream()
                .filter(n -> Consts.NODE_PENDING.equals(n.getStatus()))
                .map(ApprovalNode::getSeq)
                .min(Integer::compareTo)
                .orElse(null);
    }

    private List<ApprovalNode> nodesOf(Long instanceId) {
        return nodeMapper.selectList(new QueryWrapper<ApprovalNode>()
                .eq("instance_id", instanceId).orderByAsc("seq", "id"));
    }

    private ApprovalInstance runningInstance(Long contractId) {
        ApprovalInstance instance = instanceMapper.selectOne(new QueryWrapper<ApprovalInstance>()
                .eq("contract_id", contractId)
                .eq("status", Consts.INSTANCE_RUNNING)
                .orderByDesc("id")
                .last("limit 1"));
        if (instance == null) {
            throw BizException.conflict("该合同当前没有进行中的审批");
        }
        return instance;
    }

    private ApprovalNode requirePendingNode(Long nodeId) {
        ApprovalNode node = nodeMapper.selectOne(new QueryWrapper<ApprovalNode>()
                .eq("id", nodeId).last("FOR UPDATE"));
        if (node == null) {
            throw BizException.notFound("审批节点不存在：" + nodeId);
        }
        if (!Consts.NODE_PENDING.equals(node.getStatus())) {
            throw BizException.conflict("该节点已处理，无法再次操作");
        }
        ApprovalInstance instance = instanceMapper.selectById(node.getInstanceId());
        if (instance == null || !Consts.INSTANCE_RUNNING.equals(instance.getStatus())) {
            throw BizException.conflict("审批实例已结束");
        }
        List<ApprovalNode> nodes = nodesOf(instance.getId());
        Integer currentSeq = currentSeq(nodes);
        if (currentSeq == null || !currentSeq.equals(node.getSeq())) {
            throw BizException.conflict("该节点尚未流转到当前审批环节");
        }
        return node;
    }

    private void assertActor(ApprovalNode node) {
        Long userId = UserContextHolder.require().getUserId();
        dataScopeService.assertContractAccess(requireContract(instanceMapper.selectById(node.getInstanceId()).getContractId()));
        if (!userId.equals(effectiveActor(node))) {
            throw BizException.forbidden("仅当前审批人可执行该操作");
        }
        node.setApproverId(userId);
    }

    private Contract requireContract(Long contractId) {
        Contract contract = contractMapper.selectById(contractId);
        if (contract == null) {
            throw BizException.notFound("合同不存在：" + contractId);
        }
        return contract;
    }

    private RouteVO toRouteVO(ApprovalRoute route) {
        return new RouteVO(route.getId(), route.getName(), route.getPriority(),
                JsonUtils.fromJson(route.getConditions(), RouteConditions.class),
                JsonUtils.fromJson(route.getNodes(), new TypeReference<List<RouteNodeSpec>>() {
                }),
                route.getEnabled());
    }

    private NodeVO toNodeVO(ApprovalNode node) {
        return new NodeVO(node.getId(), node.getSeq(), node.getNodeType(), node.getNodeName(),
                node.getApproverRole(), effectiveActor(node), orgService.userName(effectiveActor(node)),
                node.getMode(), node.getStatus(), node.getAction(), node.getComment(),
                DateUtils.format(node.getActedAt()), DateUtils.format(node.getDelegateUntil()), node.getEscalated());
    }
}
