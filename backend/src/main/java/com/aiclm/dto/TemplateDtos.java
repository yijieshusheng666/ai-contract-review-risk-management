package com.aiclm.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 模板库相关请求
 */
public final class TemplateDtos {

    private TemplateDtos() {
    }

    public record TemplateSaveRequest(@NotBlank String name, @NotBlank String category, @NotBlank String content,
                                      String applicableScope, Long officialTemplateId) {
    }

    public record TemplateUpdateRequest(String name, String applicableScope, String status,
                                        Long officialTemplateId, Integer baselineFlag) {
    }

    public record TemplateVersionRequest(@NotBlank String content, String applicableScope) {
    }
}
