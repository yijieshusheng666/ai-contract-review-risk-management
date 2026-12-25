package com.aiclm.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 角色模板（sys_role）
 */
@Data
@TableName("sys_role")
public class SysRole {

    @TableId(type = IdType.AUTO)
    /** 主键 */
    private Long id;

    /** 角色编码 */
    private String code;

    /** 角色名称 */
    private String name;

    /** 数据范围 SELF/DEPT/ALL */
    private String dataScope;

    /** 权限码，逗号分隔 */
    private String permissions;

    /** 说明 */
    private String remark;

    /** 创建时间 */
    private LocalDateTime createdAt;

}
