package com.aiclm.entity;

import com.aiclm.security.ProtectedTextHandler;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 条款要素字典（review_element）
 */
@Data
@TableName(value = "review_element", autoResultMap = true)
public class ReviewElement {

    @TableId(type = IdType.AUTO)
    /** 主键 */
    private Long id;

    /** 审查任务 */
    private Long reviewTaskId;

    /** 条款编号 */
    private String clauseNo;

    /** 要素类型 */
    private String elementType;

    /** 要素值 */
    @TableField(typeHandler = ProtectedTextHandler.class)
    private String elementValue;

    /** RULE/MODEL */
    private String source;

}
