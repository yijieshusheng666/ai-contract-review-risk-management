package com.aiclm.service;

import com.aiclm.common.BizException;
import com.aiclm.common.DateUtils;
import com.aiclm.common.JsonUtils;
import com.aiclm.common.UserContextHolder;
import com.aiclm.dto.LlmConfigDtos.LlmConfigVO;
import com.aiclm.dto.LlmConfigDtos.ProviderVO;
import com.aiclm.dto.LlmConfigDtos.SaveLlmConfigRequest;
import com.aiclm.dto.LlmConfigDtos.TestResultVO;
import com.aiclm.entity.LlmConfig;
import com.aiclm.mapper.LlmConfigMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 模型接入配置（BYOK：每人自带 Key）
 *
 * 设计要点：
 * - 配置严格按用户隔离：列表、详情、启用、删除全部带 owner_id 条件，越权按"不存在"处理，
 *   不泄露他人是否配置过模型
 * - 统一按 OpenAI 兼容协议接入，供应商差异只体现在地址与模型名上，不为每家单独写代码
 * - API Key 落库明文（服务端需要用它发请求），但对外一律脱敏，避免日志与前端泄漏
 * - 同一用户同一时刻只允许一条 enabled=1，切换时在事务内先清空该用户其他条目
 * - 测试连接走真实的最小请求，成功与失败都如实记录
 */
@Service
@RequiredArgsConstructor
public class LlmConfigService {

    private static final Logger log = LoggerFactory.getLogger(LlmConfigService.class);

    private static final String STATUS_UNVERIFIED = "UNVERIFIED";
    private static final String STATUS_SUCCESS = "SUCCESS";
    private static final String STATUS_FAILED = "FAILED";

    /** 地址结尾的补全片段，用户可能只填到 /v1，也可能填了完整的 completions 路径 */
    private static final String CHAT_PATH = "/chat/completions";

    /** 供应商预设：只影响前端默认值填充，不做硬校验，用户仍可选择"自定义" */
    private static final List<ProviderVO> PROVIDERS = List.of(
            new ProviderVO("openai", "OpenAI", "https://api.openai.com/v1", "gpt-4o-mini",
                    "官方接口，需可访问境外网络"),
            new ProviderVO("deepseek", "DeepSeek", "https://api.deepseek.com/v1", "deepseek-chat",
                    "国内可直连，性价比高，兼容 OpenAI 协议"),
            new ProviderVO("qwen", "通义千问（阿里云百炼）", "https://dashscope.aliyuncs.com/compatible-mode/v1",
                    "qwen-plus", "阿里云百炼兼容模式，需开通后获取 API Key"),
            new ProviderVO("zhipu", "智谱 GLM", "https://open.bigmodel.cn/api/paas/v4", "glm-4-plus",
                    "国内可直连，兼容 OpenAI 协议"),
            new ProviderVO("moonshot", "月之暗面 Kimi", "https://api.moonshot.cn/v1", "moonshot-v1-8k",
                    "国内可直连"),
            new ProviderVO("custom", "自定义", "", "", "任何兼容 OpenAI 协议的服务，自行填写地址与模型名"));

    private final LlmConfigMapper configMapper;

    // ---------- 查询（严格按当前用户） ----------

    public List<LlmConfigVO> list() {
        return configMapper.selectList(new QueryWrapper<LlmConfig>()
                        .eq("owner_id", currentUserId())
                        .orderByDesc("enabled").orderByDesc("id"))
                .stream().map(this::toVO).toList();
    }

    public List<ProviderVO> providers() {
        return PROVIDERS;
    }

    /**
     * 指定用户的生效配置，供模型适配层在异步线程中调用
     * 无生效配置时返回 null，审查服务据此降级为规则审查
     */
    public LlmConfig activeConfig(Long ownerId) {
        if (ownerId == null) {
            return null;
        }
        return configMapper.selectOne(new QueryWrapper<LlmConfig>()
                .eq("owner_id", ownerId).eq("enabled", 1)
                .orderByDesc("id").last("LIMIT 1"));
    }

    // ---------- 写入 ----------

    @Transactional
    public LlmConfigVO create(SaveLlmConfigRequest request) {
        LlmConfig config = new LlmConfig();
        config.setOwnerId(currentUserId());
        applyRequest(config, request, true);
        config.setEnabled(0);
        config.setVerifyStatus(STATUS_UNVERIFIED);
        config.setCreatedBy(currentUserId());
        configMapper.insert(config);
        log.info("用户 {} 新增模型配置：{} / {} / {}", config.getOwnerId(), config.getName(),
                config.getBaseUrl(), config.getModel());
        return toVO(configMapper.selectById(config.getId()));
    }

