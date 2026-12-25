package com.aiclm.controller;

import com.aiclm.common.ApiResponse;
import com.aiclm.common.PageResult;
import com.aiclm.dto.ReviewDtos.PendingReviewVO;
import com.aiclm.dto.ReviewDtos.ReviewDetail;
import com.aiclm.service.ReviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * AI 审查：触发预审、审查结果与风险项、审查报告、待复核队列
 */
@RestController
@RequestMapping("/api/reviews")
@RequiredArgsConstructor
public class ReviewController {

    private final ReviewService reviewService;

    @PreAuthorize("hasAuthority('review:trigger')")
    @PostMapping("/{contractId}/start")
    public ApiResponse<ReviewDetail> start(@PathVariable Long contractId) {
        return ApiResponse.ok(reviewService.startManually(contractId));
    }

    @PreAuthorize("hasAuthority('review:read')")
    @GetMapping("/pending")
    public ApiResponse<PageResult<PendingReviewVO>> pending(@RequestParam(defaultValue = "1") int page,
                                                            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(reviewService.pendingQueue(page, size));
    }

    @PreAuthorize("hasAuthority('review:read')")
    @GetMapping("/{contractId}")
    public ApiResponse<ReviewDetail> detail(@PathVariable Long contractId,
                                            @RequestParam(required = false) Integer versionNo) {
        return ApiResponse.ok(reviewService.getDetail(contractId, versionNo));
    }

    @PreAuthorize("hasAuthority('review:read')")
    @GetMapping("/{contractId}/report")
    public ResponseEntity<String> report(@PathVariable Long contractId) {
        String markdown = reviewService.buildReport(contractId);
        String fileName = URLEncoder.encode("合同审查报告-" + contractId + ".md", StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + fileName)
                .contentType(MediaType.parseMediaType("text/markdown;charset=UTF-8"))
                .body(markdown);
    }
}
