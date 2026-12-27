package com.aiclm.dto;

import com.aiclm.entity.Contract;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 合同起草、查询与详情相关请求与响应
 */
public final class ContractDtos {

    private ContractDtos() {
    }

    public record PartyOption(Long id, String name, boolean blacklisted) {
    }

    /** 付款节点：比例（百分比）、约定日期、付款条件 */
    public record PaymentPlanItem(BigDecimal ratio, String dueDate, String condition) {
    }

    /** 交付节点：批次、约定日期 */
    public record DeliveryPlanItem(String batch, String dueDate) {
    }

    /** 验收节点：验收标准、约定日期 */
    public record AcceptancePlanItem(String standard, String dueDate) {
    }

    /** 合同要素：自由文本要素 + 三类节点计划 */
    public record ContractElements(Map<String, String> extra, List<@NotNull PaymentPlanItem> paymentPlan,
                                   List<@NotNull DeliveryPlanItem> deliveryPlan, List<@NotNull AcceptancePlanItem> acceptancePlan) {
    }

    public record CreateContractRequest(@NotBlank @jakarta.validation.constraints.Size(max = 200) String title, @NotBlank String type, Long templateId,
                                        @NotNull Long partyId, @jakarta.validation.constraints.Digits(integer = 16, fraction = 2) BigDecimal amount, String startDate,
                                        String expireDate, @jakarta.validation.Valid ContractElements elements, String content) {
    }

    public record UpdateContractRequest(String title, String type, Long templateId, Long partyId, @jakarta.validation.constraints.Digits(integer = 16, fraction = 2) BigDecimal amount,
                                        String startDate, String expireDate, @jakarta.validation.Valid ContractElements elements,
                                        String content) {
    }

    /** 归档检索的七个组合条件 */
    public record ContractQuery(Integer page, Integer size, String contractNo, String partyName,
                                BigDecimal amountMin, BigDecimal amountMax, String signDateFrom, String signDateTo,
                                String type, String status, String riskLevel, String keyword) {
    }

    public record ContractListItem(Long id, String contractNo, String title, String type, BigDecimal amount,
                                   String partyName, String status, String riskLevel, String ownerName,
                                   String deptName, String signDate, String expireDate, Integer performanceAbnormal,
                                   String createdAt, String updatedAt) {
    }

    public record VersionVO(Long id, Integer versionNo, Long templateId, Integer frozen, String createdByName,
                            String createdAt) {
    }

    public record ContractDetail(Contract contract, String partyName, String partyContact, String ownerName,
                                 String deptName, String content, @jakarta.validation.Valid ContractElements elements,
                                 List<String> placeholders, List<VersionVO> versions, String latestReviewStatus,
                                 Integer pendingRiskCount, String approvalStatus, List<String> allowedActions) {
    }
}
