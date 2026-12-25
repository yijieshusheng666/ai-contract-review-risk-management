package com.aiclm.dto;

import java.util.List;

/**
 * 模型配置相关响应
 *
 * apiKey 一律脱敏后返回，前后端都不应持有明文；
 * 更新时若传入的 Key 与脱敏值一致，视为"未修改"，沿用库中原值。
 */
public final class LlmConfigDtos {

    private LlmConfigDtos() {
    }

    /** 配置项：apiKey 为脱敏值，如 sk-****abcd */
    public record LlmConfigVO(Long id, String name, String provider, String providerLabel,
                              String baseUrl, String apiKeyMasked, boolean apiKeyConfigured,
                              String model, double temperature, int maxTokens, int timeoutMs,
                              boolean jsonMode, boolean enabled, String verifyStatus,
                              String verifyStatusLabel, String verifyNote, String verifiedAt,
                              String createdAt, String updatedAt) {
    }

    /** 保存请求：id 为空表示新增 */
    public record SaveLlmConfigRequest(Long id, String name, String provider, String baseUrl,
                                       String apiKey, String model, Double temperature,
                                       Integer maxTokens, Integer timeoutMs, Boolean jsonMode) {
    }

    /** 测试连接结果 */
    public record TestResultVO(boolean success, String status, String message, long latencyMs,
                               String model, Integer promptTokens, Integer completionTokens) {
    }

    /** 供应商预设：前端下拉用，避免用户手填地址出错 */
    public record ProviderVO(String code, String label, String defaultBaseUrl, String defaultModel,
                             String hint) {
    }

    /** 概览：当前生效配置与整体可用性，供审查页提示 */
    public record LlmStatusVO(boolean available, String modelName, String provider, String name,
                              String verifyStatus, String note, List<ProviderVO> providers) {
    }
}
