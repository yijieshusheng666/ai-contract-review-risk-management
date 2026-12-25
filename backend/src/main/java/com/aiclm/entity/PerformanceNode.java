package com.aiclm.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 履约节点（performance_node）
 */
@Data
@TableName("performance_node")
public class PerformanceNode {

    @TableId(type = IdType.AUTO)
    /** 主键 */
    private Long id;

    /** 合同 */
    private Long contractId;

    /** PAYMENT/DELIVERY/ACCEPTANCE/EXPIRY */
    private String nodeType;

    /** 节点名称 */
    private String nodeName;

    /** 到期日 */
    private LocalDate dueDate;

    /** 金额 */
    private BigDecimal amount;

    /** 比例 */
    private BigDecimal ratio;

    /** 责任人 */
    private Long ownerId;

    /** PENDING/FINISHED/CANCELLED */
    private String status;

    /** 提醒策略 JSON */
    private String remindPolicy;

    /** 完成情况 */
    private String finishNote;

    /** 凭证附件 ID */
    private String evidence;

    /** 完成时间 */
    private LocalDateTime finishedAt;

    /** 创建时间 */
    private LocalDateTime createdAt;

}
