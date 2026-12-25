package com.aiclm.dto;

import java.util.List;

/**
 * 会话式合同分析相关响应
 */
public final class ChatDtos {

    private ChatDtos() {
    }

    /** 会话列表项 */
    public record SessionVO(Long id, String title, int messageCount, String lastMessage,
                            String createdAt, String updatedAt) {
    }

    /** 附件解析信息，供前端如实展示抽取结果 */
    public record AttachmentVO(Long id, String fileName, long fileSize, String contentType, String fileExt,
                               String extractStatus, String extractStatusLabel, String extractNote,
                               int charCount, String preview) {
    }

    /** 消息项：分析类消息 content 为 AnalysisVO 的 JSON 字符串 */
    public record MessageVO(Long id, String role, String msgType, String content, String createdAt,
                            AttachmentVO attachment) {
    }

    /** 会话详情：含消息流 */
    public record SessionDetail(SessionVO session, List<MessageVO> messages) {
    }

    /** 单项风险：与正式审查的风险项字段保持一致，便于前端复用渲染 */
    public record RiskVO(String clauseNo, String clauseType, String clauseText, String ruleName,
                         String riskLevel, String riskLevelLabel, String riskDesc, String suggestion,
                         String legalBasis, String basisUrl) {
    }

    /** 要素项 */
    public record ElementVO(String clauseNo, String elementType, String elementValue) {
    }

    /** 分析结果：会话场景下不生成正式报告，只给出结论与依据 */
    public record AnalysisVO(String fileName, String extractStatus, String extractNote, int charCount,
                             int clauseCount, int total, int highCount, int mediumCount, int lowCount,
                             String conclusion, List<String> notices, List<RiskVO> risks,
                             List<ElementVO> elements) {
    }

    /** 发送文本消息请求 */
    public record SendTextRequest(String content) {
    }

    /** 新建会话请求 */
    public record CreateSessionRequest(String title) {
    }
}
