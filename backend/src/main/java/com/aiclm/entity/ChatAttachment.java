package com.aiclm.entity;

import com.aiclm.security.ProtectedTextHandler;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 会话附件与文本抽取结果（chat_attachment）
 * extractStatus 如实反映抽取结果，失败时 extractNote 说明原因
 */
@Data
@TableName(value = "chat_attachment", autoResultMap = true)
public class ChatAttachment {

    @TableId(type = IdType.AUTO)
    /** 主键 */
    private Long id;

    /** 所属会话 */
    private Long sessionId;

    /** 原始文件名 */
    private String fileName;

    /** 磁盘路径 */
    private String filePath;

    /** 文件字节数 */
    private Long fileSize;

    /** 浏览器上报的 MIME 类型 */
    private String contentType;

    /** 小写扩展名，解析器据此路由 */
    private String fileExt;

    /** PENDING/SUCCESS/FAILED/UNSUPPORTED */
    private String extractStatus;

    /** 抽取出的合同正文 */
    @TableField(typeHandler = ProtectedTextHandler.class)
    private String extractText;

    /** 抽取说明或失败原因 */
    private String extractNote;

    /** 正文字符数 */
    private Integer charCount;

    /** 上传人 */
    private Long uploadedBy;

    /** 创建时间 */
    private LocalDateTime createdAt;

}
