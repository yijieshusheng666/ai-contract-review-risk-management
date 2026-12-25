package com.aiclm.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 会话消息（chat_message）
 */
@Data
@TableName("chat_message")
public class ChatMessage {

    @TableId(type = IdType.AUTO)
    /** 主键 */
    private Long id;

    /** 所属会话 */
    private Long sessionId;

    /** USER/ASSISTANT */
    private String role;

    /** TEXT/ANALYSIS/NOTICE/ERROR */
    private String msgType;

    /** 消息正文，分析结果为 JSON */
    private String content;

    /** 关联附件，仅用户上传消息有值 */
    private Long attachmentId;

    /** 创建时间 */
    private LocalDateTime createdAt;

}
