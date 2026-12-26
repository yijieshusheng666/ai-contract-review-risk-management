package com.aiclm.entity;

import com.aiclm.security.ProtectedTextHandler;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 大模型接入配置（llm_config）
 *
 * 统一按 OpenAI 兼容协议接入：只要供应商提供 /chat/completions 形态的接口，
 * 填地址、Key、模型名即可使用，无需为每家供应商单独适配。
 *
 * 按用户隔离（BYOK）：每条配置属于创建者本人，同一用户同一时刻仅一条 enabled=1。
 * 不同用户各自维护自己的 Key，互不可见、互不影响。
 */
@Data
@TableName(value = "llm_config", autoResultMap = true)
public class LlmConfig {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属用户，配置按用户隔离 */
    private Long ownerId;

    /** 配置名称，便于在列表中区分环境 */
    private String name;

    /** 供应商标识，仅作展示与前端预设 */
    private String provider;

    /** 接口地址，可含 /chat/completions，也可只到 /v1，由服务层归一化 */
    private String baseUrl;

    /** API Key，配置 DATA_KEY 后加密保存，接口返回时脱敏 */
    @TableField(typeHandler = ProtectedTextHandler.class)
    private String apiKey;

    /** 模型名称，如 gpt-4o、deepseek-chat */
    private String model;

    /** 采样温度，审查场景建议 0 以保证可复现 */
    private BigDecimal temperature;

    /** 单次响应最大 token 数 */
    private Integer maxTokens;

    /** 读取超时（毫秒） */
    private Integer timeoutMs;

    /** 是否发送 response_format=json_object；部分兼容实现不支持，可关闭 */
    private Integer jsonMode;

    /** 1 为该用户当前生效配置，同一用户唯一 */
    private Integer enabled;

    /** UNVERIFIED / SUCCESS / FAILED */
    private String verifyStatus;

    /** 最近一次测试连接的说明，失败时含原因 */
    private String verifyNote;

    private LocalDateTime verifiedAt;

    private Long createdBy;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
