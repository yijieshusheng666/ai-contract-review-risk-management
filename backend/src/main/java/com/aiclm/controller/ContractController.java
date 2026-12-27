package com.aiclm.controller;

import com.aiclm.common.ApiResponse;
import com.aiclm.common.PageResult;
import com.aiclm.dto.ApprovalDtos.ApprovalDetail;
import com.aiclm.dto.ApprovalDtos.ApproveRequest;
import com.aiclm.dto.ApprovalDtos.RejectRequest;
import com.aiclm.dto.ContractDtos.ContractDetail;
import com.aiclm.dto.ContractDtos.ContractListItem;
import com.aiclm.dto.ContractDtos.ContractQuery;
import com.aiclm.dto.ContractDtos.CreateContractRequest;
import com.aiclm.dto.ContractDtos.UpdateContractRequest;
import com.aiclm.dto.PerformanceDtos.AttachmentVO;
import com.aiclm.dto.PerformanceDtos.ChangeRequest;
import com.aiclm.dto.PerformanceDtos.ChangeVO;
import com.aiclm.dto.PerformanceDtos.ContentUpdateRequest;
import com.aiclm.dto.PerformanceDtos.LedgerQuery;
import com.aiclm.dto.PerformanceDtos.NodeVO;
import com.aiclm.dto.PerformanceDtos.SealRequest;
import com.aiclm.dto.PerformanceDtos.SignCallbackRequest;
import com.aiclm.dto.PerformanceDtos.SignRequest;
import com.aiclm.dto.PerformanceDtos.TerminateRequest;
import com.aiclm.dto.ReviewDtos.ReviewPassRequest;
import com.aiclm.service.ApprovalService;
import com.aiclm.service.AttachmentService;
import com.aiclm.service.ContractService;
import com.aiclm.service.PerformanceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * 合同管理：起草、提交预审、审批、用印签署、履约、归档、变更与检索导出
 */
@RestController
@RequestMapping("/api/contracts")
@RequiredArgsConstructor
public class ContractController {

    private final ContractService contractService;
    private final ApprovalService approvalService;
    private final PerformanceService performanceService;
    private final AttachmentService attachmentService;

    @PreAuthorize("hasAuthority('contract:draft:write')")
    @GetMapping("/parties")
    public ApiResponse<List<com.aiclm.dto.ContractDtos.PartyOption>> parties() {
        return ApiResponse.ok(contractService.parties());
    }

    @PreAuthorize("hasAuthority('contract:draft:write')")
    @PostMapping
    public ApiResponse<ContractDetail> create(@Valid @RequestBody CreateContractRequest request) {
        return ApiResponse.ok(contractService.create(request));
    }

    @PreAuthorize("hasAuthority('contract:draft:write')")
    @PutMapping("/{id}")
    public ApiResponse<ContractDetail> update(@PathVariable Long id, @Valid @RequestBody UpdateContractRequest request) {
        return ApiResponse.ok(contractService.update(id, request));
    }

    @PreAuthorize("hasAuthority('contract:draft:write')")
    @PostMapping("/{id}/submit")
    public ApiResponse<ContractDetail> submit(@PathVariable Long id) {
        return ApiResponse.ok(contractService.submit(id));
    }

    @PreAuthorize("hasAuthority('contract:content:write')")
    @PutMapping("/{id}/content")
    public ApiResponse<ContractDetail> updateContent(@PathVariable Long id,
                                                     @Valid @RequestBody ContentUpdateRequest request) {
        return ApiResponse.ok(contractService.updateContentByLegal(id, request));
    }

    @PreAuthorize("hasAuthority('review:pass:write')")
    @PostMapping("/{id}/review-pass")
    public ApiResponse<ContractDetail> reviewPass(@PathVariable Long id,
                                                  @RequestBody(required = false) ReviewPassRequest request) {
        return ApiResponse.ok(contractService.reviewPass(id, request == null ? null : request.riskAcceptNote()));
    }

    @PreAuthorize("hasAuthority('approval:write')")
    @PostMapping("/{id}/approve")
    public ApiResponse<ApprovalDetail> approve(@PathVariable Long id,
                                               @RequestBody(required = false) ApproveRequest request) {
        return ApiResponse.ok(approvalService.approve(id, request == null ? null : request.comment()));
    }

    @PreAuthorize("hasAuthority('approval:write')")
    @PostMapping("/{id}/reject")
    public ApiResponse<ApprovalDetail> reject(@PathVariable Long id, @Valid @RequestBody RejectRequest request) {
        return ApiResponse.ok(approvalService.reject(id, request.comment()));
    }

    @PreAuthorize("hasAuthority('approval:read')")
    @GetMapping("/{id}/approval/history")
    public ApiResponse<List<ApprovalDetail>> history(@PathVariable Long id) {
        return ApiResponse.ok(approvalService.history(id));
    }

    @PreAuthorize("hasAuthority('approval:read')")
    @GetMapping("/{id}/approval")
    public ApiResponse<ApprovalDetail> approval(@PathVariable Long id) {
        return ApiResponse.ok(approvalService.detail(id));
    }

    @PreAuthorize("hasAuthority('seal:write')")
    @PostMapping("/{id}/seal")
    public ApiResponse<ContractDetail> seal(@PathVariable Long id, @Valid @RequestBody SealRequest request) {
        return ApiResponse.ok(contractService.seal(id, request));
    }

