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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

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
    public ApiResponse<PageResult<NodeVO>> ledger(@RequestParam(defaultValue = "1") Integer page,
                                                  @RequestParam(defaultValue = "20") Integer size,
                                                  @RequestParam(required = false) String status,
                                                  @RequestParam(required = false) Boolean overdueOnly,
                                                  @RequestParam(required = false) Boolean abnormalOnly,
                                                  @RequestParam(required = false) Long contractId) {
        return ApiResponse.ok(performanceService.ledger(
                new LedgerQuery(page, size, status, overdueOnly, abnormalOnly, contractId)));
    }

    /** 登记节点完成或维护节点信息（责任人或财务人员） */
    @PutMapping("/{id}")
    public ApiResponse<NodeVO> update(@PathVariable Long id, @RequestBody NodeUpdateRequest request) {
        return ApiResponse.ok(performanceService.updateNode(id, request));
    }
}
