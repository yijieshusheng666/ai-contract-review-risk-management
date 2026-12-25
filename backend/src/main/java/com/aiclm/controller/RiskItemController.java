package com.aiclm.controller;

import com.aiclm.common.ApiResponse;
import com.aiclm.dto.ReviewDtos.RiskItemVO;
import com.aiclm.dto.ReviewDtos.RiskReviewRequest;
import com.aiclm.service.ReviewService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 人工复核：采纳、修改或驳回 AI 结论
 */
@RestController
@RequestMapping("/api/risk-items")
@RequiredArgsConstructor
public class RiskItemController {

    private final ReviewService reviewService;

    @PreAuthorize("hasAuthority('risk:review:write')")
    @PutMapping("/{id}")
    public ApiResponse<RiskItemVO> review(@PathVariable Long id, @Valid @RequestBody RiskReviewRequest request) {
        return ApiResponse.ok(reviewService.reviewRiskItem(id, request));
    }
}
