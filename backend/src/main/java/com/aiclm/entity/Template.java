package com.aiclm.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 合同模板（template）
 */
@Data
@TableName("template")
public class Template {

    @TableId(type = IdType.AUTO)
    /** 主键 */
    private Long id;

    /** 模板名称 */
    private String name;

    /** 分类 */
    private String category;

    /** 版本号 */
    private Integer version;

    /** 正文，含占位符 */
    private String content;

    /** 占位符清单 JSON 数组 */
    private String placeholders;

    /** 适用范围 */
    private String applicableScope;

    /** ENABLED/DISABLED */
    private String status;

    /** 创建人 */
    private Long createdBy;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 关联的官方示范文本（official_template.id），为空表示非示范文本衍生模板 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long officialTemplateId;

    /** 示范文本全称，含 GF 编号，便于在模板列表直接显示出处 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String officialName;

    /** 示范文本 GF 编号 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String gfNo;

    /** 示范文本官方下载链接 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String officialUrl;

    /** 是否作为示范文本比对基准（1 是，0 否） */
    private Integer baselineFlag;

}
