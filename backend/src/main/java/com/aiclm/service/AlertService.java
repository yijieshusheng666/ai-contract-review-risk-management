package com.aiclm.service;

import com.aiclm.common.AuditService;
import com.aiclm.common.Consts;
import com.aiclm.common.DateUtils;
import com.aiclm.common.JsonUtils;
import com.aiclm.common.PageResult;
import com.aiclm.common.UserContextHolder;
import com.aiclm.dto.PerformanceDtos.AlertQuery;
import com.aiclm.dto.PerformanceDtos.AlertVO;
import com.aiclm.entity.AlertRecord;
import com.aiclm.entity.Contract;
import com.aiclm.entity.PerformanceNode;
import com.aiclm.entity.SysUser;
import com.aiclm.mapper.AlertRecordMapper;
import com.aiclm.mapper.ContractMapper;
import com.aiclm.mapper.PerformanceNodeMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 预警调度：三级预警（到期前 30/7/1 天）、逾期标记与升级、失败重试与待办兜底
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AlertService {

    private final AlertRecordMapper alertMapper;
    private final PerformanceNodeMapper nodeMapper;
    private final ContractMapper contractMapper;
    private final NotificationService notificationService;
    private final EmailSender emailSender;
    private final OrgService orgService;
    private final ConfigService configService;
    private final DataScopeService dataScopeService;
    private final AuditService auditService;

    /** 扫描全部待处理节点，按策略生成预警（同一节点、级别、接收人、渠道只生成一次） */
    public int scan() {
        LocalDate today = LocalDate.now();
        List<PerformanceNode> pending = nodeMapper.selectList(new QueryWrapper<PerformanceNode>()
                .eq("status", Consts.PERF_PENDING));
        int created = 0;
        for (PerformanceNode node : pending) {
            Contract contract = contractMapper.selectById(node.getContractId());
            if (contract == null
                    || List.of(Consts.TERMINATED, Consts.ARCHIVED).contains(contract.getStatus())) {
                continue;
            }
            long days = ChronoUnit.DAYS.between(today, node.getDueDate());
            if (days == 30) {
                created += createAlerts(node, contract, Consts.ALERT_LEVEL_30,
                        List.of(node.getOwnerId()), Set.of());
            } else if (days == 7) {
                // 二次提醒并抄送部门负责人
                Set<Long> cc = ccDeptHeads(contract);
                created += createAlerts(node, contract, Consts.ALERT_LEVEL_7,
                        receiversWith(node, cc), cc);
            } else if (days == 1) {
                // 紧急提醒并抄送法务
                Set<Long> cc = ccLegal();
                created += createAlerts(node, contract, Consts.ALERT_LEVEL_1,
                        receiversWith(node, cc), cc);
            } else if (days < 0) {
                markAbnormal(contract);
                created += createAlerts(node, contract, Consts.ALERT_LEVEL_OVERDUE,
                        List.of(node.getOwnerId()), Set.of());
                int graceDays = configService.getInt("performance.grace_days", 15);
                if (-days > graceDays) {
                    created += createAlerts(node, contract, Consts.ALERT_LEVEL_ESCALATE,
                            legalUsers(), Set.of());
                    auditService.recordAs(null, Consts.AUDIT_EDIT, "performance_node", node.getId(),
                            "节点逾期超过宽限期 " + graceDays + " 天，升级至法务");
                }
            }
        }
        return created;
    }

    /** 失败重试：重试三次仍失败则标记为投递失败，在预警列表中以待办形式兜底 */
    public int retryFailed() {
        int retryMax = configService.getInt("alert.retry_max", 3);
        List<AlertRecord> alerts = alertMapper.selectList(new QueryWrapper<AlertRecord>()
                .eq("status", Consts.ALERT_FAILED)
                .lt("retry_count", retryMax));
        for (AlertRecord alert : alerts) {
            attempt(alert, false);
        }
        return alerts.size();
    }

    public PageResult<AlertVO> list(AlertQuery query) {
        QueryWrapper<AlertRecord> wrapper = new QueryWrapper<>();
        if (query.status() != null && !query.status().isBlank()) {
            wrapper.eq("status", query.status());
        }
        List<Long> nodeIds = scopedNodeIds(query.contractId());
        if (nodeIds != null) {
            if (nodeIds.isEmpty()) {
                return new PageResult<>(0, List.of());
            }
            wrapper.in("node_id", nodeIds);
        }
        wrapper.orderByDesc("id");
        int page = query.page() == null || query.page() < 1 ? 1 : query.page();
        int size = query.size() == null || query.size() < 1 ? 20 : Math.min(query.size(), 200);
        Page<AlertRecord> result = alertMapper.selectPage(new Page<>(page, size), wrapper);

        Set<Long> ids = result.getRecords().stream().map(AlertRecord::getNodeId).collect(Collectors.toSet());
        Map<Long, PerformanceNode> nodes = ids.isEmpty() ? Map.of()
                : nodeMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(PerformanceNode::getId, n -> n, (a, b) -> a));
        Set<Long> contractIds = nodes.values().stream().map(PerformanceNode::getContractId)
                .collect(Collectors.toSet());
        Map<Long, Contract> contracts = contractIds.isEmpty() ? Map.of()
                : contractMapper.selectBatchIds(contractIds).stream()
                .collect(Collectors.toMap(Contract::getId, c -> c, (a, b) -> a));

        List<AlertVO> list = result.getRecords().stream().map(alert -> {
            PerformanceNode node = nodes.get(alert.getNodeId());
            Contract contract = node == null ? null : contracts.get(node.getContractId());
            return new AlertVO(alert.getId(), alert.getNodeId(),
                    contract == null ? null : contract.getId(),
                    contract == null ? null : contract.getContractNo(),
                    contract == null ? null : contract.getTitle(),
                    node == null ? null : node.getNodeName(), alert.getLevel(), alert.getChannel(),
                    alert.getReceiverId(), orgService.userName(alert.getReceiverId()), alert.getCc(),
                    alert.getContent(), alert.getStatus(), alert.getRetryCount(),
                    DateUtils.format(alert.getSentAt()), DateUtils.format(alert.getReadAt()),
                    DateUtils.format(alert.getCreatedAt()));
        }).toList();
        return new PageResult<>(result.getTotal(), list);
    }

    // ---------- 内部工具 ----------

    private int createAlerts(PerformanceNode node, Contract contract, int level, List<Long> receivers,
                             Set<Long> ccReceivers) {
        List<String> channels = resolveChannels(node);
        String content = buildContent(node, contract, level);
        int created = 0;
        for (Long receiver : receivers) {
            for (String channel : channels) {
                if (exists(node.getId(), level, receiver, channel)) {
                    continue;
                }
                AlertRecord alert = new AlertRecord();
                alert.setNodeId(node.getId());
                alert.setLevel(level);
                alert.setChannel(channel);
                alert.setReceiverId(receiver);
                alert.setCc(ccReceivers.contains(receiver) ? 1 : 0);
                alert.setContent(content);
                alert.setStatus(Consts.ALERT_PENDING);
                alert.setRetryCount(0);
                try {
                    alertMapper.insert(alert);
                } catch (org.springframework.dao.DuplicateKeyException alreadyScheduled) {
                    continue;
                }
                attempt(alert, true);
                created++;
            }
        }
        return created;
    }

    private void attempt(AlertRecord alert, boolean initial) {
        try {
            send(alert);
            alert.setStatus(Consts.ALERT_SENT);
            alert.setSentAt(LocalDateTime.now());
        } catch (Exception e) {
            alert.setStatus(Consts.ALERT_FAILED);
            if (!initial) {
                alert.setRetryCount((alert.getRetryCount() == null ? 0 : alert.getRetryCount()) + 1);
            }
            log.warn("预警投递失败，记录 {}，渠道 {}，原因：{}", alert.getId(), alert.getChannel(), e.getMessage());
        }
        alertMapper.updateById(alert);
    }

    private void send(AlertRecord alert) {
        String title = "履约节点预警（" + levelLabel(alert.getLevel()) + "）";
        switch (alert.getChannel()) {
            case Consts.CHANNEL_INNER -> notificationService.create(alert.getReceiverId(), Consts.NOTIFY_ALERT,
                    title, alert.getContent(), "performance_node", alert.getNodeId());
            case Consts.CHANNEL_EMAIL -> {
                SysUser user = orgService.requireUser(alert.getReceiverId());
                emailSender.send(user.getEmail(), title, alert.getContent());
            }
            case Consts.CHANNEL_SMS -> throw new IllegalStateException("短信网关未接入");
            default -> throw new IllegalStateException("未知预警渠道：" + alert.getChannel());
        }
    }

    private boolean exists(Long nodeId, int level, Long receiverId, String channel) {
        Long count = alertMapper.selectCount(new QueryWrapper<AlertRecord>()
                .eq("node_id", nodeId)
                .eq("level", level)
                .eq("receiver_id", receiverId)
                .eq("channel", channel));
        return count != null && count > 0;
    }

    private List<String> resolveChannels(PerformanceNode node) {
        Set<String> channels = new LinkedHashSet<>();
        Map<String, Object> policy = JsonUtils.fromJson(node.getRemindPolicy(),
                new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {
                });
        if (policy != null && policy.get("channels") instanceof List<?> list) {
            list.forEach(item -> channels.add(String.valueOf(item)));
        }
        if (channels.isEmpty()) {
            for (String channel : configService.getString("alert.channels", Consts.CHANNEL_INNER).split(",")) {
                if (!channel.isBlank()) {
                    channels.add(channel.trim());
                }
            }
        }
        boolean smsEnabled = configService.getBoolean("alert.sms_enabled", false);
        boolean nodeSms = policy != null && Boolean.TRUE.equals(policy.get("sms"));
        if (smsEnabled && nodeSms) {
            channels.add(Consts.CHANNEL_SMS);
        }
        return new ArrayList<>(channels);
    }

    private String buildContent(PerformanceNode node, Contract contract, int level) {
        String base = "合同 " + contract.getContractNo() + "（" + contract.getTitle() + "）的履约节点「"
                + node.getNodeName() + "」";
        long days = ChronoUnit.DAYS.between(LocalDate.now(), node.getDueDate());
        return switch (level) {
            case Consts.ALERT_LEVEL_30 -> base + "将于 30 天后到期（到期日 "
                    + DateUtils.format(node.getDueDate()) + "），请提前安排。";
            case Consts.ALERT_LEVEL_7 -> base + "将于 7 天后到期（到期日 "
                    + DateUtils.format(node.getDueDate()) + "），请及时处理。";
            case Consts.ALERT_LEVEL_1 -> base + "将于明日到期（到期日 "
                    + DateUtils.format(node.getDueDate()) + "），请立即处理。";
            case Consts.ALERT_LEVEL_OVERDUE -> base + "已逾期 " + (-days) + " 天，合同已标记为履约异常。";
            case Consts.ALERT_LEVEL_ESCALATE -> base + "已逾期 " + (-days) + " 天，超过宽限期，已升级至法务。";
            default -> base + "需要处理。";
        };
    }

    private String levelLabel(int level) {
        return switch (level) {
            case Consts.ALERT_LEVEL_30 -> "到期前 30 天";
            case Consts.ALERT_LEVEL_7 -> "到期前 7 天";
            case Consts.ALERT_LEVEL_1 -> "到期前 1 天";
            case Consts.ALERT_LEVEL_OVERDUE -> "已逾期";
            case Consts.ALERT_LEVEL_ESCALATE -> "逾期升级";
            default -> "提醒";
        };
    }

    private void markAbnormal(Contract contract) {
        if (contract.getPerformanceAbnormal() != null && contract.getPerformanceAbnormal() == 1) {
            return;
        }
        contractMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<Contract>()
                .eq("id", contract.getId()).eq("status", Consts.PERFORMING).set("performance_abnormal", 1));
        auditService.recordAs(null, Consts.AUDIT_EDIT, "contract", contract.getId(),
                "履约节点逾期，合同标记为履约异常");
    }

    private List<Long> receiversWith(PerformanceNode node, Set<Long> extra) {
        Set<Long> ids = new LinkedHashSet<>();
        ids.add(node.getOwnerId());
        ids.addAll(extra);
        return new ArrayList<>(ids);
    }

    private Set<Long> ccDeptHeads(Contract contract) {
        return orgService.findUsersByRole("DEPT_HEAD", contract.getDeptId()).stream()
                .map(SysUser::getId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private Set<Long> ccLegal() {
        return legalUsers().stream().collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private List<Long> legalUsers() {
        List<Long> ids = new ArrayList<>();
        orgService.findUsersByRole("LEGAL_REVIEWER", null).forEach(u -> ids.add(u.getId()));
        orgService.findUsersByRole("LEGAL_DIRECTOR", null).forEach(u -> ids.add(u.getId()));
        return ids;
    }

    private List<Long> scopedNodeIds(Long contractId) {
        var user = UserContextHolder.require();
        List<Long> contractIds = null;
        if (contractId != null) {
            contractIds = List.of(contractId);
        }
        if (!Consts.SCOPE_ALL.equals(user.getDataScope())) {
            QueryWrapper<Contract> scopeWrapper = new QueryWrapper<Contract>().select("id");
            dataScopeService.applyScope(scopeWrapper);
            List<Long> scoped = contractMapper.selectList(scopeWrapper).stream()
                    .map(Contract::getId).toList();
            contractIds = contractIds == null ? scoped
                    : contractIds.stream().filter(scoped::contains).toList();
        }
        if (contractIds == null) {
            return null;
        }
        if (contractIds.isEmpty()) {
            return List.of();
        }
        return nodeMapper.selectList(new QueryWrapper<PerformanceNode>()
                        .select("id").in("contract_id", contractIds)).stream()
                .map(PerformanceNode::getId)
                .toList();
    }
}
