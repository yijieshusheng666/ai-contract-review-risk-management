package com.aiclm.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 全国合同示范文本库目录（official_template）
 * 由市场监管总局文本库（htsfwb.samr.gov.cn）收录，含官方风险提示与重点条款标注
 */
@Data
@TableName("official_template")
public class OfficialTemplate {

    @TableId(type = IdType.AUTO)
    /** 主键 */
    private Long id;

    /** 所属来源 */
    private Long sourceId;

    /** 示范文本名称 */
    private String name;

    /** 分类：SALES/LEASE/CONSTRUCTION/SERVICE/COMMISSION/CUSTODY/PURCHASE/OTHER */
    private String category;

    /** GF 编号 */
    private String gfNo;

    /** 制定机关 */
    private String authority;

    /** 发布日期 */
    private LocalDate publishDate;

    /** 施行日期 */
    private LocalDate effectiveDate;

    /** 版本号 */
    private String versionNo;

    /** 效力状态：VALID/ABOLISHED/DRAFT */
    private String validity;

    /** 文本页或下载链接 */
    private String docUrl;

    /** 官方风险提示原文摘录 */
    private String riskNotice;

    /** 重点条款标注，JSON 数组 */
    private String keyClauses;

    /** 条款对等性提示 */
    private String equalityNote;

    /** 签章规范提示 */
    private String sealNote;

    /** 1 表示行业专用，需到对应部委获取 */
    private Integer industryOnly;

    /** 行业专用文本获取部门 */
    private String obtainDept;

    /** 备注 */
    private String remark;

    /** 排序号 */
    private Integer sortNo;

    /** 创建时间 */
    private LocalDateTime createdAt;
}
