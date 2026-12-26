package com.aiclm.controller;

import com.aiclm.common.ApiResponse;
import com.aiclm.dto.ChatDtos.CreateSessionRequest;
import com.aiclm.dto.ChatDtos.MessageVO;
import com.aiclm.dto.ChatDtos.SendTextRequest;
import com.aiclm.dto.ChatDtos.SessionDetail;
import com.aiclm.dto.ChatDtos.SessionVO;
import com.aiclm.service.ChatService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 会话式合同分析
 *
 * 面向"手头正好有一份合同，想立刻问一句"的场景：不需要先登记合同、提交预审，
 * 直接把 PDF / Word / 文本拖进来，就地跑一遍规则库并给出风险清单。
 *
 * 会话是个人临时空间，按当前登录人严格隔离；分析结果不写入 contract / review_task，
 * 不影响正式业务数据。需要出具正式审查报告时，仍应走合同登记 -> 提交预审的流程。
 */
@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chatService;

    // ---------- 会话 ----------

    /** 当前登录人的会话列表，按最近活跃排序 */
    @PreAuthorize("hasAuthority('chat:read')")
    @GetMapping("/sessions")
    public ApiResponse<List<SessionVO>> sessions() {
        return ApiResponse.ok(chatService.listSessions());
    }

    /** 新建会话：不传标题时使用默认名，首条消息后自动回填 */
    @PreAuthorize("hasAuthority('chat:write')")
    @PostMapping("/sessions")
    public ApiResponse<SessionDetail> createSession(@RequestBody(required = false) CreateSessionRequest body) {
        return ApiResponse.ok(chatService.createSession(body == null ? null : body.title()));
    }

    /** 会话详情：含完整消息流，附件解析状态随消息返回 */
    @PreAuthorize("hasAuthority('chat:read')")
    @GetMapping("/sessions/{sessionId}")
    public ApiResponse<SessionDetail> session(@PathVariable Long sessionId) {
        return ApiResponse.ok(chatService.getSession(sessionId));
    }

    @PreAuthorize("hasAuthority('chat:write')")
    @DeleteMapping("/sessions/{sessionId}")
    public ApiResponse<Void> deleteSession(@PathVariable Long sessionId) {
        chatService.deleteSession(sessionId);
        return ApiResponse.ok(null);
    }

    // ---------- 消息 ----------

    /**
     * 发送纯文本消息：仅作对话留痕，不触发审查
     * 分析由上传接口触发，避免把随口一句话当成合同去跑规则
     */
    @PreAuthorize("hasAuthority('chat:write')")
    @PostMapping("/sessions/{sessionId}/messages")
    public ApiResponse<MessageVO> sendText(@PathVariable Long sessionId,
                                           @RequestBody SendTextRequest body) {
        return ApiResponse.ok(chatService.sendText(sessionId, body == null ? null : body.content()));
    }

    /**
     * 上传合同并分析
     *
     * 支持 PDF、DOCX、DOC、TXT、MD 及常见图片格式。图片与扫描件需要 OCR 服务，
     * 未配置时会明确返回"无法识别文字"而不是给出空结果，避免误以为已审过。
     */
    @PreAuthorize("hasAuthority('chat:write')")
    @PostMapping("/sessions/{sessionId}/attachments")
    public ApiResponse<SessionDetail> upload(@PathVariable Long sessionId,
                                             @RequestPart("file") MultipartFile file) {
        return ApiResponse.ok(chatService.uploadAndAnalyze(sessionId, file));
    }

    /**
     * 一次性上传分析：自动建会话，适合"打开页面直接拖文件"的入口
     * 与 upload 的区别只是省掉建会话这一步，后端逻辑完全一致
     */
    @PreAuthorize("hasAuthority('chat:write')")
    @org.springframework.transaction.annotation.Transactional
    @PostMapping("/analyze")
    public ApiResponse<SessionDetail> analyzeDirectly(@RequestParam(required = false) String title,
                                                      @RequestPart("file") MultipartFile file) {
        SessionDetail created = chatService.createSession(title);
        return ApiResponse.ok(chatService.uploadAndAnalyze(created.session().id(), file));
    }
}
