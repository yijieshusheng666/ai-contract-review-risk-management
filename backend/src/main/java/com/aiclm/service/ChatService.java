package com.aiclm.service;

import com.aiclm.ai.ClauseSplitter;
import com.aiclm.ai.ClauseUnit;
import com.aiclm.ai.DocumentExtractor;
import com.aiclm.ai.RuleEngine;
import com.aiclm.common.AuditService;
import com.aiclm.common.BizException;
import com.aiclm.common.Consts;
import com.aiclm.common.DateUtils;
import com.aiclm.common.LegalConsts;
import com.aiclm.common.UserContextHolder;
import com.aiclm.config.AppProperties;
import com.aiclm.dto.ChatDtos.AnalysisVO;
import com.aiclm.dto.ChatDtos.AttachmentVO;
import com.aiclm.dto.ChatDtos.ElementVO;
import com.aiclm.dto.ChatDtos.MessageVO;
import com.aiclm.dto.ChatDtos.RiskVO;
import com.aiclm.dto.ChatDtos.SessionDetail;
import com.aiclm.dto.ChatDtos.SessionVO;
import com.aiclm.entity.ChatAttachment;
import com.aiclm.entity.ChatMessage;
import com.aiclm.entity.ChatSession;
import com.aiclm.entity.ClauseRule;
import com.aiclm.mapper.ChatAttachmentMapper;
import com.aiclm.mapper.ChatMessageMapper;
import com.aiclm.mapper.ChatSessionMapper;
import com.aiclm.mapper.ClauseRuleMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * 会话式合同分析
 *
 * 与正式合同审查的区别：
 * - 面向临时咨询，会话严格按用户隔离，不做数据范围穿透
 * - 上传即分析，结果以消息形式回流，不写 contract / review_task，避免污染业务数据
 * - 复用同一套 ClauseSplitter 与 RuleEngine，保证与正式审查的判定口径一致
 *
 * 抽取失败（扫描件、加密 PDF、未配置 OCR）时如实返回说明，不臆造分析结果。
 */
