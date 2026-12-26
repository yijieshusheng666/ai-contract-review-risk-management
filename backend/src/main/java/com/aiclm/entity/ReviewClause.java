package com.aiclm.entity;

import com.aiclm.security.ProtectedTextHandler;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 条款切分结果（review_clause）
 */
@Data
@TableName(value = "review_clause", autoResultMap = true)
public class ReviewClause {

    @TableId(type = IdType.AUTO)
    /** 主键 */
    private Long id;

    /** 审查任务 */
    private Long reviewTaskId;

    /** 序号 */
    private Integer seq;

    /** 条款编号 */
    private String clauseNo;

    /** 条款原文 */
    @TableField(typeHandler = ProtectedTextHandler.class)
    private String clauseText;

    /** 起始位置 */
    private Integer startOffset;

    /** 结束位置 */
    private Integer endOffset;

    /** 条款类型 */
    private String clauseType;

    /** DONE/FAILED/SKIPPED */
    private String semanticStatus;

}
