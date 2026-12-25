package com.aiclm.common;

/**
 * 业务枚举常量（状态值与需求文档表 4-1 等保持一致）
 */
public final class Consts {

    private Consts() {
    }

    // ---------- 合同状态（表 4-1 主流程阶段） ----------
    public static final String DRAFT = "DRAFT";
    public static final String AI_REVIEWING = "AI_REVIEWING";
    public static final String LEGAL_REVIEW = "LEGAL_REVIEW";
    public static final String APPROVING = "APPROVING";
    public static final String SIGNING = "SIGNING";
    public static final String PERFORMING = "PERFORMING";
    public static final String ARCHIVED = "ARCHIVED";
    /** 异常流程：履约中双方协商终止 */
    public static final String TERMINATED = "TERMINATED";

    // ---------- 合同类型（模板分类六类 + 涉外） ----------
    public static final String TYPE_PURCHASE = "PURCHASE";
    public static final String TYPE_SALES = "SALES";
    public static final String TYPE_SERVICE = "SERVICE";
    public static final String TYPE_LEASE = "LEASE";
    public static final String TYPE_CONFIDENTIAL = "CONFIDENTIAL";
    public static final String TYPE_LABOR = "LABOR";
    /** 业务约束要求涉外合同关闭快速通道，模板分类未覆盖，故在合同类型中补充 */
    public static final String TYPE_FOREIGN = "FOREIGN";

    // ---------- 风险等级 ----------
    public static final String RISK_HIGH = "HIGH";
    public static final String RISK_MEDIUM = "MEDIUM";
    public static final String RISK_LOW = "LOW";
    public static final String RISK_NONE = "NONE";

    // ---------- 审查任务状态 ----------
    public static final String REVIEW_PENDING = "PENDING";
    public static final String REVIEW_RUNNING = "RUNNING";
    public static final String REVIEW_SUCCESS = "SUCCESS";
    public static final String REVIEW_FAILED = "FAILED";
    /** 预审重试两次仍失败，转人工审查 */
    public static final String REVIEW_MANUAL = "MANUAL";

    // ---------- 语义分析状态 ----------
    public static final String SEMANTIC_DONE = "DONE";
    public static final String SEMANTIC_FAILED = "FAILED";
    public static final String SEMANTIC_SKIPPED = "SKIPPED";

    // ---------- 风险项复核结果 ----------
    public static final String REVIEW_ACCEPTED = "ACCEPTED";
    public static final String REVIEW_MODIFIED = "MODIFIED";
    public static final String REVIEW_REJECTED = "REJECTED";

    // ---------- 审批 ----------
    public static final String INSTANCE_RUNNING = "RUNNING";
    public static final String INSTANCE_APPROVED = "APPROVED";
    public static final String INSTANCE_REJECTED = "REJECTED";

    public static final String NODE_PENDING = "PENDING";
    public static final String NODE_APPROVED = "APPROVED";
    public static final String NODE_REJECTED = "REJECTED";
    public static final String NODE_CANCELLED = "CANCELLED";

    public static final String NODE_TYPE_APPROVAL = "APPROVAL";
    public static final String NODE_TYPE_COUNTERSIGN = "COUNTERSIGN";
    public static final String NODE_TYPE_ADD_SIGN = "ADD_SIGN";

    public static final String MODE_SERIAL = "SERIAL";
    public static final String MODE_PARALLEL = "PARALLEL";

    public static final String ACTION_APPROVE = "APPROVE";
    public static final String ACTION_REJECT = "REJECT";

    // ---------- 履约节点 ----------
    public static final String PERF_PAYMENT = "PAYMENT";
    public static final String PERF_DELIVERY = "DELIVERY";
    public static final String PERF_ACCEPTANCE = "ACCEPTANCE";
    public static final String PERF_EXPIRY = "EXPIRY";

    public static final String PERF_PENDING = "PENDING";
    public static final String PERF_FINISHED = "FINISHED";
    public static final String PERF_CANCELLED = "CANCELLED";

    // ---------- 预警与消息 ----------
    public static final String CHANNEL_INNER = "INNER";
    public static final String CHANNEL_EMAIL = "EMAIL";
    public static final String CHANNEL_SMS = "SMS";

    public static final String ALERT_PENDING = "PENDING";
    public static final String ALERT_SENT = "SENT";
    public static final String ALERT_FAILED = "FAILED";

