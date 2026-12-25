-- ============================================================
-- 基于AI合同审查与风险预警的企业合同管理系统 - 数据库结构
-- 依据《需求规格说明书》表 6-1 核心数据表，并补充实现文档功能所必需的表与字段
-- 字符集 utf8mb4，MySQL 8.0
-- ============================================================

CREATE DATABASE IF NOT EXISTS ai_clm DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE ai_clm;

SET NAMES utf8mb4;

-- ---------- 组织权限模块 ----------
CREATE TABLE IF NOT EXISTS sys_dept (
    id         BIGINT PRIMARY KEY AUTO_INCREMENT,
    name       VARCHAR(100) NOT NULL,
    parent_id  BIGINT       NULL,
    sort_no    INT          NOT NULL DEFAULT 0,
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='部门树';

CREATE TABLE IF NOT EXISTS sys_role (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT,
    code        VARCHAR(50)  NOT NULL,
    name        VARCHAR(50)  NOT NULL,
    data_scope  VARCHAR(20)  NOT NULL COMMENT 'SELF/DEPT/ALL',
    permissions VARCHAR(2000) NOT NULL COMMENT '逗号分隔的权限码',
    remark      VARCHAR(200) NULL,
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_role_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色模板';

CREATE TABLE IF NOT EXISTS sys_user (
    id                 BIGINT PRIMARY KEY AUTO_INCREMENT,
    username           VARCHAR(50)  NOT NULL,
    password           VARCHAR(100) NOT NULL COMMENT 'BCrypt 加盐哈希',
    operation_password VARCHAR(100) NOT NULL COMMENT '敏感操作二次校验密码（BCrypt）',
    real_name          VARCHAR(50)  NOT NULL,
    dept_id            BIGINT       NOT NULL,
    post               VARCHAR(50)  NULL COMMENT '岗位',
    email              VARCHAR(100) NULL,
    status             VARCHAR(20)  NOT NULL DEFAULT 'ENABLED',
    data_scope         VARCHAR(20)  NULL COMMENT '个人数据范围微调，为空取角色模板',
    fail_count         INT          NOT NULL DEFAULT 0,
    lock_until         DATETIME     NULL,
    created_at         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_user_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='账号';

CREATE TABLE IF NOT EXISTS sys_user_role (
    id      BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    UNIQUE KEY uk_user_role (user_id, role_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='账号与角色绑定';

CREATE TABLE IF NOT EXISTS sys_config (
    id           BIGINT PRIMARY KEY AUTO_INCREMENT,
    config_key   VARCHAR(100) NOT NULL,
    config_value VARCHAR(500) NOT NULL,
    description  VARCHAR(300) NULL,
    updated_by   BIGINT       NULL,
    updated_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_config_key (config_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='管理员可配置的业务阈值与开关';

-- ---------- 法律依据知识库（官方免费资源） ----------
CREATE TABLE IF NOT EXISTS legal_source (
    id             BIGINT PRIMARY KEY AUTO_INCREMENT,
    code           VARCHAR(60)   NOT NULL COMMENT '来源编码',
    name           VARCHAR(300)  NOT NULL COMMENT '来源名称/文件名称',
    source_type    VARCHAR(40)   NOT NULL COMMENT 'CONSTITUTION/LAW/ADMIN_REGULATION/LOCAL_REGULATION/JUDICIAL_INTERPRETATION/DEPARTMENT_RULE/POLICY_DOC/OFFICIAL_TEMPLATE_LIB',
    authority      VARCHAR(200)  NULL COMMENT '制定/发布机关',
    doc_no         VARCHAR(120)  NULL COMMENT '文号（如 法释〔2023〕13号、建市〔2017〕214号）',
    version_no     VARCHAR(60)   NULL COMMENT '版本号或 GF 编号',
    publish_date   DATE          NULL COMMENT '发布日期',
    effective_date DATE          NULL COMMENT '施行日期',
    abolish_date   DATE          NULL COMMENT '废止日期',
    validity       VARCHAR(20)   NOT NULL DEFAULT 'VALID' COMMENT 'VALID 现行有效 / AMENDED 已修正 / ABOLISHED 已废止 / DRAFT 征求意见',
    official_url   VARCHAR(500)  NULL COMMENT '官方来源链接',
    mirror_url     VARCHAR(500)  NULL COMMENT '公报或镜像链接',
    industry       VARCHAR(60)   NULL COMMENT '适用行业，空表示通用',
    obtain_dept    VARCHAR(200)  NULL COMMENT '行业专用文本获取部门',
    caveat         VARCHAR(500)  NULL COMMENT '引用提示（如电子文本与标准文本不一致时的处理）',
    remark         VARCHAR(1000) NULL,
    sort_no        INT           NOT NULL DEFAULT 0,
    created_at     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_legal_source_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='法律依据来源（官方免费资源目录）';

CREATE TABLE IF NOT EXISTS legal_provision (
    id            BIGINT PRIMARY KEY AUTO_INCREMENT,
    source_id     BIGINT       NOT NULL,
    article_no    VARCHAR(60)  NOT NULL COMMENT '条文序号，如 第四百七十条',
    title         VARCHAR(200) NULL COMMENT '条文主旨',
    content       TEXT         NOT NULL COMMENT '条文原文（摘录）',
    topic         VARCHAR(40)  NOT NULL COMMENT 'CONTRACT_INTERPRETATION/FORM_CLAUSE/LIQUIDATED_DAMAGES/VALIDITY/PARITY/SIGNATURE/PERFORMANCE',
    keywords      VARCHAR(300) NULL COMMENT '检索关键词，逗号分隔',
    business_note VARCHAR(1000) NULL COMMENT '审查要点（业务口径）',
    sort_no       INT          NOT NULL DEFAULT 0,
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_legal_provision (source_id, article_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='法律条文与司法解释条文库';

CREATE TABLE IF NOT EXISTS official_template (
    id             BIGINT PRIMARY KEY AUTO_INCREMENT,
    source_id      BIGINT       NOT NULL,
    name           VARCHAR(300) NOT NULL COMMENT '示范文本名称',
    category       VARCHAR(40)  NOT NULL COMMENT 'SALES/LEASE/CONSTRUCTION/SERVICE/COMMISSION/CUSTODY/PURCHASE/OTHER',
    gf_no          VARCHAR(60)  NULL COMMENT 'GF 编号',
    authority      VARCHAR(200) NULL COMMENT '制定机关',
    publish_date   DATE         NULL COMMENT '发布日期',
    effective_date DATE         NULL COMMENT '施行日期',
    version_no     VARCHAR(60)  NULL,
    validity       VARCHAR(20)  NOT NULL DEFAULT 'VALID' COMMENT 'VALID/ABOLISHED/DRAFT',
    doc_url        VARCHAR(500) NULL COMMENT '文本页或下载链接',
    risk_notice    TEXT         NULL COMMENT '官方风险提示（原文摘录）',
    key_clauses    VARCHAR(1000) NULL COMMENT '重点条款标注，JSON 数组',
    equality_note  VARCHAR(1000) NULL COMMENT '条款对等性提示',
    seal_note      VARCHAR(1000) NULL COMMENT '签章规范提示',
    industry_only  TINYINT      NOT NULL DEFAULT 0 COMMENT '1 表示行业专用，需到对应部委获取',
    obtain_dept    VARCHAR(200) NULL COMMENT '行业专用文本获取部门',
    remark         VARCHAR(1000) NULL,
    sort_no        INT          NOT NULL DEFAULT 0,
    created_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='全国合同示范文本库目录（市场监管总局）';

CREATE TABLE IF NOT EXISTS baseline_rule (
    id           BIGINT PRIMARY KEY AUTO_INCREMENT,
    template_id  BIGINT       NULL COMMENT '为空表示通用比对规则（官方风险提示/签章规范）',
    rule_type    VARCHAR(30)  NOT NULL COMMENT 'REQUIRED 必备条款/EQUALITY 对等性/SEAL 签章规范/HIGHLIGHT 重点条款标注',
    rule_name    VARCHAR(200) NOT NULL,
    clause_type  VARCHAR(50)  NOT NULL DEFAULT 'ANY' COMMENT '适用条款类型，ANY 表示不限',
    trigger_expr VARCHAR(1000) NOT NULL COMMENT '触发条件表达式，语法与条款规则一致',
    risk_level   VARCHAR(20)  NOT NULL COMMENT 'HIGH/MEDIUM/LOW',
    risk_desc    VARCHAR(1000) NOT NULL,
    suggestion   VARCHAR(1000) NOT NULL,
    legal_basis  VARCHAR(500) NULL COMMENT '法律依据（法条与司法解释）',
    source_url   VARCHAR(500) NULL COMMENT '依据来源链接',
    enabled      TINYINT      NOT NULL DEFAULT 1,
    sort_no      INT          NOT NULL DEFAULT 0,
    created_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='示范文本比对基准规则（由官方风险提示、签章规范、对等性要求转化）';

-- ---------- 模板与条款库模块 ----------
CREATE TABLE IF NOT EXISTS template (
    id                BIGINT PRIMARY KEY AUTO_INCREMENT,
    name              VARCHAR(200) NOT NULL,
    category          VARCHAR(30)  NOT NULL COMMENT 'PURCHASE/SALES/SERVICE/LEASE/CONFIDENTIAL/LABOR',
    version           INT          NOT NULL DEFAULT 1,
    content           TEXT         NOT NULL,
    placeholders      VARCHAR(1000) NULL COMMENT '占位符清单，JSON 数组',
    applicable_scope  VARCHAR(200) NULL COMMENT '适用范围',
    status            VARCHAR(20)  NOT NULL DEFAULT 'ENABLED',
    official_template_id BIGINT    NULL COMMENT '对应全国合同示范文本库条目，为空表示企业自建模板',
    official_name     VARCHAR(300) NULL COMMENT '示范文本名称',
    gf_no             VARCHAR(60)  NULL COMMENT 'GF 编号',
    official_url      VARCHAR(500) NULL COMMENT '示范文本官方链接',
    baseline_flag     TINYINT      NOT NULL DEFAULT 0 COMMENT '1 表示以官方示范文本为合法比对基准',
    created_by        BIGINT       NULL,
    created_at        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='合同模板（按版本存储，历史版本不覆盖）';

CREATE TABLE IF NOT EXISTS clause_rule (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT,
    rule_name   VARCHAR(200)  NOT NULL,
    clause_type VARCHAR(50)   NOT NULL COMMENT '条款类型，ANY 表示不限',
    trigger_expr VARCHAR(1000) NOT NULL COMMENT '触发条件表达式',
    risk_level  VARCHAR(20)   NOT NULL COMMENT 'HIGH/MEDIUM/LOW',
    risk_desc   VARCHAR(1000) NOT NULL COMMENT '风险说明（判断依据）',
    suggestion  VARCHAR(1000) NOT NULL COMMENT '建议表述',
    match_mode  VARCHAR(20)   NOT NULL DEFAULT 'RULE' COMMENT 'RULE 规则比对 / SEMANTIC 语义匹配',
    legal_basis VARCHAR(1000) NULL COMMENT '法律依据（法条、司法解释条目）',
    basis_topic VARCHAR(40)   NULL COMMENT '依据主题，对应 legal_provision.topic',
    source_url  VARCHAR(500)  NULL COMMENT '依据来源链接',
    enabled     TINYINT       NOT NULL DEFAULT 1,
    created_at  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='条款风险规则库';

CREATE TABLE IF NOT EXISTS rule_negative_sample (
    id            BIGINT PRIMARY KEY AUTO_INCREMENT,
    rule_id       BIGINT        NOT NULL,
    risk_item_id  BIGINT        NOT NULL,
    clause_text   TEXT          NULL,
    reject_reason VARCHAR(1000) NULL,
    modified_text TEXT          NULL,
    created_by    BIGINT        NULL,
    created_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='规则负样本池（驳回理由与修改后条款文本）';

-- ---------- 合同管理模块 ----------
CREATE TABLE IF NOT EXISTS party (
    id             BIGINT PRIMARY KEY AUTO_INCREMENT,
    name           VARCHAR(200) NOT NULL,
    credit_code    VARCHAR(50)  NULL,
    contact        VARCHAR(100) NULL,
    blacklist_flag TINYINT      NOT NULL DEFAULT 0,
    created_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='相对方（供应商/客户主数据）';

CREATE TABLE IF NOT EXISTS contract (
    id                   BIGINT PRIMARY KEY AUTO_INCREMENT,
    contract_no          VARCHAR(50)  NOT NULL,
    title                VARCHAR(200) NOT NULL,
    type                 VARCHAR(30)  NOT NULL,
    amount               DECIMAL(18, 2) NOT NULL DEFAULT 0,
    party_id             BIGINT       NOT NULL,
    status               VARCHAR(30)  NOT NULL COMMENT 'DRAFT/AI_REVIEWING/LEGAL_REVIEW/APPROVING/SIGNING/PERFORMING/ARCHIVED/TERMINATED',
    current_version      INT          NOT NULL DEFAULT 1,
    owner_id             BIGINT       NOT NULL,
    dept_id              BIGINT       NOT NULL,
    start_date           DATE         NULL COMMENT '履行起始日',
    sign_date            DATE         NULL,
    expire_date          DATE         NULL COMMENT '履行终止日',
    effective_date       DATE         NULL COMMENT '生效日',
    risk_level           VARCHAR(20)  NULL COMMENT 'AI 审查最高风险等级',
    elements             TEXT         NULL COMMENT '合同要素 JSON',
    performance_abnormal TINYINT      NOT NULL DEFAULT 0 COMMENT '履约异常标记',
    risk_accept_note     VARCHAR(1000) NULL COMMENT '带风险通过的风险接受说明',
    risk_accept_by       BIGINT       NULL,
    risk_accept_at       DATETIME     NULL,
    seal_type            VARCHAR(50)  NULL,
    seal_count           INT          NULL,
    seal_user_id         BIGINT       NULL,
    seal_time            DATETIME     NULL,
    seal_paper_location  VARCHAR(200) NULL,
    archived_at          DATETIME     NULL,
    created_at           DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at           DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_contract_no (contract_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='合同主表';

CREATE TABLE IF NOT EXISTS contract_version (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT,
    contract_id BIGINT   NOT NULL,
    version_no  INT      NOT NULL,
    content     TEXT     NOT NULL,
    template_id BIGINT   NULL,
    frozen      TINYINT  NOT NULL DEFAULT 0 COMMENT '提交预审后冻结',
    created_by  BIGINT   NOT NULL,
    created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_contract_version (contract_id, version_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='合同版本表';

CREATE TABLE IF NOT EXISTS contract_attachment (
    id           BIGINT PRIMARY KEY AUTO_INCREMENT,
    contract_id  BIGINT       NOT NULL,
    category     VARCHAR(30)  NOT NULL COMMENT 'ATTACHMENT/SIGNED_FILE/EVIDENCE',
    file_name    VARCHAR(255) NOT NULL,
    file_path    VARCHAR(500) NOT NULL,
    file_size    BIGINT       NOT NULL,
    content_type VARCHAR(100) NULL,
    uploaded_by  BIGINT       NOT NULL,
    created_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='合同附件与凭证';

CREATE TABLE IF NOT EXISTS contract_change (
    id            BIGINT PRIMARY KEY AUTO_INCREMENT,
    contract_id   BIGINT         NOT NULL,
    change_type   VARCHAR(30)    NOT NULL COMMENT 'AMOUNT/TERM/NODE/TERMINATION/SUPPLEMENT',
    title         VARCHAR(200)   NOT NULL,
    content       TEXT           NULL,
    amount_before DECIMAL(18, 2) NULL,
    amount_after  DECIMAL(18, 2) NULL,
    expire_before DATE           NULL,
    expire_after  DATE           NULL,
    created_by    BIGINT         NOT NULL,
    created_at    DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='合同变更与补充协议（含终止协议）';

-- ---------- AI 审查模块 ----------
CREATE TABLE IF NOT EXISTS review_task (
    id                 BIGINT PRIMARY KEY AUTO_INCREMENT,
    contract_id        BIGINT       NOT NULL,
    version_id         BIGINT       NOT NULL,
    owner_id           BIGINT       NULL COMMENT '触发人，异步审查据此取该用户配置的模型',
    status             VARCHAR(20)  NOT NULL COMMENT 'PENDING/RUNNING/SUCCESS/FAILED/MANUAL',
    retry_count        INT          NOT NULL DEFAULT 0,
    semantic_available TINYINT      NOT NULL DEFAULT 1 COMMENT '语义分析是否可用（模型降级时为 0）',
    model_name         VARCHAR(100) NULL,
    error_msg          VARCHAR(1000) NULL,
    started_at         DATETIME     NULL,
    finished_at        DATETIME     NULL,
    created_at         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审查任务表';

CREATE TABLE IF NOT EXISTS review_clause (
    id              BIGINT PRIMARY KEY AUTO_INCREMENT,
    review_task_id  BIGINT      NOT NULL,
    seq             INT         NOT NULL,
    clause_no       VARCHAR(50) NULL,
    clause_text     TEXT        NOT NULL,
    start_offset    INT         NOT NULL,
    end_offset      INT         NOT NULL,
    clause_type     VARCHAR(50) NULL,
    semantic_status VARCHAR(20) NOT NULL DEFAULT 'SKIPPED' COMMENT 'DONE/FAILED/SKIPPED'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='条款切分结果';

CREATE TABLE IF NOT EXISTS review_element (
    id             BIGINT PRIMARY KEY AUTO_INCREMENT,
    review_task_id BIGINT        NOT NULL,
    clause_no      VARCHAR(50)   NULL,
    element_type   VARCHAR(50)   NOT NULL COMMENT 'SUBJECT/OBJECT/AMOUNT/PAYMENT_METHOD/LIABILITY/DISPUTE',
    element_value  VARCHAR(1000) NOT NULL,
    source         VARCHAR(20)   NOT NULL COMMENT 'RULE/MODEL'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='条款要素字典';

CREATE TABLE IF NOT EXISTS risk_item (
    id             BIGINT PRIMARY KEY AUTO_INCREMENT,
    review_task_id BIGINT        NOT NULL,
    clause_no      VARCHAR(50)   NULL,
    clause_text    TEXT          NULL,
    rule_id        BIGINT        NOT NULL,
    risk_level     VARCHAR(20)   NOT NULL,
    risk_desc      VARCHAR(1000) NOT NULL,
    suggestion     VARCHAR(1000) NOT NULL,
    legal_basis    VARCHAR(1000) NULL COMMENT '命中时的法律依据快照',
    basis_url      VARCHAR(500)  NULL COMMENT '依据来源链接快照',
    review_result  VARCHAR(20)   NULL COMMENT 'ACCEPTED/MODIFIED/REJECTED',
    modified_text  TEXT          NULL,
    reviewer_id    BIGINT        NULL,
    reject_reason  VARCHAR(1000) NULL,
    reviewed_at    DATETIME      NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='风险项表';

CREATE TABLE IF NOT EXISTS baseline_diff (
    id                 BIGINT PRIMARY KEY AUTO_INCREMENT,
    contract_id        BIGINT       NOT NULL,
    version_id         BIGINT       NOT NULL,
    official_template_id BIGINT     NULL COMMENT '比对基准（示范文本库条目）',
    baseline_name      VARCHAR(300) NULL,
    gf_no              VARCHAR(60)  NULL,
    baseline_url       VARCHAR(500) NULL,
    rule_id            BIGINT       NULL COMMENT '基准规则 ID',
    rule_type          VARCHAR(30)  NOT NULL COMMENT 'REQUIRED/EQUALITY/SEAL/HIGHLIGHT',
    clause_no          VARCHAR(50)  NULL,
    clause_text        TEXT         NULL,
    diff_type          VARCHAR(20)  NOT NULL COMMENT 'MISSING 缺失/DEVIATED 偏离/UNEQUAL 不对等/UNMARKED 未标注',
    risk_level         VARCHAR(20)  NOT NULL,
    diff_desc          VARCHAR(1000) NOT NULL,
    suggestion         VARCHAR(1000) NOT NULL,
    legal_basis        VARCHAR(1000) NULL,
    source_url         VARCHAR(500) NULL,
    created_at         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='与官方示范文本的比对结果';

-- ---------- 审批引擎模块 ----------
CREATE TABLE IF NOT EXISTS approval_route (
    id         BIGINT PRIMARY KEY AUTO_INCREMENT,
    name       VARCHAR(200) NOT NULL,
    priority   INT          NOT NULL COMMENT '数值越小优先级越高',
    conditions TEXT         NOT NULL COMMENT 'JSON：types/amountMin/amountMax/riskLevels',
    nodes      TEXT         NOT NULL COMMENT 'JSON：[{seq,nodeName,approverRole,mode}]',
    enabled    TINYINT      NOT NULL DEFAULT 1,
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批路由规则表';

CREATE TABLE IF NOT EXISTS approval_instance (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT,
    contract_id BIGINT   NOT NULL,
    version_id  BIGINT   NOT NULL,
    route_id    BIGINT   NOT NULL,
    status      VARCHAR(20) NOT NULL COMMENT 'RUNNING/APPROVED/REJECTED',
    started_at  DATETIME NOT NULL,
    finished_at DATETIME NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批实例表';

CREATE TABLE IF NOT EXISTS approval_node (
    id               BIGINT PRIMARY KEY AUTO_INCREMENT,
    instance_id      BIGINT       NOT NULL,
    seq              INT          NOT NULL,
    node_type        VARCHAR(30)  NOT NULL COMMENT 'APPROVAL/COUNTERSIGN/ADD_SIGN',
    node_name        VARCHAR(100) NOT NULL,
    approver_role    VARCHAR(50)  NOT NULL,
    approver_id      BIGINT       NOT NULL,
    mode             VARCHAR(20)  NOT NULL DEFAULT 'SERIAL' COMMENT 'SERIAL/PARALLEL',
    status           VARCHAR(20)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/APPROVED/REJECTED/CANCELLED',
    action           VARCHAR(20)  NULL COMMENT 'APPROVE/REJECT',
    comment          VARCHAR(1000) NULL COMMENT '审批意见（写入后不可修改）',
    acted_at         DATETIME     NULL,
    transfer_from_id BIGINT       NULL,
    delegate_from_id BIGINT       NULL,
    delegate_until   DATETIME     NULL,
    escalated        TINYINT      NOT NULL DEFAULT 0,
    created_at       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批节点表';

-- ---------- 履约与预警模块 ----------
CREATE TABLE IF NOT EXISTS performance_node (
    id            BIGINT PRIMARY KEY AUTO_INCREMENT,
    contract_id   BIGINT         NOT NULL,
    node_type     VARCHAR(30)    NOT NULL COMMENT 'PAYMENT/DELIVERY/ACCEPTANCE/EXPIRY',
    node_name     VARCHAR(200)   NOT NULL,
    due_date      DATE           NOT NULL,
    amount        DECIMAL(18, 2) NULL,
    ratio         DECIMAL(6, 2)  NULL,
    owner_id      BIGINT         NOT NULL,
    status        VARCHAR(20)    NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/FINISHED/CANCELLED',
    remind_policy VARCHAR(200)   NULL COMMENT 'JSON：{"channels":["INNER","EMAIL"],"sms":false}',
    finish_note   VARCHAR(1000)  NULL,
    evidence      VARCHAR(500)   NULL COMMENT '凭证附件 ID',
    finished_at   DATETIME       NULL,
    created_at    DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='履约节点表';

CREATE TABLE IF NOT EXISTS alert_record (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT,
    node_id     BIGINT        NOT NULL,
    level       INT           NOT NULL COMMENT '1=30天 2=7天 3=1天 4=逾期 5=逾期超宽限期升级法务',
    channel     VARCHAR(20)   NOT NULL COMMENT 'INNER/EMAIL/SMS',
    receiver_id BIGINT        NOT NULL,
    cc          TINYINT       NOT NULL DEFAULT 0,
    content     VARCHAR(1000) NOT NULL,
    status      VARCHAR(20)   NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/SENT/FAILED',
    retry_count INT           NOT NULL DEFAULT 0,
    sent_at     DATETIME      NULL,
    read_at     DATETIME      NULL,
    created_at  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='预警记录表';

CREATE TABLE IF NOT EXISTS notification (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT,
    receiver_id BIGINT        NOT NULL,
    type        VARCHAR(40)   NOT NULL COMMENT 'APPROVAL_TIMEOUT/APPROVAL_ESCALATE/WEEKLY_DIGEST/ARCHIVE_READY/ALERT',
    title       VARCHAR(200)  NOT NULL,
    content     VARCHAR(1000) NOT NULL,
    target_type VARCHAR(40)   NULL,
    target_id   BIGINT        NULL,
    read_at     DATETIME      NULL,
    created_at  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='站内消息';

-- ---------- 归档检索与审计 ----------
CREATE TABLE IF NOT EXISTS audit_log (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id     BIGINT       NULL,
    action      VARCHAR(60)  NOT NULL,
    target_type VARCHAR(40)  NULL,
    target_id   BIGINT       NULL,
    detail      VARCHAR(1000) NULL,
    ip          VARCHAR(50)  NULL,
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='操作审计表';

-- ---------- 会话式合同分析 ----------
-- 面向临时咨询场景：用户直接上传合同文档或图片，即时得到风险分析，
-- 不进入正式合同流程，避免污染 contract / review_task 业务数据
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

-- ---------- 模型配置（OpenAI 兼容协议，按用户隔离） ----------
-- 每人自带 Key（BYOK）：配置只属于创建者本人，互不可见；
-- 同一用户同一时刻仅一条 enabled=1 生效，不同用户互不影响。
-- api_key 落库保存，接口返回时脱敏，只在服务端解密使用
CREATE TABLE IF NOT EXISTS llm_config (
    id            BIGINT PRIMARY KEY AUTO_INCREMENT,
    owner_id      BIGINT       NOT NULL COMMENT '所属用户，配置按用户隔离',
    name          VARCHAR(100) NOT NULL COMMENT '配置名称，如 生产环境-GPT4o',
    provider      VARCHAR(50)  NOT NULL DEFAULT 'custom' COMMENT '供应商标识：openai/deepseek/qwen/custom 等，仅作展示与预设',
    base_url      VARCHAR(500) NOT NULL COMMENT '接口地址，含 /chat/completions 或仅到 /v1',
    api_key       VARCHAR(1000) NOT NULL COMMENT 'API Key，接口返回时脱敏',
    model         VARCHAR(150) NOT NULL COMMENT '模型名称，如 gpt-4o、deepseek-chat',
    temperature   DECIMAL(3, 2) NOT NULL DEFAULT 0.00 COMMENT '采样温度，审查场景建议 0',
    max_tokens    INT          NOT NULL DEFAULT 2048 COMMENT '单次响应最大 token 数',
    timeout_ms    INT          NOT NULL DEFAULT 60000 COMMENT '读取超时（毫秒）',
    json_mode     TINYINT      NOT NULL DEFAULT 1 COMMENT '是否发送 response_format=json_object，非全兼容模型可关闭',
    enabled       TINYINT      NOT NULL DEFAULT 0 COMMENT '1 为该用户当前生效配置，同一用户唯一',
    verify_status VARCHAR(20)  NOT NULL DEFAULT 'UNVERIFIED' COMMENT 'UNVERIFIED/SUCCESS/FAILED',
    verify_note   VARCHAR(500) NULL COMMENT '最近一次测试连接的说明，失败时含原因',
    verified_at   DATETIME     NULL COMMENT '最近一次测试连接时间',
    created_by    BIGINT       NULL COMMENT '创建人',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_llm_config_owner (owner_id, enabled)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='大模型接入配置（OpenAI 兼容协议，按用户隔离）';


CREATE INDEX idx_contract_status ON contract (status);
CREATE INDEX idx_contract_owner ON contract (owner_id);
CREATE INDEX idx_contract_dept ON contract (dept_id);
CREATE INDEX idx_contract_party ON contract (party_id);
CREATE INDEX idx_contract_sign_date ON contract (sign_date);
CREATE INDEX idx_review_task_contract ON review_task (contract_id);
CREATE INDEX idx_risk_item_task ON risk_item (review_task_id);
CREATE INDEX idx_approval_instance_contract ON approval_instance (contract_id);
CREATE INDEX idx_approval_node_instance ON approval_node (instance_id);
CREATE INDEX idx_performance_node_contract ON performance_node (contract_id);
CREATE INDEX idx_alert_record_node ON alert_record (node_id);
CREATE INDEX idx_notification_receiver ON notification (receiver_id);
CREATE INDEX idx_audit_log_user ON audit_log (user_id);
CREATE INDEX idx_audit_log_created ON audit_log (created_at);
CREATE INDEX idx_legal_provision_source ON legal_provision (source_id);
CREATE INDEX idx_legal_provision_topic ON legal_provision (topic);
CREATE INDEX idx_official_template_category ON official_template (category);
CREATE INDEX idx_baseline_rule_template ON baseline_rule (template_id);
CREATE INDEX idx_baseline_diff_contract ON baseline_diff (contract_id);
