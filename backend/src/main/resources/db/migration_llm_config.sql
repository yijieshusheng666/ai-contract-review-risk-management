-- ============================================================
-- 模型配置（OpenAI 兼容协议）增量升级脚本
-- 适用于已初始化过数据的库，可重复执行
-- 用法：mysql -uroot -p ai_clm < migration_llm_config.sql
-- ============================================================

CREATE TABLE IF NOT EXISTS llm_config (
    id            BIGINT PRIMARY KEY AUTO_INCREMENT,
    name          VARCHAR(100) NOT NULL COMMENT '配置名称，如 生产环境-GPT4o',
    provider      VARCHAR(50)  NOT NULL DEFAULT 'custom' COMMENT '供应商标识：openai/deepseek/qwen/custom 等，仅作展示与预设',
    base_url      VARCHAR(500) NOT NULL COMMENT '接口地址，含 /chat/completions 或仅到 /v1',
    api_key       VARCHAR(1000) NOT NULL COMMENT 'API Key，接口返回时脱敏',
    model         VARCHAR(150) NOT NULL COMMENT '模型名称，如 gpt-4o、deepseek-chat',
    temperature   DECIMAL(3, 2) NOT NULL DEFAULT 0.00 COMMENT '采样温度，审查场景建议 0',
    max_tokens    INT          NOT NULL DEFAULT 2048 COMMENT '单次响应最大 token 数',
    timeout_ms    INT          NOT NULL DEFAULT 60000 COMMENT '读取超时（毫秒）',
    json_mode     TINYINT      NOT NULL DEFAULT 1 COMMENT '是否发送 response_format=json_object，非全兼容模型可关闭',
    enabled       TINYINT      NOT NULL DEFAULT 0 COMMENT '1 为当前生效配置，全局唯一',
    verify_status VARCHAR(20)  NOT NULL DEFAULT 'UNVERIFIED' COMMENT 'UNVERIFIED/SUCCESS/FAILED',
    verify_note   VARCHAR(500) NULL COMMENT '最近一次测试连接的说明，失败时含原因',
    verified_at   DATETIME     NULL COMMENT '最近一次测试连接时间',
    created_by    BIGINT       NULL COMMENT '创建人',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_llm_config_enabled (enabled)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='大模型接入配置（OpenAI 兼容协议）';

-- 模型配置页签使用既有 config:write 权限，无需新增权限码；
-- 若历史库中管理员角色缺少该权限，此处幂等补齐。
UPDATE sys_role
SET permissions = CONCAT(permissions, ',config:write')
WHERE code = 'ADMIN'
  AND permissions NOT LIKE '%config:write%';
