package com.aiclm.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;

/**
 * 审批流转相关请求与响应
 */
public final class ApprovalDtos {

    private ApprovalDtos() {
    }

    public record NodeVO(Long id, Integer seq, String nodeType, String nodeName, String approverRole, Long approverId,
                         String approverName, String mode, String status, String action, String comment,
                         String actedAt, String delegateUntil, Integer escalated) {
    }

    public record ApprovalDetail(Long instanceId, Long contractId, String status, String routeName, String startedAt,
                                 String finishedAt, List<NodeVO> nodes) {
    }

    public record ApproveRequest(String comment) {
    }

    public record RejectRequest(@NotBlank String comment) {
    }

    public record TransferRequest(@NotNull Long toUserId, String comment) {
    }

    public record DelegateRequest(@NotNull Long toUserId, @NotBlank String until, String comment) {
    }

    public record AddSignerRequest(@NotNull Long userId, String comment) {
    }

    public record PendingApprovalVO(Long nodeId, Long contractId, String contractNo, String title, String type,
                                    BigDecimal amount, String riskLevel, String nodeName, Integer seq,
                                    String startedAt) {
    }

    public record RouteNodeSpec(Integer seq, String nodeName, String approverRole, String mode) {
    }

    public record RouteConditions(List<String> types, BigDecimal amountMin, BigDecimal amountMax,
                                  List<String> riskLevels) {
    }

    public record RouteSaveRequest(@NotBlank String name, @NotNull Integer priority,
                                   @NotNull RouteConditions conditions, @NotEmpty List<RouteNodeSpec> nodes,
                                   Integer enabled) {
    }

    public record RouteVO(Long id, String name, Integer priority, RouteConditions conditions,
                          List<RouteNodeSpec> nodes, Integer enabled) {
    }
}
