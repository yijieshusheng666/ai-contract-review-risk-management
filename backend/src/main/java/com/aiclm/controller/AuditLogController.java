package com.aiclm.controller;

import com.aiclm.common.ApiResponse;
import com.aiclm.common.PageResult;
import com.aiclm.entity.AuditLog;
import com.aiclm.service.AuditQueryService;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 操作审计查询（管理员）
 */
@RestController
@RequestMapping("/api/audit-logs")
@RequiredArgsConstructor
public class AuditLogController {

    private final AuditQueryService auditQueryService;

    @PreAuthorize("hasAuthority('audit:read')")
    @GetMapping
    public ApiResponse<PageResult<AuditLog>> list(@RequestParam(defaultValue = "1") int page,
                                                  @RequestParam(defaultValue = "20") int size,
                                                  @RequestParam(required = false) Long userId,
                                                  @RequestParam(required = false) String action,
                                                  @RequestParam(required = false) String targetType,
                                                  @RequestParam(required = false) String from,
                                                  @RequestParam(required = false) String to) {
        Page<AuditLog> result = auditQueryService.query(page, size, userId, action, targetType, from, to);
        return ApiResponse.ok(new PageResult<>(result.getTotal(), result.getRecords()));
    }
}
