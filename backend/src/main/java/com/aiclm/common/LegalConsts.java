package com.aiclm.common;

import java.util.Map;

/**
 * 法律依据相关的固定判定与提示文案
 * 集中维护，避免同一提示文案在服务、报告、前端多处漂移
 */
public final class LegalConsts {

    private LegalConsts() {
    }

    // ---------- 来源类型 ----------
    public static final String TYPE_CONSTITUTION = "CONSTITUTION";
    public static final String TYPE_LAW = "LAW";
    public static final String TYPE_ADMIN_REGULATION = "ADMIN_REGULATION";
    public static final String TYPE_LOCAL_REGULATION = "LOCAL_REGULATION";
    public static final String TYPE_JUDICIAL_INTERPRETATION = "JUDICIAL_INTERPRETATION";
    public static final String TYPE_DEPARTMENT_RULE = "DEPARTMENT_RULE";
    public static final String TYPE_POLICY_DOC = "POLICY_DOC";
    public static final String TYPE_TEMPLATE_LIB = "OFFICIAL_TEMPLATE_LIB";

    // ---------- 效力状态 ----------
    public static final String VALID = "VALID";
    public static final String AMENDED = "AMENDED";
    public static final String ABOLISHED = "ABOLISHED";
    public static final String DRAFT = "DRAFT";

    // ---------- 依据主题 ----------
    public static final String TOPIC_INTERPRETATION = "CONTRACT_INTERPRETATION";
    public static final String TOPIC_FORM_CLAUSE = "FORM_CLAUSE";
    public static final String TOPIC_DAMAGES = "LIQUIDATED_DAMAGES";
    public static final String TOPIC_VALIDITY = "VALIDITY";
    public static final String TOPIC_PARITY = "PARITY";
    public static final String TOPIC_SIGNATURE = "SIGNATURE";
    public static final String TOPIC_PERFORMANCE = "PERFORMANCE";
    public static final String TOPIC_FORCE_MAJEURE = "FORCE_MAJEURE";

    // ---------- 比对规则类型 ----------
    public static final String RULE_REQUIRED = "REQUIRED";
    public static final String RULE_EQUALITY = "EQUALITY";
    public static final String RULE_SEAL = "SEAL";
    public static final String RULE_HIGHLIGHT = "HIGHLIGHT";

    // ---------- 差异类型 ----------
    public static final String DIFF_MISSING = "MISSING";
    public static final String DIFF_DEVIATED = "DEVIATED";
    public static final String DIFF_UNEQUAL = "UNEQUAL";
    public static final String DIFF_UNMARKED = "UNMARKED";

    /** 国家法律法规数据库的官方提示，正式引用时必须随引用一并展示 */
    public static final String NOTICE_NPC_STANDARD_TEXT =
            "国家法律法规数据库提供的电子文本与法律规定的标准文本不一致的，使用时请引用标准文本。"
                    + "正式引用前请在国家法律法规数据库核对，或下载公报 PDF 版本比对。";

    /** 司法解释的核对提示 */
    public static final String NOTICE_SPC_VERIFY =
            "司法解释以最高人民法院官网及《最高人民法院公报》刊载文本为准，引用前请核对文号与施行日期。";

    /** 行政法规与部门规章的核对提示 */
    public static final String NOTICE_GOV_VERIFY =
            "行政法规、部门规章以国务院政策文件库及国家规章库公布的正式版本为准，注意是否已被修正或废止。";

    /** 示范文本的性质提示 */
    public static final String NOTICE_TEMPLATE_NATURE =
            "合同示范文本供当事人参照使用，条款可修改、补充，不具有强制适用效力，也不替代法律、行政法规的强制性规定。";

    /** 示范文本作为比对基准的法律依据说明 */
    public static final String NOTICE_BASELINE_BASIS =
            "比对基准依据《民法典》第四百七十条第二款「当事人可以参照各类合同的示范文本订立合同」，"
                    + "并参照法释〔2023〕13号第九条：使用示范文本不排除格式条款规则的适用，仍需履行提示说明义务。";

    /** 行业专用文本提示 */
    public static final String NOTICE_INDUSTRY_ONLY =
            "该文本为行业专用示范文本，全国合同示范文本库仅作收录展示，正式使用请到对应主管部门官网获取最新版本。";

