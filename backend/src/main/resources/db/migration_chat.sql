-- ============================================================
-- 增量迁移：会话式合同分析
-- 适用场景：数据库已初始化，仅需新增会话相关表与权限码
-- 说明：表使用 IF NOT EXISTS，可重复执行；权限码更新为幂等覆盖
-- ============================================================
USE ai_clm;
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS chat_session (
    id            BIGINT PRIMARY KEY AUTO_INCREMENT,
    title         VARCHAR(200) NOT NULL COMMENT '会话标题，默认取首条消息摘要',
    owner_id      BIGINT       NOT NULL COMMENT '所属用户，会话严格按用户隔离',
    message_count INT          NOT NULL DEFAULT 0 COMMENT '消息条数，用于列表展示',
    last_message  VARCHAR(500) NULL COMMENT '最后一条消息摘要',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_chat_session_owner (owner_id, updated_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='分析会话';

CREATE TABLE IF NOT EXISTS chat_message (
    id           BIGINT PRIMARY KEY AUTO_INCREMENT,
    session_id   BIGINT       NOT NULL,
    role         VARCHAR(20)  NOT NULL COMMENT 'USER/ASSISTANT',
    msg_type     VARCHAR(20)  NOT NULL DEFAULT 'TEXT' COMMENT 'TEXT/ANALYSIS/NOTICE/ERROR',
    content      LONGTEXT     NULL COMMENT '消息正文（分析结果存 JSON）',
    attachment_id BIGINT      NULL COMMENT '关联附件，仅用户上传消息有值',
    created_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_chat_message_session (session_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='会话消息';

CREATE TABLE IF NOT EXISTS chat_attachment (
    id            BIGINT PRIMARY KEY AUTO_INCREMENT,
    session_id    BIGINT       NOT NULL,
    file_name     VARCHAR(300) NOT NULL,
    file_path     VARCHAR(500) NOT NULL,
    file_size     BIGINT       NOT NULL,
    content_type  VARCHAR(150) NULL,
    file_ext      VARCHAR(20)  NULL COMMENT '小写扩展名，解析器据此路由',
    extract_status VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/SUCCESS/FAILED/UNSUPPORTED',
    extract_text  LONGTEXT     NULL COMMENT '抽取出的合同正文，供规则引擎复用',
    extract_note  VARCHAR(500) NULL COMMENT '抽取说明或失败原因，前端如实展示',
    char_count    INT          NOT NULL DEFAULT 0,
    uploaded_by   BIGINT       NOT NULL,
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_chat_attachment_session (session_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='会话附件与文本抽取结果';

-- 权限码：法务主管、法务审核员、合同经办人、系统管理员可使用会话分析
UPDATE sys_role
SET permissions = CONCAT(permissions, ',chat:read,chat:write')
WHERE code IN ('LEGAL_DIRECTOR', 'LEGAL_REVIEWER', 'CONTRACT_OPERATOR', 'ADMIN')
  AND permissions NOT LIKE '%chat:read%';
