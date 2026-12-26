-- 仅用于旧库。先选定数据库。若下方查询存在重复记录，请保留审计记录并核对处理后再建索引。
UPDATE sys_role
SET permissions = CONCAT(permissions, ',chat:read,chat:write')
WHERE code IN ('LEGAL_DIRECTOR', 'LEGAL_REVIEWER', 'CONTRACT_OPERATOR', 'ADMIN')
  AND permissions NOT LIKE '%chat:read%';

SELECT node_id, level, receiver_id, channel, COUNT(*) AS duplicates
FROM alert_record GROUP BY node_id, level, receiver_id, channel HAVING COUNT(*) > 1;

SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.statistics
    WHERE table_schema=DATABASE() AND table_name='alert_record' AND index_name='uk_alert_delivery'),
    'SELECT 1', 'CREATE UNIQUE INDEX uk_alert_delivery ON alert_record (node_id, level, receiver_id, channel)');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 扩展正文及加密字段容量。备份后在维护窗口执行。
ALTER TABLE contract_version MODIFY COLUMN content MEDIUMTEXT NOT NULL;
ALTER TABLE contract MODIFY COLUMN elements MEDIUMTEXT NULL COMMENT '合同要素 JSON';
ALTER TABLE review_clause MODIFY COLUMN clause_text MEDIUMTEXT NOT NULL;
ALTER TABLE risk_item MODIFY COLUMN clause_text MEDIUMTEXT NULL;
ALTER TABLE risk_item MODIFY COLUMN modified_text MEDIUMTEXT NULL;
ALTER TABLE llm_config MODIFY COLUMN api_key MEDIUMTEXT NOT NULL COMMENT 'API Key，接口返回时脱敏';
ALTER TABLE contract_change MODIFY COLUMN content MEDIUMTEXT NULL;
ALTER TABLE baseline_diff MODIFY COLUMN clause_text MEDIUMTEXT NULL;
ALTER TABLE rule_negative_sample MODIFY COLUMN clause_text MEDIUMTEXT NULL;
ALTER TABLE rule_negative_sample MODIFY COLUMN modified_text MEDIUMTEXT NULL;
ALTER TABLE review_element MODIFY COLUMN element_value MEDIUMTEXT NOT NULL;
