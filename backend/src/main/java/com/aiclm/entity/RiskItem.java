package com.aiclm.entity;

import com.aiclm.security.ProtectedTextHandler;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 风险项（risk_item）
 */
@Data
@TableName(value = "risk_item", autoResultMap = true)
public class RiskItem {

    @TableId(type = IdType.AUTO)
    /** 主键 */
    private Long id;

    /** 审查任务 */
    private Long reviewTaskId;

    /** 条款位置 */
    private String clauseNo;

    /** 原文摘录 */
    @TableField(typeHandler = ProtectedTextHandler.class)
    private String clauseText;

    /** 命中规则 */
    private Long ruleId;

    /** 风险等级 */
    private String riskLevel;

    /** 判断依据 */
    private String riskDesc;

    /** 修改建议 */
    private String suggestion;

    /** ACCEPTED/MODIFIED/REJECTED */
    private String reviewResult;

    /** 修改后的条款文本 */
    @TableField(updateStrategy = com.baomidou.mybatisplus.annotation.FieldStrategy.ALWAYS,
            typeHandler = ProtectedTextHandler.class)
    private String modifiedText;

    /** 复核人 */
    private Long reviewerId;

    /** 驳回理由 */
    @TableField(updateStrategy = com.baomidou.mybatisplus.annotation.FieldStrategy.ALWAYS)
    private String rejectReason;

    /** 复核时间 */
    private LocalDateTime reviewedAt;

    /** 命中规则时的法律依据快照，规则后续修改不影响历史审查结论的解释 */
    private String legalBasis;

    /** 依据来源链接快照 */
    private String basisUrl;

}
