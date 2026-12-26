package com.aiclm.entity;

import com.aiclm.security.ProtectedTextHandler;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 与官方示范文本的比对结果（baseline_diff）
 */
@Data
@TableName(value = "baseline_diff", autoResultMap = true)
public class BaselineDiff {

    @TableId(type = IdType.AUTO)
    /** 主键 */
    private Long id;

    /** 合同 */
    private Long contractId;

    /** 合同版本 */
    private Long versionId;

    /** 比对基准：示范文本条目 */
    private Long officialTemplateId;

    /** 基准名称 */
    private String baselineName;

    /** GF 编号 */
    private String gfNo;

    /** 基准链接 */
    private String baselineUrl;

    /** 命中基准规则 */
    private Long ruleId;

    /** 规则类型 */
    private String ruleType;

    /** 条款编号 */
    private String clauseNo;

    /** 条款原文 */
    @TableField(typeHandler = ProtectedTextHandler.class)
    private String clauseText;

    /** 差异类型：MISSING/DEVIATED/UNEQUAL/UNMARKED */
    private String diffType;

    /** 风险等级 */
    private String riskLevel;

    /** 差异说明 */
    private String diffDesc;

    /** 建议表述 */
    private String suggestion;

    /** 法律依据 */
    private String legalBasis;

    /** 来源链接 */
    private String sourceUrl;

    /** 创建时间 */
    private LocalDateTime createdAt;
}
