package com.aiclm.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 账号与角色绑定（sys_user_role）
 */
@Data
@TableName("sys_user_role")
public class SysUserRole {

    @TableId(type = IdType.AUTO)
    /** 主键 */
    private Long id;

    /** 账号 */
    private Long userId;

    /** 角色 */
    private Long roleId;

}