    /** 三级预警：到期前 30/7/1 天 */
    public static final int ALERT_LEVEL_30 = 1;
    public static final int ALERT_LEVEL_7 = 2;
    public static final int ALERT_LEVEL_1 = 3;
    /** 节点已逾期 */
    public static final int ALERT_LEVEL_OVERDUE = 4;
    /** 逾期超过宽限期，升级至法务 */
    public static final int ALERT_LEVEL_ESCALATE = 5;

    public static final String NOTIFY_APPROVAL_TIMEOUT = "APPROVAL_TIMEOUT";
    public static final String NOTIFY_APPROVAL_ESCALATE = "APPROVAL_ESCALATE";
    public static final String NOTIFY_APPROVAL_REJECTED = "APPROVAL_REJECTED";
    public static final String NOTIFY_WEEKLY_DIGEST = "WEEKLY_DIGEST";
    public static final String NOTIFY_ARCHIVE_READY = "ARCHIVE_READY";
    public static final String NOTIFY_ALERT = "ALERT";

    // ---------- 条款类型 ----------
    public static final String CLAUSE_PARTY = "PARTY";
    public static final String CLAUSE_SUBJECT = "SUBJECT";
    public static final String CLAUSE_PRICE = "PRICE";
    public static final String CLAUSE_LIABILITY = "LIABILITY";
    public static final String CLAUSE_DISPUTE = "DISPUTE";
    public static final String CLAUSE_CONFIDENTIALITY = "CONFIDENTIALITY";
    public static final String CLAUSE_IP = "IP";
    public static final String CLAUSE_TERM = "TERM";
    public static final String CLAUSE_FORCE_MAJEURE = "FORCE_MAJEURE";
    public static final String CLAUSE_OTHER = "OTHER";
    public static final String CLAUSE_ANY = "ANY";

    // ---------- 要素类型（FR-02-02） ----------
    public static final String ELEMENT_SUBJECT = "SUBJECT";
    public static final String ELEMENT_OBJECT = "OBJECT";
    public static final String ELEMENT_AMOUNT = "AMOUNT";
    public static final String ELEMENT_PAYMENT_METHOD = "PAYMENT_METHOD";
    public static final String ELEMENT_LIABILITY = "LIABILITY";
    public static final String ELEMENT_DISPUTE = "DISPUTE";

    public static final String SOURCE_RULE = "RULE";
    public static final String SOURCE_MODEL = "MODEL";

    public static final String MATCH_RULE = "RULE";
    public static final String MATCH_SEMANTIC = "SEMANTIC";

    // ---------- 数据范围 ----------
    public static final String SCOPE_SELF = "SELF";
    public static final String SCOPE_DEPT = "DEPT";
    public static final String SCOPE_ALL = "ALL";

    // ---------- 附件类别 ----------
    public static final String ATTACHMENT = "ATTACHMENT";
    public static final String SIGNED_FILE = "SIGNED_FILE";
    public static final String EVIDENCE = "EVIDENCE";

    // ---------- 变更类型 ----------
    public static final String CHANGE_AMOUNT = "AMOUNT";
    public static final String CHANGE_TERM = "TERM";
    public static final String CHANGE_NODE = "NODE";
    public static final String CHANGE_TERMINATION = "TERMINATION";
    public static final String CHANGE_SUPPLEMENT = "SUPPLEMENT";

    // ---------- 审计动作 ----------
    public static final String AUDIT_LOGIN_SUCCESS = "LOGIN_SUCCESS";
    public static final String AUDIT_LOGIN_FAIL = "LOGIN_FAIL";
    public static final String AUDIT_LOGIN_LOCKED = "LOGIN_LOCKED";
    public static final String AUDIT_VIEW_CONTRACT = "VIEW_CONTRACT";
    public static final String AUDIT_ACCESS_DENIED = "ACCESS_DENIED";
    public static final String AUDIT_STATUS_CHANGE = "STATUS_CHANGE";
    public static final String AUDIT_EXPORT = "EXPORT";
    public static final String AUDIT_SEAL = "SEAL";
    public static final String AUDIT_APPROVAL = "APPROVAL";
    public static final String AUDIT_RISK_REVIEW = "RISK_REVIEW";
    public static final String AUDIT_EDIT = "EDIT";
    public static final String AUDIT_UNLOCK = "UNLOCK";
}
