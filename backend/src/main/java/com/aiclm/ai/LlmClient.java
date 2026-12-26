package com.aiclm.ai;

import com.aiclm.common.JsonUtils;
import com.aiclm.config.AppProperties;
import com.aiclm.entity.ClauseRule;
import com.aiclm.entity.LlmConfig;
import com.aiclm.service.LlmConfigService;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 模型适配层：封装大模型 HTTP 调用，单次请求只提交一个条款单元。
 *
 * 配置按用户隔离（BYOK），因此这里所有方法都显式接收 ownerId ——
 * 审查在异步线程池中执行，ThreadLocal 里的当前用户拿不到，
 * 必须由调用方在创建任务时把触发人记录下来再传进来。
 *
 * 配置来源按优先级：
 * 1. 该用户 llm_config 中 enabled=1 的条目
 * 2. application.yml 的 app.llm.*（环境变量方式，作为兜底，便于容器化部署）
 *
 * 两者都没有时 available(ownerId) 返回 false，审查服务据此降级为规则审查，
 * 并在报告中标注"审查模型：未启用"，不会假装做过语义分析。
 */
@Service
public class LlmClient {

    private static final String SYSTEM_PROMPT = """
            你是企业合同条款审查助手。请只输出 JSON，不要输出任何解释性文字。
            输出格式：{"elements":[{"type":"SUBJECT|OBJECT|AMOUNT|PAYMENT_METHOD|LIABILITY|DISPUTE","value":"要素值"}],"matchedRuleIds":[命中的规则id]}
            elements 为该条款中可抽取的结构化要素，没有则为空数组；
            matchedRuleIds 为语义上命中候选规则的 id 列表，未命中则为空数组。""";

    private final AppProperties props;
    private final LlmConfigService configService;

    /**
     * 复用同一个 HttpClient 以共享连接池
     * 超时在每次请求上单独设置，因为不同配置的超时值可能不同
     */
    private volatile HttpClient httpClient;

    public LlmClient(AppProperties props, @Lazy LlmConfigService configService) {
        this.props = props;
        this.configService = configService;
    }

    /** 鉴权信息快照，避免一次审查内多次查库 */
    private record Endpoint(String baseUrl, String apiKey, String model, int timeoutMs, boolean jsonMode,
                            java.math.BigDecimal temperature, Integer maxTokens) {
    }

    /**
     * 解析指定用户的可用配置
     * 用户配置优先；该用户未配置生效条目时回退到 yml，两者都无则不可用
     */
    private Endpoint resolve(Long ownerId) {
        LlmConfig db = null;
        try {
            db = configService.activeConfig(ownerId);
        } catch (Exception e) {
            // 配置表尚未初始化时不阻断启动与规则审查
            db = null;
        }
        if (db != null && StringUtils.hasText(db.getApiKey()) && StringUtils.hasText(db.getBaseUrl())) {
            return new Endpoint(LlmConfigService.chatEndpoint(db.getBaseUrl()), db.getApiKey(),
                    db.getModel(), db.getTimeoutMs() == null ? 60000 : db.getTimeoutMs(),
                    db.getJsonMode() != null && db.getJsonMode() == 1, db.getTemperature(), db.getMaxTokens());
        }
        AppProperties.Llm yml = props.getLlm();
        if (yml != null && yml.isEnabled() && StringUtils.hasText(yml.getApiKey())
                && StringUtils.hasText(yml.getBaseUrl())) {
            return new Endpoint(LlmConfigService.chatEndpoint(yml.getBaseUrl()), yml.getApiKey(),
                    yml.getModel(), yml.getReadTimeoutMs() > 0 ? yml.getReadTimeoutMs() : 60000, true, java.math.BigDecimal.ZERO, null);
        }
        return null;
    }

    public boolean available(Long ownerId) {
        return resolve(ownerId) != null;
    }

    /** 供审查报告标注实际使用的模型；未启用时返回 null */
    public String modelName(Long ownerId) {
        Endpoint endpoint = resolve(ownerId);
        return endpoint == null ? null : endpoint.model();
    }

    /**
     * 调用模型分析单个条款单元，返回原始 JSON 文本
     *
     * @param ownerId 触发审查的用户，用于取该用户配置的模型
     */
    public String analyze(Long ownerId, String clauseText, List<ClauseRule> candidates) {
        Endpoint endpoint = resolve(ownerId);
        if (endpoint == null) {
            throw new IllegalStateException("模型服务未配置");
        }
        String userPrompt = buildUserPrompt(clauseText, candidates);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", endpoint.model());
        body.put("temperature", endpoint.temperature());
        if (endpoint.maxTokens() != null) body.put("max_tokens", endpoint.maxTokens());
        if (endpoint.jsonMode()) {
            body.put("response_format", Map.of("type", "json_object"));
        }
        body.put("messages", List.of(
                Map.of("role", "system", "content", SYSTEM_PROMPT),
                Map.of("role", "user", "content", userPrompt)));

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(endpoint.baseUrl()))
                .timeout(Duration.ofMillis(Math.max(1000, endpoint.timeoutMs())))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + endpoint.apiKey())
                .POST(HttpRequest.BodyPublishers.ofString(JsonUtils.toJson(body)))
                .build();
        try {
            HttpResponse<String> response =
                    client().send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IllegalStateException("模型服务返回状态码：" + response.statusCode());
            }
            JsonNode root = JsonUtils.mapper().readTree(response.body());
            JsonNode content = root.path("choices").path(0).path("message").path("content");
            if (content.isMissingNode() || !content.isTextual()) {
                throw new IllegalStateException("模型响应缺少 message.content");
            }
            return content.asText();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("模型调用被中断", e);
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("模型调用失败：" + e.getMessage(), e);
        }
    }

    /** 延迟创建并复用 HttpClient，连接超时取配置值，未配置时给 10 秒兜底 */
    private HttpClient client() {
        HttpClient existing = httpClient;
        if (existing != null) {
            return existing;
        }
        synchronized (this) {
            if (httpClient == null) {
                int configured = props.getLlm().getConnectTimeoutMs();
                int connectTimeout = configured > 0 ? configured : 10000;
                httpClient = HttpClient.newBuilder()
                        .connectTimeout(Duration.ofMillis(connectTimeout))
                        .build();
            }
            return httpClient;
        }
    }

    private String buildUserPrompt(String clauseText, List<ClauseRule> candidates) {
        StringBuilder builder = new StringBuilder();
        builder.append("条款文本：\n").append(clauseText).append("\n\n候选规则：\n");
        if (candidates == null || candidates.isEmpty()) {
            builder.append("（无）\n");
        } else {
            for (ClauseRule rule : candidates) {
                builder.append("- id=").append(rule.getId())
                        .append("，名称=").append(rule.getRuleName())
                        .append("，说明=").append(rule.getRiskDesc())
                        .append("\n");
            }
        }
        return builder.toString();
    }
}