@Service
@RequiredArgsConstructor
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);

    /** 允许上传的扩展名，与 DocumentExtractor 保持一致 */
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            "pdf", "docx", "doc", "txt", "md", "markdown",
            "png", "jpg", "jpeg", "bmp", "gif", "webp", "tif", "tiff");

    private static final String ROLE_USER = "USER";
    private static final String ROLE_ASSISTANT = "ASSISTANT";
    private static final String TYPE_TEXT = "TEXT";
    private static final String TYPE_ANALYSIS = "ANALYSIS";
    private static final String TYPE_NOTICE = "NOTICE";
    private static final String TYPE_ERROR = "ERROR";

    private final ChatSessionMapper sessionMapper;
    private final ChatMessageMapper messageMapper;
    private final ChatAttachmentMapper attachmentMapper;
    private final ClauseRuleMapper ruleMapper;
    private final ClauseSplitter splitter;
    private final RuleEngine ruleEngine;
    private final DocumentExtractor extractor;
    private final AuditService auditService;
    private final AppProperties props;

    // ---------- 会话 ----------

    public List<SessionVO> listSessions() {
        Long ownerId = currentUserId();
        return sessionMapper.selectList(new QueryWrapper<ChatSession>()
                        .eq("owner_id", ownerId)
                        .orderByDesc("updated_at", "id"))
                .stream().map(this::toSessionVO).toList();
    }

    /** 新建会话：标题为空时给一个可识别的默认值，首条消息后再回填 */
    @Transactional
    public SessionDetail createSession(String title) {
        ChatSession session = new ChatSession();
        session.setOwnerId(currentUserId());
        session.setTitle(StringUtils.hasText(title) ? title.trim() : "新的合同分析");
        session.setMessageCount(0);
        sessionMapper.insert(session);
        // 时间字段由数据库默认值生成，回查一次才能拿到真实创建时间
        return new SessionDetail(toSessionVO(sessionMapper.selectById(session.getId())), List.of());
    }

    public SessionDetail getSession(Long sessionId) {
        ChatSession session = requireOwnedSession(sessionId);
        List<ChatMessage> messages = messageMapper.selectList(new QueryWrapper<ChatMessage>()
                .eq("session_id", sessionId).orderByAsc("id"));
        Set<Long> attachmentIds = new LinkedHashSet<>();
        messages.stream().map(ChatMessage::getAttachmentId).filter(java.util.Objects::nonNull)
                .forEach(attachmentIds::add);
        java.util.Map<Long, ChatAttachment> attachments = attachmentIds.isEmpty() ? java.util.Map.of()
                : attachmentMapper.selectBatchIds(attachmentIds).stream()
                .collect(java.util.stream.Collectors.toMap(ChatAttachment::getId, a -> a, (a, b) -> a));
        List<MessageVO> vos = messages.stream()
                .map(m -> new MessageVO(m.getId(), m.getRole(), m.getMsgType(), m.getContent(),
                        DateUtils.format(m.getCreatedAt()),
                        m.getAttachmentId() == null ? null : toAttachmentVO(attachments.get(m.getAttachmentId()))))
                .toList();
        return new SessionDetail(toSessionVO(session), vos);
    }

    /** 删除会话：连同消息与附件记录一并清理，磁盘文件保留以备追溯 */
    @Transactional
    public void deleteSession(Long sessionId) {
        requireOwnedSession(sessionId);
        messageMapper.delete(new QueryWrapper<ChatMessage>().eq("session_id", sessionId));
        attachmentMapper.delete(new QueryWrapper<ChatAttachment>().eq("session_id", sessionId));
        sessionMapper.deleteById(sessionId);
        auditService.record(Consts.AUDIT_EDIT, "chat_session", sessionId, "删除分析会话");
    }

    // ---------- 消息 ----------

    /**
     * 纯文本消息：不做审查，仅作为对话留痕
     * 真正的分析由上传接口触发，避免把随口一句话当成合同去跑规则
     */
    @Transactional
    public MessageVO sendText(Long sessionId, String content) {
        ChatSession session = requireOwnedSession(sessionId);
        if (!StringUtils.hasText(content)) {
            throw BizException.badRequest("消息内容不能为空");
        }
        ChatMessage message = appendMessage(session, ROLE_USER, TYPE_TEXT, content.trim(), null);
        touchSession(session, message.getContent());
        return new MessageVO(message.getId(), message.getRole(), message.getMsgType(), message.getContent(),
                DateUtils.format(message.getCreatedAt()), null);
    }

    /**
     * 上传并分析：落盘 -> 抽取文本 -> 规则比对 -> 结果入库
     * 抽取失败时写入 NOTICE/ERROR 消息，让用户知道为什么没有分析结果
     */
    @Transactional
    public SessionDetail uploadAndAnalyze(Long sessionId, MultipartFile file) {
        ChatSession session = requireOwnedSession(sessionId);
        if (file == null || file.isEmpty()) {
            throw BizException.badRequest("上传文件为空");
        }
        String original = StringUtils.hasText(file.getOriginalFilename()) ? file.getOriginalFilename() : "contract";
        String safeName = original.replaceAll("[\\\\/:*?\"<>|]", "_");
        String ext = extensionOf(safeName);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw BizException.badRequest("不支持的文件类型：" + (ext.isEmpty() ? "未知" : ext)
                    + "。支持 PDF、DOCX、DOC、TXT、MD 及常见图片格式。");
        }

        ChatAttachment attachment = saveFile(sessionId, file, safeName, ext);
        // 抽取结果决定后续能否分析，状态与说明原样落库
        DocumentExtractor.ExtractResult result = extractor.extract(
                Paths.get(attachment.getFilePath()), ext);
        attachment.setExtractStatus(result.status());
        attachment.setExtractText(result.text());
        attachment.setExtractNote(result.note());
        attachment.setCharCount(result.charCount());
        attachmentMapper.updateById(attachment);

        ChatMessage userMessage = appendMessage(session, ROLE_USER, TYPE_TEXT,
                "上传合同文件：" + safeName, attachment.getId());

        if (DocumentExtractor.STATUS_SUCCESS.equals(result.status())) {
            AnalysisVO analysis = analyze(safeName, attachment, result.text());
            String json = com.aiclm.common.JsonUtils.toJson(analysis);
            appendMessage(session, ROLE_ASSISTANT, TYPE_ANALYSIS, json, null);
            touchSession(session, summaryOf(analysis));
        } else {
            // 抽取失败：明确告知原因，不生成任何"分析结果"
            String text = result.note() == null ? "文件解析失败，无法分析。" : result.note();
            appendMessage(session, ROLE_ASSISTANT, TYPE_ERROR, text, null);
            touchSession(session, "解析失败：" + safeName);
            log.info("会话 {} 附件 {} 抽取未成功：{}", sessionId, safeName, result.status());
        }
        return getSession(sessionId);
    }

    // ---------- 分析 ----------

    /**
     * 规则比对：与正式审查使用同一套规则库与切分器
     * 会话场景不落 review_task，只把结果组装成一次性响应
     */
    private AnalysisVO analyze(String fileName, ChatAttachment attachment, String text) {
        List<ClauseUnit> units = splitter.split(text);
        List<ClauseRule> rules = ruleMapper.selectList(
                new QueryWrapper<ClauseRule>().eq("enabled", 1));
        List<ClauseRule> ruleModeRules = rules.stream()
                .filter(r -> Consts.MATCH_RULE.equals(r.getMatchMode())).toList();

        List<RuleEngine.MatchedRule> matched = new ArrayList<>();
        for (ClauseUnit unit : units) {
            matched.addAll(ruleEngine.matchClauseRules(ruleModeRules, unit));
        }
        matched.addAll(ruleEngine.matchGroupAbsentRules(ruleModeRules, units));
        matched.addAll(ruleEngine.matchMissingRules(ruleModeRules, units));

        // 同一规则在同一条款上只保留一次，避免重复插入产生噪声
        Set<String> seen = new LinkedHashSet<>();
        List<RiskVO> risks = new ArrayList<>();
        for (RuleEngine.MatchedRule hit : matched) {
            String key = hit.rule().getId() + "|" + hit.clauseNo();
            if (!seen.add(key)) {
                continue;
            }
            ClauseRule rule = hit.rule();
            risks.add(new RiskVO(hit.clauseNo(), clauseTypeOf(units, hit.clauseNo()),
                    hit.clauseText(), rule.getRuleName(), rule.getRiskLevel(),
                    levelLabel(rule.getRiskLevel()), rule.getRiskDesc(), rule.getSuggestion(),
                    rule.getLegalBasis(), rule.getSourceUrl()));
        }
        // 高风险优先，便于用户第一眼看到最需要处理的条款
        risks.sort(Comparator.comparingInt((RiskVO r) -> levelRank(r.riskLevel()))
                .thenComparing(RiskVO::clauseNo));

        List<ElementVO> elements = extractElements(units);
        int high = (int) risks.stream().filter(r -> Consts.RISK_HIGH.equals(r.riskLevel())).count();
        int medium = (int) risks.stream().filter(r -> Consts.RISK_MEDIUM.equals(r.riskLevel())).count();
        int low = (int) risks.stream().filter(r -> Consts.RISK_LOW.equals(r.riskLevel())).count();

        List<String> notices = new ArrayList<>();
        notices.add("分析基于确定性规则库（共 " + ruleModeRules.size() + " 条启用规则），"
                + "不包含语义判断；规则覆盖不到的问题不会体现在结果中。");
        notices.add("如需逐条语义审查与正式审查报告，请将合同登记为合同草稿后提交预审。");
        notices.add(LegalConsts.NOTICE_NPC_STANDARD_TEXT);
        notices.add("会话分析结果仅作审阅参考，不构成法律意见。");

        return new AnalysisVO(fileName, attachment.getExtractStatus(), attachment.getExtractNote(),
                attachment.getCharCount(), units.size(), risks.size(), high, medium, low,
                conclusion(risks.size(), high, medium, low), notices, risks, elements);
    }

    /** 结论用一句话说清，避免用户还要自己数 */
    private String conclusion(int total, int high, int medium, int low) {
        if (total == 0) {
            return "未命中任何风险规则。需要说明的是，这只代表规则库覆盖范围内未发现问题，"
                    + "不等于合同没有风险。";
        }
        StringBuilder out = new StringBuilder();
        out.append("共发现 ").append(total).append(" 项风险：高风险 ").append(high)
                .append(" 项、中风险 ").append(medium).append(" 项、低风险 ").append(low).append(" 项。");
        if (high > 0) {
            out.append("其中高风险项建议在签署前优先处理。");
        }
        return out.toString();
    }

    /** 从条款文本中提取少量关键要素，仅作辅助展示 */
    private List<ElementVO> extractElements(List<ClauseUnit> units) {
        List<ElementVO> elements = new ArrayList<>();
        for (ClauseUnit unit : units) {
            String text = unit.text();
            if (unit.clauseType() != null && unit.clauseType().equals("PARTY")) {
                for (String line : text.split("\n")) {
                    String trimmed = line.strip();
                    if (trimmed.startsWith("甲方") || trimmed.startsWith("乙方")) {
                        elements.add(new ElementVO(unit.clauseNo(), "SUBJECT", trimmed));
                    }
                }
            }
            if (unit.clauseType() != null && unit.clauseType().equals("PRICE")) {
                java.util.regex.Matcher matcher = java.util.regex.Pattern
                        .compile("(?:人民币)?\\s*([0-9][0-9,]*(?:\\.\\d+)?)\\s*元")
                        .matcher(text);
                if (matcher.find()) {
                    elements.add(new ElementVO(unit.clauseNo(), "AMOUNT", matcher.group(1) + " 元"));
                }
            }
        }
        return elements;
    }

    private String clauseTypeOf(List<ClauseUnit> units, String clauseNo) {
        return units.stream().filter(u -> u.clauseNo() != null && u.clauseNo().equals(clauseNo))
                .map(ClauseUnit::clauseType).findFirst().orElse(null);
    }

    // ---------- 内部工具 ----------

    private ChatAttachment saveFile(Long sessionId, MultipartFile file, String safeName, String ext) {
        Path dir = Paths.get(props.getStorage().getRoot()).toAbsolutePath().normalize()
                .resolve("chat_" + sessionId);
        try {
            Files.createDirectories(dir);
            Path target = dir.resolve(UUID.randomUUID() + "_" + safeName);
            file.transferTo(target.toFile());
            ChatAttachment attachment = new ChatAttachment();
            attachment.setSessionId(sessionId);
            attachment.setFileName(safeName);
            attachment.setFilePath(target.toAbsolutePath().toString());
            attachment.setFileSize(file.getSize());
            attachment.setContentType(file.getContentType());
            attachment.setFileExt(ext);
            attachment.setExtractStatus("PENDING");
            attachment.setCharCount(0);
            attachment.setUploadedBy(currentUserId());
            attachmentMapper.insert(attachment);
            return attachment;
        } catch (IOException e) {
            throw BizException.error("文件保存失败：" + e.getMessage());
        }
    }

    private ChatMessage appendMessage(ChatSession session, String role, String msgType, String content,
                                      Long attachmentId) {
        ChatMessage message = new ChatMessage();
        message.setSessionId(session.getId());
        message.setRole(role);
        message.setMsgType(msgType);
        message.setContent(content);
        message.setAttachmentId(attachmentId);
        messageMapper.insert(message);
        // created_at 由数据库默认值生成，回查以拿到真实时间
        return messageMapper.selectById(message.getId());
    }

    /** 回填会话摘要，供列表展示；标题在首条消息时自动生成 */
    private void touchSession(ChatSession session, String lastMessage) {
        ChatSession update = new ChatSession();
        update.setId(session.getId());
        Long count = messageMapper.selectCount(new QueryWrapper<ChatMessage>()
                .eq("session_id", session.getId()));
        update.setMessageCount(count == null ? 0 : count.intValue());
        update.setLastMessage(truncate(lastMessage, 200));
        if ("新的合同分析".equals(session.getTitle()) && StringUtils.hasText(lastMessage)) {
            update.setTitle(truncate(lastMessage, 40));
        }
        sessionMapper.updateById(update);
    }

    private String summaryOf(AnalysisVO analysis) {
        return "发现 " + analysis.total() + " 项风险（高 " + analysis.highCount()
                + " / 中 " + analysis.mediumCount() + " / 低 " + analysis.lowCount() + "）";
    }

    private ChatSession requireOwnedSession(Long sessionId) {
        ChatSession session = sessionMapper.selectById(sessionId);
        if (session == null) {
            throw BizException.notFound("会话不存在：" + sessionId);
        }
        if (!session.getOwnerId().equals(currentUserId())) {
            // 会话是个人临时空间，不做部门内共享，越权直接拒绝
            throw BizException.forbidden("无权访问他人会话");
        }
        return session;
    }

    private Long currentUserId() {
        return UserContextHolder.require().getUserId();
    }

    private String extensionOf(String fileName) {
        int index = fileName.lastIndexOf('.');
        if (index < 0 || index == fileName.length() - 1) {
            return "";
        }
        return fileName.substring(index + 1).toLowerCase(Locale.ROOT);
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() > max ? value.substring(0, max) + "…" : value;
    }

    private int levelRank(String level) {
        if (Consts.RISK_HIGH.equals(level)) {
            return 0;
        }
        if (Consts.RISK_MEDIUM.equals(level)) {
            return 1;
        }
        if (Consts.RISK_LOW.equals(level)) {
            return 2;
        }
        return 3;
    }

    private String levelLabel(String level) {
        return switch (level == null ? "" : level) {
            case Consts.RISK_HIGH -> "高风险";
            case Consts.RISK_MEDIUM -> "中风险";
            case Consts.RISK_LOW -> "低风险";
            default -> level == null ? "-" : level;
        };
    }

    private SessionVO toSessionVO(ChatSession s) {
        return new SessionVO(s.getId(), s.getTitle(), s.getMessageCount() == null ? 0 : s.getMessageCount(),
                s.getLastMessage(), DateUtils.format(s.getCreatedAt()), DateUtils.format(s.getUpdatedAt()));
    }

    private AttachmentVO toAttachmentVO(ChatAttachment a) {
        if (a == null) {
            return null;
        }
        String preview = a.getExtractText() == null ? null
                : truncate(a.getExtractText().replaceAll("\\s+", " "), 120);
        return new AttachmentVO(a.getId(), a.getFileName(), a.getFileSize() == null ? 0 : a.getFileSize(),
                a.getContentType(), a.getFileExt(), a.getExtractStatus(), extractStatusLabel(a.getExtractStatus()),
                a.getExtractNote(), a.getCharCount() == null ? 0 : a.getCharCount(), preview);
    }

    private String extractStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "SUCCESS" -> "解析成功";
            case "FAILED" -> "解析失败";
            case "UNSUPPORTED" -> "格式不支持";
            case "PENDING" -> "待解析";
            default -> status == null ? "-" : status;
        };
    }

    /** 分页读取消息，供后续可能的无限滚加载扩展 */
    public Page<ChatMessage> pageMessages(Long sessionId, int page, int size) {
        requireOwnedSession(sessionId);
        return messageMapper.selectPage(new Page<>(page, size), new QueryWrapper<ChatMessage>()
                .eq("session_id", sessionId).orderByDesc("id"));
    }
}