    @Transactional
    public LlmConfigVO update(Long id, SaveLlmConfigRequest request) {
        LlmConfig config = requireOwned(id);
        applyRequest(config, request, false);
        // 地址或模型变更后原验证结论不再可信，回到未验证
        config.setVerifyStatus(STATUS_UNVERIFIED);
        config.setVerifyNote(null);
        config.setVerifiedAt(null);
        configMapper.update(config, new UpdateWrapper<LlmConfig>().eq("id", id)
                .set("verify_note", null).set("verified_at", null));
        return toVO(configMapper.selectById(id));
    }

    @Transactional
    public void delete(Long id) {
        LlmConfig config = requireOwned(id);
        if (Integer.valueOf(1).equals(config.getEnabled())) {
            throw BizException.conflict("该配置正在生效，请先启用其他配置或停用后再删除");
        }
        configMapper.deleteById(id);
    }

    /**
     * 设为生效配置
     * 事务内先清空该用户其他条目再置位，保证同一用户任一时刻只有一条 enabled=1
     */
    @Transactional
    public LlmConfigVO enable(Long id) {
        LlmConfig config = requireOwned(id);
        if (!StringUtils.hasText(config.getApiKey())) {
            throw BizException.badRequest("该配置缺少 API Key，请先补全后再启用");
        }
        Long ownerId = currentUserId();
        configMapper.update(null, new UpdateWrapper<LlmConfig>()
                .eq("owner_id", ownerId).ne("id", id).eq("enabled", 1).set("enabled", 0));
        LlmConfig update = new LlmConfig();
        update.setId(id);
        update.setEnabled(1);
        configMapper.updateById(update);
        log.info("用户 {} 启用模型配置：{} / {}", ownerId, config.getName(), config.getModel());
        return toVO(configMapper.selectById(id));
    }

    @Transactional
    public LlmConfigVO disable(Long id) {
        requireOwned(id);
        LlmConfig update = new LlmConfig();
        update.setId(id);
        update.setEnabled(0);
        configMapper.updateById(update);
        return toVO(configMapper.selectById(id));
    }

    // ---------- 测试连接 ----------

