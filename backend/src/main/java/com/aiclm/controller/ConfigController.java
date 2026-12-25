package com.aiclm.controller;

import com.aiclm.common.ApiResponse;
import com.aiclm.entity.SysConfig;
import com.aiclm.service.ConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 系统配置：业务阈值与开关（管理员）
 */
@RestController
@RequestMapping("/api/configs")
@RequiredArgsConstructor
public class ConfigController {

    private final ConfigService configService;

    @PreAuthorize("hasAuthority('config:write')")
    @GetMapping
    public ApiResponse<List<SysConfig>> list() {
        return ApiResponse.ok(configService.listAll());
    }

    @PreAuthorize("hasAuthority('config:write')")
    @PutMapping("/{key}")
    public ApiResponse<SysConfig> update(@PathVariable String key, @RequestBody Map<String, String> body) {
        String value = body.get("configValue");
        if (value == null) {
            throw com.aiclm.common.BizException.badRequest("缺少 configValue");
        }
        return ApiResponse.ok(configService.update(key, value));
    }
}
