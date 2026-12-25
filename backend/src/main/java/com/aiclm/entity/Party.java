package com.aiclm.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 相对方（party）
 */
@Data
@TableName("party")
public class Party {

    @TableId(type = IdType.AUTO)
    /** 主键 */
    private Long id;

    /** 名称 */
    private String name;

    /** 统一社会信用代码 */
    private String creditCode;

    /** 联系人 */
    private String contact;

    /** 黑名单标记 */
    private Integer blacklistFlag;

    /** 创建时间 */
    private LocalDateTime createdAt;

}
