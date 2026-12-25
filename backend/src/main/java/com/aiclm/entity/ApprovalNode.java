package com.aiclm.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 审批节点（approval_node）
 */
@Data
@TableName("approval_node")
public class ApprovalNode {

    @TableId(type = IdType.AUTO)
    /** 主键 */
    private Long id;

    /** 审批实例 */
    private Long instanceId;

    /** 节点顺序 */
    private Integer seq;

    /** APPROVAL/COUNTERSIGN/ADD_SIGN */
    private String nodeType;

    /** 节点名称 */
    private String nodeName;

    /** 审批角色 */
    private String approverRole;

    /** 审批人 */
    private Long approverId;

    /** SERIAL/PARALLEL */
    private String mode;

    /** PENDING/APPROVED/REJECTED/CANCELLED */
    private String status;

    /** APPROVE/REJECT */
    private String action;

    /** 审批意见 */
    private String comment;

    /** 处理时间 */
    private LocalDateTime actedAt;

    /** 转办来源人 */
    private Long transferFromId;

    /** 委托来源人 */
    private Long delegateFromId;

    /** 委托有效期 */
    private LocalDateTime delegateUntil;

    /** 是否已升级 */
    private Integer escalated;

    /** 创建时间 */
    private LocalDateTime createdAt;

}
