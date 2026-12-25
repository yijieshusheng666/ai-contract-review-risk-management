-- ============================================================
-- 增量迁移：已有数据库接入法律依据知识库与示范文本比对
-- 适用场景：数据库已按旧版 schema.sql 初始化，无需重建
-- 执行顺序：migration_legal_basis.sql -> data_legal.sql
-- 说明：MySQL 8.0 不支持 ADD COLUMN IF NOT EXISTS，重复执行会报 1060 错误，可忽略
-- ============================================================
USE ai_clm;
SET NAMES utf8mb4;

-- 模板：关联全国合同示范文本库条目，标记合法比对基准
ALTER TABLE template
    ADD COLUMN official_template_id BIGINT NULL COMMENT '对应全国合同示范文本库条目' AFTER status,
    ADD COLUMN official_name VARCHAR(300) NULL COMMENT '示范文本名称' AFTER official_template_id,
    ADD COLUMN gf_no VARCHAR(60) NULL COMMENT 'GF 编号' AFTER official_name,
    ADD COLUMN official_url VARCHAR(500) NULL COMMENT '示范文本官方链接' AFTER gf_no,
    ADD COLUMN baseline_flag TINYINT NOT NULL DEFAULT 0 COMMENT '1 表示以官方示范文本为合法比对基准' AFTER official_url;

-- 条款规则：补充法律依据字段
ALTER TABLE clause_rule
    ADD COLUMN legal_basis VARCHAR(1000) NULL COMMENT '法律依据（法条、司法解释条目）' AFTER match_mode,
    ADD COLUMN basis_topic VARCHAR(40) NULL COMMENT '依据主题，对应 legal_provision.topic' AFTER legal_basis,
    ADD COLUMN source_url VARCHAR(500) NULL COMMENT '依据来源链接' AFTER basis_topic;

-- 风险项：固化命中时的依据快照，避免规则后续修改导致历史报告依据漂移
ALTER TABLE risk_item
    ADD COLUMN legal_basis VARCHAR(1000) NULL COMMENT '命中时的法律依据快照' AFTER suggestion,
    ADD COLUMN basis_url VARCHAR(500) NULL COMMENT '依据来源链接快照' AFTER legal_basis;