    /**
     * 测试连接：发一次最小对话请求
     *
     * 结果无论成败都落库，供列表展示；失败时把可读原因写进 verify_note，
     * 便于用户自行判断是地址错、Key 错还是模型名错。
     */
    @Transactional
    public TestResultVO test(Long id) {
        LlmConfig config = requireOwned(id);
        String url = chatEndpoint(config.getBaseUrl());
        long started = System.currentTimeMillis();
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("model", config.getModel());
            body.put("temperature", 0);
            body.put("max_tokens", 32);
            if (config.getJsonMode() != null && config.getJsonMode() == 1) {
                body.put("response_format", Map.of("type", "json_object"));
            }
            body.put("messages", List.of(
                    Map.of("role", "system", "content", "只输出 JSON：{\"ok\":true}"),
                    Map.of("role", "user", "content", "连接测试")));

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofMillis(Math.max(3000, timeoutOf(config))))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + config.getApiKey())
                    .POST(HttpRequest.BodyPublishers.ofString(JsonUtils.toJson(body)))
                    .build();

            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofMillis(10000)).build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            long latency = System.currentTimeMillis() - started;

            if (response.statusCode() != 200) {
                String note = describeHttpError(response.statusCode(), response.body());
                markVerify(config, STATUS_FAILED, note);
                return new TestResultVO(false, STATUS_FAILED, note, latency, config.getModel(), null, null);
            }

            JsonNode root = JsonUtils.mapper().readTree(response.body());
            JsonNode content = root.path("choices").path(0).path("message").path("content");
            if (content.isMissingNode() || !content.isTextual()) {
                String note = "接口返回 200 但缺少 choices[0].message.content，请确认地址指向 OpenAI 兼容的对话接口";
                markVerify(config, STATUS_FAILED, note);
                return new TestResultVO(false, STATUS_FAILED, note, latency, config.getModel(), null, null);
            }
            Integer promptTokens = root.path("usage").path("prompt_tokens").isNumber()
                    ? root.path("usage").path("prompt_tokens").asInt() : null;
            Integer completionTokens = root.path("usage").path("completion_tokens").isNumber()
                    ? root.path("usage").path("completion_tokens").asInt() : null;

            String note = "连接成功，模型返回：" + truncate(content.asText().trim(), 80);
            markVerify(config, STATUS_SUCCESS, note);
            return new TestResultVO(true, STATUS_SUCCESS, note, latency, config.getModel(),
                    promptTokens, completionTokens);
        } catch (IllegalArgumentException e) {
            String note = "接口地址格式不正确：" + e.getMessage();
            markVerify(config, STATUS_FAILED, note);
            return new TestResultVO(false, STATUS_FAILED, note, System.currentTimeMillis() - started,
                    config.getModel(), null, null);
        } catch (java.net.http.HttpConnectTimeoutException e) {
            String note = "连接超时，请检查接口地址与网络可达性（境外供应商可能需代理）";
            markVerify(config, STATUS_FAILED, note);
            return new TestResultVO(false, STATUS_FAILED, note, System.currentTimeMillis() - started,
                    config.getModel(), null, null);
        } catch (java.net.http.HttpTimeoutException e) {
            String note = "读取超时（" + timeoutOf(config) + "ms），可尝试调大超时时间";
            markVerify(config, STATUS_FAILED, note);
            return new TestResultVO(false, STATUS_FAILED, note, System.currentTimeMillis() - started,
                    config.getModel(), null, null);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            String note = "测试被中断";
            markVerify(config, STATUS_FAILED, note);
            return new TestResultVO(false, STATUS_FAILED, note, System.currentTimeMillis() - started,
                    config.getModel(), null, null);
        } catch (Exception e) {
            String note = "调用失败：" + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            markVerify(config, STATUS_FAILED, truncate(note, 480));
            return new TestResultVO(false, STATUS_FAILED, note, System.currentTimeMillis() - started,
                    config.getModel(), null, null);
        }
    }

    // ---------- 地址归一化 ----------

    /**
     * 把用户填的地址归一化成可用的 chat/completions 端点
     *
     * 三种常见写法都要兼容：
     * - https://api.openai.com/v1                    -> 追加 /chat/completions
     * - https://api.openai.com/v1/                   -> 去掉尾斜杠再追加
     * - https://api.openai.com/v1/chat/completions   -> 原样使用
     */
    public static String chatEndpoint(String baseUrl) {
        if (!StringUtils.hasText(baseUrl)) {
            throw new IllegalArgumentException("接口地址不能为空");
        }
        String url = baseUrl.trim();
        while (url.endsWith("/")) {
            url = url.substring(0, url.length() - 1);
        }
        if (url.toLowerCase(Locale.ROOT).endsWith(CHAT_PATH)) {
            return url;
        }
        // 少数服务把版本号放在 completions 之前但带额外路径，这里只做最常见的补全
        return url + CHAT_PATH;
    }

    // ---------- 内部 ----------

    private void applyRequest(LlmConfig config, SaveLlmConfigRequest request, boolean isCreate) {
        if (request == null) {
            throw BizException.badRequest("请求体不能为空");
        }
        if (!StringUtils.hasText(request.baseUrl())) {
            throw BizException.badRequest("接口地址不能为空");
        }
        if (!StringUtils.hasText(request.model())) {
            throw BizException.badRequest("模型名称不能为空");
        }
        try {
            URI uri = URI.create(request.baseUrl().trim());
            if (uri.getHost() == null || uri.getUserInfo() != null || uri.getQuery() != null
                    || uri.getFragment() != null || !("https".equalsIgnoreCase(uri.getScheme())
                    || "http".equalsIgnoreCase(uri.getScheme()))) {
                throw new IllegalArgumentException();
            }
        } catch (IllegalArgumentException e) {
            throw BizException.badRequest("请填写有效的 HTTP 或 HTTPS 接口地址，不含账号、查询参数或片段");
        }
        if (!isCreate && !request.baseUrl().trim().equals(config.getBaseUrl())
                && (!StringUtils.hasText(request.apiKey()) || request.apiKey().contains("****"))) {
            throw BizException.badRequest("修改接口地址时请重新输入 API Key");
        }
        config.setName(StringUtils.hasText(request.name()) ? request.name().trim()
                : request.model().trim());
        config.setProvider(StringUtils.hasText(request.provider()) ? request.provider().trim() : "custom");
        config.setBaseUrl(request.baseUrl().trim());
        config.setModel(request.model().trim());
        config.setTemperature(BigDecimal.valueOf(
                request.temperature() == null ? 0 : Math.max(0, Math.min(2, request.temperature()))));
        config.setMaxTokens(request.maxTokens() == null ? 2048 : Math.max(64, request.maxTokens()));
        config.setTimeoutMs(request.timeoutMs() == null ? 60000 : Math.max(3000, request.timeoutMs()));
        config.setJsonMode(Boolean.FALSE.equals(request.jsonMode()) ? 0 : 1);

        // Key 为空且是新增时直接拒绝；编辑时为空表示沿用原值
        if (StringUtils.hasText(request.apiKey())) {
            String key = request.apiKey().trim();
            // 前端把脱敏值原样回传时视为未修改，避免把 **** 存进库
            if (!key.contains("****")) {
                config.setApiKey(key);
            }
        } else if (isCreate) {
            throw BizException.badRequest("API Key 不能为空");
        }
        if (!StringUtils.hasText(config.getApiKey())) {
            throw BizException.badRequest("API Key 不能为空");
        }
    }

    private void markVerify(LlmConfig config, String status, String note) {
        LlmConfig update = new LlmConfig();
        update.setId(config.getId());
        update.setVerifyStatus(status);
        update.setVerifyNote(truncate(note, 480));
        update.setVerifiedAt(java.time.LocalDateTime.now());
        configMapper.updateById(update);
    }

    /**
     * 取当前用户拥有的配置
     * 越权与不存在一律按"不存在"处理，避免通过 ID 探测他人是否配置过模型
     */
    private LlmConfig requireOwned(Long id) {
        LlmConfig config = configMapper.selectById(id);
        if (config == null || !currentUserId().equals(config.getOwnerId())) {
            throw BizException.notFound("模型配置不存在：" + id);
        }
        return config;
    }

    private Long currentUserId() {
        return UserContextHolder.require().getUserId();
    }

    private int timeoutOf(LlmConfig config) {
        return config.getTimeoutMs() == null ? 60000 : config.getTimeoutMs();
    }

    /** 把常见 HTTP 错误码翻译成可操作的中文提示 */
    private String describeHttpError(int status, String body) {
        String detail = truncate(safeBody(body), 200);
        return switch (status) {
            case 401 -> "鉴权失败（401）：API Key 无效或已过期" + (detail.isEmpty() ? "" : "，服务端返回：" + detail);
            case 403 -> "无访问权限（403）：请确认该 Key 已开通对应模型" + (detail.isEmpty() ? "" : "，" + detail);
            case 404 -> "接口不存在（404）：请检查地址是否正确，常见形态为 https://域名/v1";
            case 429 -> "请求频率或额度超限（429）：请稍后重试或检查账户余额";
            case 400 -> "请求被拒绝（400）：多为模型名称不存在或参数不被支持" + (detail.isEmpty() ? "" : "，" + detail);
            default -> "接口返回状态码 " + status + (detail.isEmpty() ? "" : "：" + detail);
        };
    }

    private String safeBody(String body) {
        if (!StringUtils.hasText(body)) {
            return "";
        }
        return body.replaceAll("\\s+", " ");
    }

    private String maskKey(String apiKey) {
        if (!StringUtils.hasText(apiKey)) {
            return "";
        }
        String key = apiKey.trim();
        if (key.length() <= 8) {
            return "****";
        }
        return key.substring(0, 4) + "****" + key.substring(key.length() - 4);
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() > max ? value.substring(0, max) + "…" : value;
    }

    private LlmConfigVO toVO(LlmConfig c) {
        return new LlmConfigVO(c.getId(), c.getName(), c.getProvider(), providerLabel(c.getProvider()),
                c.getBaseUrl(), maskKey(c.getApiKey()), StringUtils.hasText(c.getApiKey()),
                c.getModel(),
                c.getTemperature() == null ? 0 : c.getTemperature().doubleValue(),
                c.getMaxTokens() == null ? 2048 : c.getMaxTokens(),
                c.getTimeoutMs() == null ? 60000 : c.getTimeoutMs(),
                c.getJsonMode() != null && c.getJsonMode() == 1,
                c.getEnabled() != null && c.getEnabled() == 1,
                c.getVerifyStatus() == null ? STATUS_UNVERIFIED : c.getVerifyStatus(),
                verifyLabel(c.getVerifyStatus()), c.getVerifyNote(),
                DateUtils.format(c.getVerifiedAt()), DateUtils.format(c.getCreatedAt()),
                DateUtils.format(c.getUpdatedAt()));
    }

    private String providerLabel(String code) {
        return PROVIDERS.stream().filter(p -> p.code().equals(code)).map(ProviderVO::label)
                .findFirst().orElse(code == null ? "自定义" : code);
    }

    private String verifyLabel(String status) {
        return switch (status == null ? "" : status) {
            case STATUS_SUCCESS -> "连接正常";
            case STATUS_FAILED -> "连接异常";
            default -> "未验证";
        };
    }
}
