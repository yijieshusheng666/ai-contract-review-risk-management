package com.aiclm.entity;

import com.aiclm.security.ProtectedTextHandler;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 合同主表（contract）
 */
@Data
@TableName(value = "contract", autoResultMap = true)
public class Contract {

    @TableId(type = IdType.AUTO)
    /** 主键 */
    private Long id;

    /** 合同编号 */
    private String contractNo;

    /** 合同标题 */
    private String title;

    /** 合同类型 */
    private String type;

    /** 合同金额 */
    private BigDecimal amount;

    /** 相对方 */
    private Long partyId;

    /** 状态 */
    private String status;

    /** 当前版本号 */
    private Integer currentVersion;

    /** 经办人 */
    private Long ownerId;

    /** 所属部门 */
    private Long deptId;

    /** 履行起始日 */
    @TableField(updateStrategy = com.baomidou.mybatisplus.annotation.FieldStrategy.ALWAYS)
    private LocalDate startDate;

    /** 签署日期 */
    private LocalDate signDate;

    /** 履行终止日 */
    @TableField(updateStrategy = com.baomidou.mybatisplus.annotation.FieldStrategy.ALWAYS)
    private LocalDate expireDate;

    /** 生效日 */
    private LocalDate effectiveDate;

    /** 最高风险等级 */
    @TableField(updateStrategy = com.baomidou.mybatisplus.annotation.FieldStrategy.ALWAYS)
    private String riskLevel;

    /** 合同要素 JSON */
    @TableField(typeHandler = ProtectedTextHandler.class)
    private String elements;

    /** 履约异常标记 */
    private Integer performanceAbnormal;

    /** 带风险通过说明 */
    @TableField(updateStrategy = com.baomidou.mybatisplus.annotation.FieldStrategy.ALWAYS)
    private String riskAcceptNote;

    /** 风险接受确认人 */
    @TableField(updateStrategy = com.baomidou.mybatisplus.annotation.FieldStrategy.ALWAYS)
    private Long riskAcceptBy;

    /** 风险接受确认时间 */
    @TableField(updateStrategy = com.baomidou.mybatisplus.annotation.FieldStrategy.ALWAYS)
    private LocalDateTime riskAcceptAt;

    /** 印章类型 */
    private String sealType;

    /** 用印份数 */
    private Integer sealCount;

    /** 用印人 */
    private Long sealUserId;

    /** 用印时间 */
    private LocalDateTime sealTime;

    /** 纸质件去向 */
    private String sealPaperLocation;

    /** 归档时间 */
    private LocalDateTime archivedAt;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 更新时间 */
    private LocalDateTime updatedAt;

}
