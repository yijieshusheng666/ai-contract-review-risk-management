package com.aiclm.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 操作审计（audit_log）
 */
@Data
@TableName("audit_log")
public class AuditLog {

    @TableId(type = IdType.AUTO)
    /** 主键 */
    private Long id;

    /** 操作人 */
    private Long userId;

    /** 操作类型 */
    private String action;

    /** 对象类型 */
    private String targetType;

    /** 对象 */
    private Long targetId;

    /** 详情 */
    private String detail;

    /** 来源 IP */
    private String ip;

    /** 操作时间 */
    private LocalDateTime createdAt;

}
