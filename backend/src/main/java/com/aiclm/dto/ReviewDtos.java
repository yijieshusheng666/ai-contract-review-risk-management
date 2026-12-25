package com.aiclm.dto;

import jakarta.validation.constraints.NotBlank;

import java.math.BigDecimal;
import java.util.List;

/**
 * AI 审查与人工复核相关请求与响应
 */
public final class ReviewDtos {

    private ReviewDtos() {
    }

    public record ClauseVO(Integer seq, String clauseNo, String clauseText, Integer startOffset, Integer endOffset,
                           String clauseType, String semanticStatus) {
    }

    public record ElementVO(String clauseNo, String elementType, String elementValue, String source) {
    }

    public record RiskItemVO(Long id, String clauseNo, String clauseText, Long ruleId, String ruleName,
                             String riskLevel, String riskDesc, String suggestion, String reviewResult,
                             String modifiedText, String reviewerName, String rejectReason, String reviewedAt,
                             String legalBasis, String basisUrl) {
    }

    /** 复核统计：采纳率作为规则库优化依据 */
    public record ReviewStats(int total, int reviewed, int accepted, int modified, int rejected, double adoptionRate) {
    }

    public record ReviewDetail(Long taskId, Long contractId, Long versionId, Integer versionNo, String status,
                               Integer retryCount, Boolean semanticAvailable, String modelName, String errorMsg,
                               String startedAt, String finishedAt, int clauseCount, List<ClauseVO> clauses,
                               List<ElementVO> elements, List<RiskItemVO> riskItems, ReviewStats stats,
                               int semanticIncompleteCount, String semanticNotice) {
    }

    public record RiskReviewRequest(@NotBlank String reviewResult, String rejectReason, String modifiedText) {
    }

    public record ReviewPassRequest(String riskAcceptNote) {
    }

    public record PendingReviewVO(Long contractId, String contractNo, String title, String type, BigDecimal amount,
                                  String riskLevel, int unreviewedCount, int highRiskCount, String ownerName,
                                  String updatedAt) {
    }
}
