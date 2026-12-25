package com.aiclm.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 法律条文与司法解释条文（legal_provision）
 */
@Data
@TableName("legal_provision")
public class LegalProvision {

    @TableId(type = IdType.AUTO)
    /** 主键 */
    private Long id;

    /** 所属来源 */
    private Long sourceId;

    /** 条文序号，如 第四百七十条 */
    private String articleNo;

    /** 条文主旨 */
    private String title;

    /** 条文原文摘录 */
    private String content;

    /** 依据主题：CONTRACT_INTERPRETATION/FORM_CLAUSE/LIQUIDATED_DAMAGES/VALIDITY/PARITY/SIGNATURE/PERFORMANCE/FORCE_MAJEURE */
    private String topic;

    /** 检索关键词，逗号分隔 */
    private String keywords;

    /** 审查要点（业务口径） */
    private String businessNote;

    /** 排序号 */
    private Integer sortNo;

    /** 创建时间 */
    private LocalDateTime createdAt;
}
