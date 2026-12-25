package com.aiclm.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 审批路由规则（approval_route）
 */
@Data
@TableName("approval_route")
public class ApprovalRoute {

    @TableId(type = IdType.AUTO)
    /** 主键 */
    private Long id;

    /** 规则名称 */
    private String name;

    /** 优先级，数值越小越优先 */
    private Integer priority;

    /** 条件 JSON */
    private String conditions;

    /** 节点 JSON */
    private String nodes;

    /** 启用状态 */
    private Integer enabled;

    /** 创建时间 */
    private LocalDateTime createdAt;

}
