package com.aiclm.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 站内消息（notification）
 */
@Data
@TableName("notification")
public class Notification {

    @TableId(type = IdType.AUTO)
    /** 主键 */
    private Long id;

    /** 接收人 */
    private Long receiverId;

    /** 消息类型 */
    private String type;

    /** 标题 */
    private String title;

    /** 内容 */
    private String content;

    /** 关联对象类型 */
    private String targetType;

    /** 关联对象 */
    private Long targetId;

    /** 阅读时间 */
    private LocalDateTime readAt;

    /** 创建时间 */
    private LocalDateTime createdAt;

}
