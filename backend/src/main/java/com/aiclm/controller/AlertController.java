package com.aiclm.controller;

import com.aiclm.common.ApiResponse;
import com.aiclm.common.PageResult;
import com.aiclm.dto.PerformanceDtos.AlertQuery;
import com.aiclm.dto.PerformanceDtos.AlertVO;
import com.aiclm.service.AlertService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 预警列表与预警调度触发
 */
@RestController
@RequestMapping("/api/alerts")
@RequiredArgsConstructor
public class AlertController {

    private final AlertService alertService;

    @PreAuthorize("hasAuthority('performance:read')")
    @GetMapping
    public ApiResponse<PageResult<AlertVO>> list(@RequestParam(defaultValue = "1") Integer page,
                                                 @RequestParam(defaultValue = "20") Integer size,
                                                 @RequestParam(required = false) String status,
                                                 @RequestParam(required = false) Long contractId) {
        return ApiResponse.ok(alertService.list(new AlertQuery(page, size, status, contractId)));
    }

    /** 手动触发一次预警扫描与失败重试，用于验收与运维 */
    @PreAuthorize("hasAuthority('alert:scan')")
    @PostMapping("/scan")
    public ApiResponse<Map<String, Integer>> scan() {
        int created = alertService.scan();
        int retried = alertService.retryFailed();
        return ApiResponse.ok(Map.of("created", created, "retried", retried));
    }
}
