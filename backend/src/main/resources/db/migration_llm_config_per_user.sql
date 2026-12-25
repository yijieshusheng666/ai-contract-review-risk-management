-- ============================================================
-- 模型配置改为「按用户隔离（BYOK）」增量升级脚本
-- 适用于已执行过 migration_llm_config.sql 的库，可重复执行
-- 用法：mysql -uroot -p ai_clm < migration_llm_config_per_user.sql
-- ============================================================

-- 1. llm_config 增加 owner_id
SET @has_owner := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'llm_config' AND COLUMN_NAME = 'owner_id'
);
SET @sql := IF(@has_owner = 0,
    'ALTER TABLE llm_config ADD COLUMN owner_id BIGINT NOT NULL DEFAULT 0 COMMENT ''所属用户，配置按用户隔离'' AFTER id',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 2. 存量配置归属到管理员，避免升级后数据无主
UPDATE llm_config
SET owner_id = (SELECT u.id FROM sys_user u WHERE u.username = 'admin' LIMIT 1)
WHERE owner_id = 0;

-- 3. 索引改为 (owner_id, enabled)
SET @has_old_idx := (
    SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'llm_config' AND INDEX_NAME = 'idx_llm_config_enabled'
);
SET @sql := IF(@has_old_idx > 0, 'ALTER TABLE llm_config DROP INDEX idx_llm_config_enabled', 'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @has_new_idx := (
    SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'llm_config' AND INDEX_NAME = 'idx_llm_config_owner'
);
SET @sql := IF(@has_new_idx = 0,
    'ALTER TABLE llm_config ADD INDEX idx_llm_config_owner (owner_id, enabled)',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 4. review_task 增加 owner_id（触发人），异步线程据此解析该用户配置的模型
SET @has_rt_owner := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'review_task' AND COLUMN_NAME = 'owner_id'
);
SET @sql := IF(@has_rt_owner = 0,
    'ALTER TABLE review_task ADD COLUMN owner_id BIGINT NULL COMMENT ''触发人，异步审查据此取该用户配置的模型'' AFTER version_id',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 5. 权限：模型配置改为所有登录用户可用，不再依赖 config:write
--    这里不新增权限码，接口层用 isAuthenticated() 控制
