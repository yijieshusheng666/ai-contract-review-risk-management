package com.aiclm.dto;

import java.util.List;

/**
 * 法律依据知识库相关响应
 */
public final class LegalDtos {

    private LegalDtos() {
    }

    /** 来源目录项：含链接、发布/施行日期、版本号、效力状态与行业获取部门 */
    public record SourceVO(Long id, String code, String name, String sourceType, String typeLabel,
                           String authority, String docNo, String versionNo, String publishDate,
                           String effectiveDate, String abolishDate, String validity, String validityLabel,
                           String officialUrl, String mirrorUrl, String industry, String obtainDept,
                           String caveat, String remark, int provisionCount) {
    }

    /** 条文项：附带来源信息，便于正式引用时展示完整出处 */
    public record ProvisionVO(Long id, String sourceName, String sourceType, String sourceUrl,
                              String articleNo, String title, String content, String topic, String topicLabel,
                              String businessNote, String validity, String validityLabel,
                              String citation, String citationNotice) {
    }

    /** 示范文本条目 */
    public record OfficialTemplateVO(Long id, String name, String category, String categoryLabel, String gfNo,
                                     String authority, String publishDate, String effectiveDate, String versionNo,
                                     String validity, String validityLabel, String docUrl, String riskNotice,
                                     List<String> keyClauses, String equalityNote, String sealNote,
                                     boolean industryOnly, String obtainDept, String remark) {
    }

    /** 引用结果：含“电子文本与标准文本不一致以标准文本为准”的核对提示 */
    public record CitationVO(String citation, String articleNo, String sourceName, String sourceType,
                             String sourceUrl, String publishDate, String effectiveDate, String validity,
                             String validityLabel, String content, List<String> notices) {
    }

    /** 示范文本比对结果 */
    public record BaselineDiffVO(Long id, String baselineName, String gfNo, String baselineUrl, String ruleType,
                                 String ruleTypeLabel, String clauseNo, String clauseText, String diffType,
                                 String diffTypeLabel, String riskLevel, String diffDesc, String suggestion,
                                 String legalBasis, String sourceUrl) {
    }

    /** 比对汇总：基准信息、依据说明与差异清单 */
    public record BaselineCompareVO(Long contractId, Long versionId, Integer versionNo, String templateName,
                                    Long officialTemplateId, String baselineName, String gfNo, String baselineUrl,
                                    String baselineValidity, String baselineValidityLabel, String baselineRemark,
                                    String legalBasisNote, String riskNotice, List<String> keyClauses,
                                    String sealNote, String equalityNote, String obtainDept, boolean industryOnly,
                                    int total, int highCount, int mediumCount, int lowCount,
                                    List<BaselineDiffVO> items) {
    }

    /** 示范文本库检索条件 */
    public record BaselineQuery(String category, String keyword, Boolean includeAbolished) {
    }
}
