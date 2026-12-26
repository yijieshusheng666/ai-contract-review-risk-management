package com.aiclm.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 审查任务（review_task）
 */
@Data
@TableName("review_task")
public class ReviewTask {

    @TableId(type = IdType.AUTO)
    /** 主键 */
    private Long id;

    /** 合同 */
    private Long contractId;

    /** 合同版本 */
    private Long versionId;

    /** 触发人：模型配置按用户隔离，异步审查据此取该用户的模型 */
    private Long ownerId;

    /** PENDING/RUNNING/SUCCESS/FAILED/MANUAL */
    private String status;

    /** 重试次数 */
    private Integer retryCount;

    /** 语义分析是否可用 */
    private Integer semanticAvailable;

    /** 模型名称 */
    @com.baomidou.mybatisplus.annotation.TableField(updateStrategy = com.baomidou.mybatisplus.annotation.FieldStrategy.ALWAYS)
    private String modelName;

    /** 失败原因 */
    @com.baomidou.mybatisplus.annotation.TableField(updateStrategy = com.baomidou.mybatisplus.annotation.FieldStrategy.ALWAYS)
    private String errorMsg;

    /** 开始时间 */
    private LocalDateTime startedAt;

    /** 结束时间 */
    @com.baomidou.mybatisplus.annotation.TableField(updateStrategy = com.baomidou.mybatisplus.annotation.FieldStrategy.ALWAYS)
    private LocalDateTime finishedAt;

    /** 创建时间 */
    private LocalDateTime createdAt;

}
