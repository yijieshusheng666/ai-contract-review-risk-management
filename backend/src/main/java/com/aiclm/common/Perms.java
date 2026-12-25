package com.aiclm.common;

/**
 * 功能权限码（对应需求文档表 2-2 功能权限矩阵）
 */
public final class Perms {

    private Perms() {
    }

    public static final String CONTRACT_DRAFT_WRITE = "contract:draft:write";
    public static final String CONTRACT_READ = "contract:read";
    public static final String CONTRACT_CONTENT_WRITE = "contract:content:write";
    public static final String REVIEW_TRIGGER = "review:trigger";
    public static final String REVIEW_READ = "review:read";
    public static final String REVIEW_PASS_WRITE = "review:pass:write";
    public static final String RISK_REVIEW_WRITE = "risk:review:write";
    public static final String APPROVAL_READ = "approval:read";
    public static final String APPROVAL_WRITE = "approval:write";
    public static final String SEAL_READ = "seal:read";
    public static final String SEAL_WRITE = "seal:write";
    public static final String PERFORMANCE_READ = "performance:read";
    public static final String PERFORMANCE_WRITE = "performance:write";
    public static final String RULE_READ = "rule:read";
    public static final String RULE_WRITE = "rule:write";
    public static final String TEMPLATE_READ = "template:read";
    public static final String TEMPLATE_WRITE = "template:write";
    public static final String REPORT_READ = "report:read";
    public static final String ORG_WRITE = "org:write";
    public static final String AUDIT_READ = "audit:read";
    public static final String CONFIG_WRITE = "config:write";
    public static final String ROUTE_WRITE = "route:write";
    public static final String ARCHIVE_WRITE = "archive:write";
    public static final String CHANGE_WRITE = "change:write";
    public static final String EXPORT_WRITE = "export:write";
    public static final String NOTIFY_READ = "notify:read";
    public static final String ALERT_SCAN = "alert:scan";
}
