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
 * 合同变更与补充协议（contract_change）
 */
@Data
@TableName(value = "contract_change", autoResultMap = true)
public class ContractChange {

    @TableId(type = IdType.AUTO)
    /** 主键 */
    private Long id;

    /** 合同 */
    private Long contractId;

    /** 变更类型 */
    private String changeType;

    /** 标题 */
    private String title;

    /** 内容 */
    @TableField(typeHandler = ProtectedTextHandler.class)
    private String content;

    /** 变更前金额 */
    private BigDecimal amountBefore;

    /** 变更后金额 */
    private BigDecimal amountAfter;

    /** 变更前终止日 */
    private LocalDate expireBefore;

    /** 变更后终止日 */
    private LocalDate expireAfter;

    /** 登记人 */
    private Long createdBy;

    /** 登记时间 */
    private LocalDateTime createdAt;

}
