package com.aiclm.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 法律依据来源（legal_source）
 * 收录国家法律法规数据库、最高人民法院、国务院政策文件库、全国合同示范文本库等官方免费资源
 */
@Data
@TableName("legal_source")
public class LegalSource {

    @TableId(type = IdType.AUTO)
    /** 主键 */
    private Long id;

    /** 来源编码 */
    private String code;

    /** 来源名称或文件名称 */
    private String name;

    /** 来源类型：CONSTITUTION/LAW/ADMIN_REGULATION/LOCAL_REGULATION/JUDICIAL_INTERPRETATION/DEPARTMENT_RULE/POLICY_DOC/OFFICIAL_TEMPLATE_LIB */
    private String sourceType;

    /** 制定或发布机关 */
    private String authority;

    /** 文号，如 法释〔2023〕13号 */
    private String docNo;

    /** 版本号或 GF 编号 */
    private String versionNo;

    /** 发布日期 */
    private LocalDate publishDate;

    /** 施行日期 */
    private LocalDate effectiveDate;

    /** 废止日期 */
    private LocalDate abolishDate;

    /** 效力状态：VALID/AMENDED/ABOLISHED/DRAFT */
    private String validity;

    /** 官方来源链接 */
    private String officialUrl;

    /** 公报或解读镜像链接 */
    private String mirrorUrl;

    /** 适用行业，空表示通用 */
    private String industry;

    /** 行业专用文本获取部门 */
    private String obtainDept;

    /** 引用提示 */
    private String caveat;

    /** 备注 */
    private String remark;

    /** 排序号 */
    private Integer sortNo;

    /** 创建时间 */
    private LocalDateTime createdAt;
}
