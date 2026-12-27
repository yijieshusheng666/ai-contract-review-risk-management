package com.aiclm.controller;

import com.aiclm.common.ApiResponse;
import com.aiclm.common.PageResult;
import com.aiclm.dto.PerformanceDtos.LedgerQuery;
import com.aiclm.dto.PerformanceDtos.NodeUpdateRequest;
import com.aiclm.dto.PerformanceDtos.NodeVO;
import com.aiclm.service.PerformanceService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 履约台账与节点完成登记
 */
@RestController
@RequestMapping("/api/performance")
@RequiredArgsConstructor
public class PerformanceController {

    private final PerformanceService performanceService;

    @PreAuthorize("hasAuthority('performance:read')")
    @GetMapping("/ledger")
    public ApiResponse<PageResult<NodeVO>> ledger(@ModelAttribute LedgerQuery query) {
        return ApiResponse.ok(performanceService.ledger(query));
    }

    @PreAuthorize("hasAuthority('performance:read')")
    @GetMapping("/summary")
    public ApiResponse<Map<String, Object>> summary(@ModelAttribute LedgerQuery query) {
        return ApiResponse.ok(performanceService.summary(query));
    }

    /** 登记节点完成或维护节点信息（责任人或财务人员） */
    @PutMapping("/{id}")
    public ApiResponse<NodeVO> update(@PathVariable Long id, @RequestBody NodeUpdateRequest request) {
        return ApiResponse.ok(performanceService.updateNode(id, request));
    }
}