    private static final Map<String, String> TYPE_LABELS = Map.of(
            TYPE_CONSTITUTION, "宪法",
            TYPE_LAW, "法律",
            TYPE_ADMIN_REGULATION, "行政法规",
            TYPE_LOCAL_REGULATION, "地方性法规",
            TYPE_JUDICIAL_INTERPRETATION, "司法解释",
            TYPE_DEPARTMENT_RULE, "部门规章",
            TYPE_POLICY_DOC, "政策文件库",
            TYPE_TEMPLATE_LIB, "合同示范文本库");

    private static final Map<String, String> VALIDITY_LABELS = Map.of(
            VALID, "现行有效",
            AMENDED, "已修正",
            ABOLISHED, "已废止",
            DRAFT, "征求意见稿");

    private static final Map<String, String> TOPIC_LABELS = Map.of(
            TOPIC_INTERPRETATION, "合同解释",
            TOPIC_FORM_CLAUSE, "格式条款",
            TOPIC_DAMAGES, "违约金调整",
            TOPIC_VALIDITY, "合同效力",
            TOPIC_PARITY, "条款对等性",
            TOPIC_SIGNATURE, "签章与代理",
            TOPIC_PERFORMANCE, "履行与义务",
            TOPIC_FORCE_MAJEURE, "不可抗力");

    private static final Map<String, String> RULE_TYPE_LABELS = Map.of(
            RULE_REQUIRED, "必备条款",
            RULE_EQUALITY, "条款对等性",
            RULE_SEAL, "签章规范",
            RULE_HIGHLIGHT, "重点条款标注");

    private static final Map<String, String> DIFF_LABELS = Map.of(
            DIFF_MISSING, "缺少示范条款",
            DIFF_DEVIATED, "偏离示范表述",
            DIFF_UNEQUAL, "权利义务不对等",
            DIFF_UNMARKED, "重点条款未标注");

    /** 示范文本分类标签，与合同类型分类保持一致的业务口径 */
    private static final Map<String, String> CATEGORY_LABELS = Map.of(
            "SALES", "买卖与销售",
            "PURCHASE", "买卖与采购",
            "LEASE", "租赁",
            "CONSTRUCTION", "建设工程",
            "SERVICE", "服务与承揽",
            "COMMISSION", "委托",
            "CUSTODY", "保管与仓储",
            "OTHER", "其他");

    public static String categoryLabel(String category) {
        return CATEGORY_LABELS.getOrDefault(category == null ? "" : category,
                category == null ? "-" : category);
    }

    public static String typeLabel(String type) {
        return TYPE_LABELS.getOrDefault(type == null ? "" : type, type == null ? "-" : type);
    }

    public static String validityLabel(String validity) {
        return VALIDITY_LABELS.getOrDefault(validity == null ? "" : validity, validity == null ? "-" : validity);
    }

    public static String topicLabel(String topic) {
        return TOPIC_LABELS.getOrDefault(topic == null ? "" : topic, topic == null ? "-" : topic);
    }

    public static String ruleTypeLabel(String ruleType) {
        return RULE_TYPE_LABELS.getOrDefault(ruleType == null ? "" : ruleType,
                ruleType == null ? "-" : ruleType);
    }

    public static String diffLabel(String diffType) {
        return DIFF_LABELS.getOrDefault(diffType == null ? "" : diffType, diffType == null ? "-" : diffType);
    }

    /** 按来源类型给出对应的核对提示 */
    public static String noticeOf(String sourceType) {
        if (TYPE_LAW.equals(sourceType) || TYPE_CONSTITUTION.equals(sourceType)
                || TYPE_LOCAL_REGULATION.equals(sourceType) || TYPE_ADMIN_REGULATION.equals(sourceType)) {
            return NOTICE_NPC_STANDARD_TEXT;
        }
        if (TYPE_JUDICIAL_INTERPRETATION.equals(sourceType)) {
            return NOTICE_SPC_VERIFY;
        }
        if (TYPE_TEMPLATE_LIB.equals(sourceType)) {
            return NOTICE_TEMPLATE_NATURE;
        }
        return NOTICE_GOV_VERIFY;
    }
}
