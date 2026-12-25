package com.aiclm.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 分析会话（chat_session）
 * 面向临时咨询：用户直接上传合同文档或图片即时分析，不进入正式合同流程
 */
@Data
@TableName("chat_session")
public class ChatSession {

    @TableId(type = IdType.AUTO)
    /** 主键 */
    private Long id;

    /** 会话标题，默认取首条消息摘要 */
    private String title;

    /** 所属用户，会话严格按用户隔离 */
    private Long ownerId;

    /** 消息条数 */
    private Integer messageCount;

    /** 最后一条消息摘要 */
    private String lastMessage;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 更新时间 */
    private LocalDateTime updatedAt;

}
