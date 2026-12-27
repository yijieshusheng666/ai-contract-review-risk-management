package com.aiclm.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;

/**
 * 用印签署、履约台账、预警、变更相关请求与响应
 */
public final class PerformanceDtos {

    private PerformanceDtos() {
    }

    public record NodeVO(Long id, Long contractId, String contractNo, String contractTitle, String nodeType,
                         String nodeName, String dueDate, BigDecimal amount, BigDecimal ratio, Long ownerId,
                         String ownerName, String status, String remindPolicy, String finishNote, String evidence,
                         String finishedAt, Integer abnormal, Long daysUntilDue) {
    }

    public record NodeCreateRequest(@NotBlank @jakarta.validation.constraints.Pattern(regexp = "PAYMENT|DELIVERY|ACCEPTANCE|EXPIRY") String nodeType, @NotBlank String nodeName, @NotBlank String dueDate,
                                    @jakarta.validation.constraints.PositiveOrZero @jakarta.validation.constraints.Digits(integer = 16, fraction = 2) BigDecimal amount, Long ownerId, String remindPolicy) {
    }

    public record NodeUpdateRequest(String dueDate, Long ownerId, String remindPolicy, String status,
                                    String finishNote, Long evidence) {
    }

    public record LedgerQuery(Integer page, Integer size, String status, Boolean overdueOnly, Boolean abnormalOnly,
                              Long contractId, String nodeType, String keyword, Integer dueIn) {
    }

    public record AlertVO(Long id, Long nodeId, Long contractId, String contractNo, String contractTitle,
                          String nodeName, Integer level, String channel, Long receiverId, String receiverName,
                          Integer cc, String content, String status, Integer retryCount, String sentAt, String readAt,
                          String createdAt) {
    }

    public record AlertQuery(Integer page, Integer size, String status, Long contractId) {
    }

    public record NotificationVO(Long id, String type, String title, String content, String targetType, Long targetId,
                                 String readAt, String createdAt) {
    }

    public record SealRequest(@NotBlank String sealType, @NotNull @jakarta.validation.constraints.Positive Integer sealCount, String sealTime,
                              String paperLocation, @NotBlank String operationPassword) {
    }

    public record SignRequest(@NotBlank String signDate, @NotNull(message = "请上传并选择签署完成件") Long attachmentId) {
    }

    public record SignCallbackRequest(String signDate, String fileUrl, @NotBlank String status, Long attachmentId) {
    }

    public record ChangeRequest(@NotBlank @jakarta.validation.constraints.Pattern(regexp = "AMOUNT|TERM|NODE|SUPPLEMENT") String changeType, @NotBlank String title, String content,
                                @jakarta.validation.constraints.Positive @jakarta.validation.constraints.Digits(integer = 16, fraction = 2) BigDecimal amount, String expireDate,
                                List<@NotNull @jakarta.validation.Valid NodeCreateRequest> newNodes) {
    }

    public record ChangeVO(Long id, String changeType, String title, String content, BigDecimal amountBefore,
                           BigDecimal amountAfter, String expireBefore, String expireAfter, String createdByName,
                           String createdAt) {
    }

    public record TerminateRequest(@NotBlank String title, String content) {
    }

    public record ContentUpdateRequest(@NotBlank String content) {
    }

    public record AttachmentVO(Long id, Long contractId, String category, String fileName, Long fileSize,
                               String contentType, String createdAt) {
    }
}
