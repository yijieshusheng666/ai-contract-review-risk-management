package com.aiclm.controller;

import com.aiclm.common.ApiResponse;
import com.aiclm.dto.TemplateDtos.TemplateSaveRequest;
import com.aiclm.dto.TemplateDtos.TemplateUpdateRequest;
import com.aiclm.dto.TemplateDtos.TemplateVersionRequest;
import com.aiclm.entity.Template;
import com.aiclm.service.TemplateService;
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
 * 模板库管理
 */
@RestController
@RequestMapping("/api/templates")
@RequiredArgsConstructor
public class TemplateController {

    private final TemplateService templateService;

    @PreAuthorize("hasAuthority('template:read')")
    @GetMapping
    public ApiResponse<List<Template>> list(@RequestParam(required = false) String category,
                                            @RequestParam(required = false) String status,
                                            @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(templateService.list(category, status, keyword));
    }

    @PreAuthorize("hasAuthority('template:read')")
    @GetMapping("/{id}")
    public ApiResponse<Template> get(@PathVariable Long id) {
        return ApiResponse.ok(templateService.get(id));
    }

    @PreAuthorize("hasAuthority('template:write')")
    @PostMapping
    public ApiResponse<Template> create(@Valid @RequestBody TemplateSaveRequest request) {
        return ApiResponse.ok(templateService.create(request));
    }

    @PreAuthorize("hasAuthority('template:write')")
    @PutMapping("/{id}")
    public ApiResponse<Template> update(@PathVariable Long id, @RequestBody TemplateUpdateRequest request) {
        return ApiResponse.ok(templateService.update(id, request));
    }

    @PreAuthorize("hasAuthority('template:write')")
    @PostMapping("/{id}/versions")
    public ApiResponse<Template> publishVersion(@PathVariable Long id,
                                                @Valid @RequestBody TemplateVersionRequest request) {
        return ApiResponse.ok(templateService.publishVersion(id, request));
    }
}
