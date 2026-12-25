package com.aiclm.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 预警记录（alert_record）
 */
@Data
@TableName("alert_record")
public class AlertRecord {

    @TableId(type = IdType.AUTO)
    /** 主键 */
    private Long id;

    /** 履约节点 */
    private Long nodeId;

    /** 预警级别 */
    private Integer level;

    /** INNER/EMAIL/SMS */
    private String channel;

    /** 接收人 */
    private Long receiverId;

    /** 是否抄送 */
    private Integer cc;

    /** 内容 */
    private String content;

    /** PENDING/SENT/FAILED */
    private String status;

    /** 重试次数 */
    private Integer retryCount;

    /** 发送时间 */
    private LocalDateTime sentAt;

    /** 阅读时间 */
    private LocalDateTime readAt;

    /** 创建时间 */
    private LocalDateTime createdAt;

}
