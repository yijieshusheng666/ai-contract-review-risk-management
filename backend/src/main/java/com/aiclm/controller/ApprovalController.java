package com.aiclm.controller;

import com.aiclm.common.ApiResponse;
import com.aiclm.common.PageResult;
import com.aiclm.dto.ApprovalDtos.AddSignerRequest;
import com.aiclm.dto.ApprovalDtos.DelegateRequest;
import com.aiclm.dto.ApprovalDtos.NodeVO;
import com.aiclm.dto.ApprovalDtos.PendingApprovalVO;
import com.aiclm.dto.ApprovalDtos.RouteSaveRequest;
import com.aiclm.dto.ApprovalDtos.RouteVO;
import com.aiclm.dto.ApprovalDtos.TransferRequest;
import com.aiclm.service.ApprovalService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 审批流转：待办查询、转办、委托、加签与路由规则配置
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ApprovalController {

    private final ApprovalService approvalService;

    @PreAuthorize("hasAuthority('approval:read')")
    @GetMapping("/approvals/pending")
    public ApiResponse<PageResult<PendingApprovalVO>> pending(@RequestParam(defaultValue = "1") int page,
                                                             @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(approvalService.pendingForCurrentUser(page, size));
    }

    @PreAuthorize("hasAuthority('approval:write')")
    @PostMapping("/approval-nodes/{nodeId}/transfer")
    public ApiResponse<NodeVO> transfer(@PathVariable Long nodeId, @Valid @RequestBody TransferRequest request) {
        return ApiResponse.ok(approvalService.transfer(nodeId, request));
    }

    @PreAuthorize("hasAuthority('approval:write')")
    @PostMapping("/approval-nodes/{nodeId}/delegate")
    public ApiResponse<NodeVO> delegate(@PathVariable Long nodeId, @Valid @RequestBody DelegateRequest request) {
        return ApiResponse.ok(approvalService.delegate(nodeId, request));
    }

    @PreAuthorize("hasAuthority('approval:write')")
    @PostMapping("/contracts/{contractId}/add-signer")
    public ApiResponse<NodeVO> addSigner(@PathVariable Long contractId, @Valid @RequestBody AddSignerRequest request) {
        return ApiResponse.ok(approvalService.addSigner(contractId, request));
    }

    @PreAuthorize("hasAnyAuthority('route:write','approval:read')")
    @GetMapping("/approval-routes")
    public ApiResponse<List<RouteVO>> routes() {
        return ApiResponse.ok(approvalService.routes());
    }

    @PreAuthorize("hasAuthority('route:write')")
    @PostMapping("/approval-routes")
    public ApiResponse<RouteVO> createRoute(@Valid @RequestBody RouteSaveRequest request) {
        return ApiResponse.ok(approvalService.saveRoute(null, request));
    }

    @PreAuthorize("hasAuthority('route:write')")
    @PutMapping("/approval-routes/{id}")
    public ApiResponse<RouteVO> updateRoute(@PathVariable Long id, @Valid @RequestBody RouteSaveRequest request) {
        return ApiResponse.ok(approvalService.saveRoute(id, request));
    }
}
