package com.aiclm.entity;

import com.aiclm.security.ProtectedTextHandler;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 合同版本（contract_version）
 */
@Data
@TableName(value = "contract_version", autoResultMap = true)
public class ContractVersion {

    @TableId(type = IdType.AUTO)
    /** 主键 */
    private Long id;

    /** 合同 */
    private Long contractId;

    /** 版本号 */
    private Integer versionNo;

    /** 正文 */
    @TableField(typeHandler = ProtectedTextHandler.class)
    private String content;

    /** 来源模板 */
    @TableField(updateStrategy = com.baomidou.mybatisplus.annotation.FieldStrategy.ALWAYS)
    private Long templateId;

    /** 是否冻结 */
    private Integer frozen;

    /** 创建人 */
    private Long createdBy;

    /** 创建时间 */
    private LocalDateTime createdAt;

}
