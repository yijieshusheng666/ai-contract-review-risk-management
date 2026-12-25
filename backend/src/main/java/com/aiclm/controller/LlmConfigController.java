package com.aiclm.controller;

import com.aiclm.common.ApiResponse;
import com.aiclm.common.UserContextHolder;
import com.aiclm.dto.LlmConfigDtos.LlmConfigVO;
import com.aiclm.dto.LlmConfigDtos.LlmStatusVO;
import com.aiclm.dto.LlmConfigDtos.ProviderVO;
import com.aiclm.dto.LlmConfigDtos.SaveLlmConfigRequest;
import com.aiclm.dto.LlmConfigDtos.TestResultVO;
import com.aiclm.entity.LlmConfig;
import com.aiclm.service.LlmConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 模型接入配置（BYOK：每人自带 Key）
 *
 * 所有登录用户都可以配置自己的模型，接口只要求已认证，不再绑定具体权限码。
 * 数据按 owner_id 严格隔离，任何人只能看到并操作自己的配置。
 *
 * 未配置时审查链路自动降级为规则审查，并在报告中如实标注
 * "审查模型：未启用（规则审查）"，不会假装做过语义分析。
 */
@RestController
@RequestMapping("/api/llm-configs")
@RequiredArgsConstructor
public class LlmConfigController {

    private final LlmConfigService configService;

    /** 我的模型配置列表 */
    @PreAuthorize("isAuthenticated()")
    @GetMapping
    public ApiResponse<List<LlmConfigVO>> list() {
        return ApiResponse.ok(configService.list());
    }

    /** 供应商预设，供前端下拉填充地址与模型名 */
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/providers")
    public ApiResponse<List<ProviderVO>> providers() {
        return ApiResponse.ok(configService.providers());
    }

    /** 我的当前生效配置概览：审查页可用它提示是否已接入模型 */
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/status")
    public ApiResponse<LlmStatusVO> status() {
        LlmConfig active = configService.activeConfig(UserContextHolder.require().getUserId());
        List<ProviderVO> providers = configService.providers();
        if (active == null) {
            return ApiResponse.ok(new LlmStatusVO(false, null, null, null, null,
                    "你还没有启用模型配置，语义审查不可用，将降级为规则审查", providers));
        }
        return ApiResponse.ok(new LlmStatusVO(true, active.getModel(), active.getProvider(),
                active.getName(), active.getVerifyStatus(), active.getVerifyNote(), providers));
    }

    @PreAuthorize("isAuthenticated()")
    @PostMapping
    public ApiResponse<LlmConfigVO> create(@RequestBody SaveLlmConfigRequest body) {
        return ApiResponse.ok(configService.create(body));
    }

    @PreAuthorize("isAuthenticated()")
    @PutMapping("/{id}")
    public ApiResponse<LlmConfigVO> update(@PathVariable Long id, @RequestBody SaveLlmConfigRequest body) {
        return ApiResponse.ok(configService.update(id, body));
    }

    @PreAuthorize("isAuthenticated()")
    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        configService.delete(id);
        return ApiResponse.ok(null);
    }

    /** 设为当前生效配置 */
    @PreAuthorize("isAuthenticated()")
    @PostMapping("/{id}/enable")
    public ApiResponse<LlmConfigVO> enable(@PathVariable Long id) {
        return ApiResponse.ok(configService.enable(id));
    }

    @PreAuthorize("isAuthenticated()")
    @PostMapping("/{id}/disable")
    public ApiResponse<LlmConfigVO> disable(@PathVariable Long id) {
        return ApiResponse.ok(configService.disable(id));
    }

    /** 测试连接：发一次真实的最小请求，结果落库 */
    @PreAuthorize("isAuthenticated()")
    @PostMapping("/{id}/test")
    public ApiResponse<TestResultVO> test(@PathVariable Long id) {
        return ApiResponse.ok(configService.test(id));
    }
}
