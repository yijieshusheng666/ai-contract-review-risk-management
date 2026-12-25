package com.aiclm.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 规则负样本池（rule_negative_sample）
 */
@Data
@TableName("rule_negative_sample")
public class RuleNegativeSample {

    @TableId(type = IdType.AUTO)
    /** 主键 */
    private Long id;

    /** 规则 */
    private Long ruleId;

    /** 风险项 */
    private Long riskItemId;

    /** 条款原文 */
    private String clauseText;

    /** 驳回理由 */
    private String rejectReason;

    /** 修改后的条款文本 */
    private String modifiedText;

    /** 创建人 */
    private Long createdBy;

    /** 创建时间 */
    private LocalDateTime createdAt;

}
