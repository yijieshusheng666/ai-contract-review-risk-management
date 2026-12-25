package com.aiclm.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 合同附件与凭证（contract_attachment）
 */
@Data
@TableName("contract_attachment")
public class ContractAttachment {

    @TableId(type = IdType.AUTO)
    /** 主键 */
    private Long id;

    /** 合同 */
    private Long contractId;

    /** ATTACHMENT/SIGNED_FILE/EVIDENCE */
    private String category;

    /** 文件名 */
    private String fileName;

    /** 存储路径 */
    private String filePath;

    /** 字节数 */
    private Long fileSize;

    /** 内容类型 */
    private String contentType;

    /** 上传人 */
    private Long uploadedBy;

    /** 上传时间 */
    private LocalDateTime createdAt;

}