    @PreAuthorize("hasAuthority('seal:write')")
    @PostMapping("/{id}/sign")
    public ApiResponse<ContractDetail> sign(@PathVariable Long id, @Valid @RequestBody SignRequest request) {
        return ApiResponse.ok(contractService.sign(id, request));
    }

    /** 第三方签署平台回调，回写签署完成状态 */
    @PreAuthorize("hasAuthority('seal:write')")
    @PostMapping("/{id}/sign-callback")
    public ApiResponse<ContractDetail> signCallback(@PathVariable Long id,
                                                    @Valid @RequestBody SignCallbackRequest request) {
        return ApiResponse.ok(contractService.signCallback(id, request));
    }

    @PreAuthorize("hasAuthority('archive:write')")
    @PostMapping("/{id}/archive")
    public ApiResponse<ContractDetail> archive(@PathVariable Long id) {
        return ApiResponse.ok(contractService.archive(id));
    }

    @PreAuthorize("hasAuthority('change:write')")
    @PostMapping("/{id}/terminate")
    public ApiResponse<ContractDetail> terminate(@PathVariable Long id, @Valid @RequestBody TerminateRequest request) {
        return ApiResponse.ok(contractService.terminate(id, request));
    }

    @PreAuthorize("hasAuthority('change:write')")
    @PostMapping("/{id}/changes")
    public ApiResponse<ContractDetail> createChange(@PathVariable Long id, @Valid @RequestBody ChangeRequest request) {
        return ApiResponse.ok(contractService.createChange(id, request));
    }

    @PreAuthorize("hasAuthority('contract:read')")
    @GetMapping("/{id}/changes")
    public ApiResponse<List<ChangeVO>> changes(@PathVariable Long id) {
        return ApiResponse.ok(contractService.listChanges(id));
    }

    @PreAuthorize("hasAuthority('performance:read')")
    @GetMapping("/{id}/performance")
    public ApiResponse<List<NodeVO>> performance(@PathVariable Long id) {
        return ApiResponse.ok(performanceService.listNodeVOs(id));
    }

    @PreAuthorize("hasAuthority('performance:write') or hasAuthority('change:write')")
    @PostMapping("/{id}/performance")
    public ApiResponse<NodeVO> createNode(@PathVariable Long id,
                                          @Valid @RequestBody com.aiclm.dto.PerformanceDtos.NodeCreateRequest request) {
        return ApiResponse.ok(performanceService.createNode(id, request));
    }

    @PreAuthorize("hasAnyAuthority('contract:draft:write','seal:write','performance:write','risk:review:write')")
    @PostMapping("/{id}/attachments")
    public ApiResponse<AttachmentVO> upload(@PathVariable Long id,
                                            @RequestParam("file") MultipartFile file,
                                            @RequestParam(required = false) String category) {
        return ApiResponse.ok(attachmentService.upload(id, file, category));
    }

    @PreAuthorize("hasAuthority('contract:read')")
    @GetMapping("/{id}/attachments")
    public ApiResponse<List<AttachmentVO>> attachments(@PathVariable Long id) {
        return ApiResponse.ok(attachmentService.list(id));
    }

    @PreAuthorize("hasAuthority('contract:read')")
    @GetMapping
    public ApiResponse<PageResult<ContractListItem>> list(
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "20") Integer size,
            @RequestParam(required = false) String contractNo,
            @RequestParam(required = false) String partyName,
            @RequestParam(required = false) BigDecimal amountMin,
            @RequestParam(required = false) BigDecimal amountMax,
            @RequestParam(required = false) String signDateFrom,
            @RequestParam(required = false) String signDateTo,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String riskLevel) {
        return ApiResponse.ok(contractService.list(new ContractQuery(page, size, contractNo, partyName, amountMin,
                amountMax, signDateFrom, signDateTo, type, status, riskLevel, keyword)));
    }

    @PreAuthorize("hasAuthority('contract:read')")
    @GetMapping("/counts")
    public ApiResponse<Map<String, Long>> counts(@ModelAttribute ContractQuery query) {
        return ApiResponse.ok(contractService.counts(query));
    }

    @PreAuthorize("hasAuthority('export:write') and hasAuthority('performance:read')")
    @GetMapping("/ledger-export")
    public ResponseEntity<byte[]> exportLedger(@RequestHeader("X-Operation-Password") String password,
            @ModelAttribute LedgerQuery query) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=ledger.csv")
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(contractService.exportLedger(query, password));
    }

    /** 导出：需在请求头携带操作密码 */
    @PreAuthorize("hasAuthority('export:write')")
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(
            @RequestHeader("X-Operation-Password") String operationPassword,
            @RequestParam(required = false) String contractNo,
            @RequestParam(required = false) String partyName,
            @RequestParam(required = false) BigDecimal amountMin,
            @RequestParam(required = false) BigDecimal amountMax,
            @RequestParam(required = false) String signDateFrom,
            @RequestParam(required = false) String signDateTo,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String riskLevel) {
        byte[] csv = contractService.exportCsv(new ContractQuery(1, 1000, contractNo, partyName, amountMin, amountMax,
                signDateFrom, signDateTo, type, status, riskLevel, keyword), operationPassword);
        String fileName = URLEncoder.encode("合同列表.csv", StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + fileName)
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(csv);
    }

    @PreAuthorize("hasAuthority('contract:read')")
    @GetMapping("/{id}")
    public ApiResponse<ContractDetail> detail(@PathVariable Long id) {
        return ApiResponse.ok(contractService.getDetail(id));
    }
}
