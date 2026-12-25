package com.aiclm.job;

import com.aiclm.common.AuditService;
import com.aiclm.common.Consts;
import com.aiclm.entity.ApprovalNode;
import com.aiclm.entity.SysUser;
import com.aiclm.service.ApprovalService;
import com.aiclm.service.ConfigService;
import com.aiclm.service.NotificationService;
import com.aiclm.service.OrgService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 审批超时：停留超过配置时限自动提醒审批人，超升级时限升级至其上级
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ApprovalTimeoutJob {

    private final ApprovalService approvalService;
    private final NotificationService notificationService;
    private final OrgService orgService;
    private final ConfigService configService;
    private final AuditService auditService;

    @Scheduled(cron = "${app.job.approval-timeout-cron}")
    public void run() {
        int timeoutHours = configService.getInt("approval.timeout_hours", 48);
        int escalateHours = configService.getInt("approval.escalate_hours", 96);

        for (ApprovalNode node : approvalService.timeoutNodes(timeoutHours)) {
            if (notificationService.exists(Consts.NOTIFY_APPROVAL_TIMEOUT, "approval_node", node.getId(),
                    node.getApproverId())) {
                continue;
            }
            notificationService.create(node.getApproverId(), Consts.NOTIFY_APPROVAL_TIMEOUT, "审批超时提醒",
                    "审批节点「" + node.getNodeName() + "」已停留超过 " + timeoutHours + " 小时，请尽快处理。",
                    "approval_node", node.getId());
            auditService.recordAs(null, Consts.AUDIT_APPROVAL, "approval_node", node.getId(),
                    "审批节点停留超过 " + timeoutHours + " 小时，已自动提醒");
        }

        for (ApprovalNode node : approvalService.timeoutNodes(escalateHours)) {
            if (node.getEscalated() != null && node.getEscalated() == 1) {
                continue;
            }
            List<SysUser> targets = orgService.findParentDeptHeads(
                    orgService.requireUser(node.getApproverId()).getDeptId());
            if (targets.isEmpty()) {
                targets = orgService.findUsersByRole("LEGAL_DIRECTOR", null);
            }
            for (SysUser target : targets) {
                notificationService.create(target.getId(), Consts.NOTIFY_APPROVAL_ESCALATE, "审批超时升级",
                        "审批节点「" + node.getNodeName() + "」已停留超过 " + escalateHours + " 小时，已升级至您处理。",
                        "approval_node", node.getId());
            }
            approvalService.markEscalated(node);
            auditService.recordAs(null, Consts.AUDIT_APPROVAL, "approval_node", node.getId(),
                    "审批节点停留超过 " + escalateHours + " 小时，已升级至上级");
            log.info("审批节点 {} 超时升级", node.getId());
        }
    }
}
