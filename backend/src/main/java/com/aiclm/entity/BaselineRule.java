package com.aiclm.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 示范文本比对基准规则（baseline_rule）
 * 将官方风险提示、签章规范、条款对等性要求与重点条款标注转化为可执行的比对规则
 */
@Data
@TableName("baseline_rule")
public class BaselineRule {

    @TableId(type = IdType.AUTO)
    /** 主键 */
    private Long id;

    /** 关联的示范文本条目，为空表示通用基准 */
    private Long templateId;

    /** 规则类型：REQUIRED/EQUALITY/SEAL/HIGHLIGHT */
    private String ruleType;

    /** 规则名称 */
    private String ruleName;

    /** 适用条款类型 */
    private String clauseType;

    /** 触发条件表达式 */
    private String triggerExpr;

    /** 风险等级 */
    private String riskLevel;

    /** 偏离说明 */
    private String riskDesc;

    /** 建议表述 */
    private String suggestion;

    /** 法律依据 */
    private String legalBasis;

    /** 依据来源链接 */
    private String sourceUrl;

    /** 启用状态 */
    private Integer enabled;

    /** 排序号 */
    private Integer sortNo;

    /** 创建时间 */
    private LocalDateTime createdAt;
}
