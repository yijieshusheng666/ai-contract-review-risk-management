package com.aiclm.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 条款风险规则（clause_rule）
 */
@Data
@TableName("clause_rule")
public class ClauseRule {

    @TableId(type = IdType.AUTO)
    /** 主键 */
    private Long id;

    /** 规则名称 */
    private String ruleName;

    /** 适用条款类型 */
    private String clauseType;

    /** 触发条件表达式 */
    private String triggerExpr;

    /** 风险等级 */
    private String riskLevel;

    /** 风险说明（判断依据） */
    private String riskDesc;

    /** 建议表述 */
    private String suggestion;

    /** RULE/SEMANTIC */
    private String matchMode;

    /** 启用状态 */
    private Integer enabled;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 法律依据，如「《民法典》第五百八十五条第二款；法释〔2023〕13号第六十五条」 */
    private String legalBasis;

    /** 依据主题，对应 LegalConsts 的 TOPIC_* 取值 */
    private String basisTopic;

    /** 依据来源链接，指向国家法律法规数据库或最高人民法院官网原文 */
    private String sourceUrl;

}
