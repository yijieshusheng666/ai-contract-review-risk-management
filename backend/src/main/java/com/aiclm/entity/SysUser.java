package com.aiclm.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 账号（sys_user）
 */
@Data
@TableName("sys_user")
public class SysUser {

    @TableId(type = IdType.AUTO)
    /** 主键 */
    private Long id;

    /** 登录名 */
    private String username;

    @JsonIgnore
    /** 登录密码哈希 */
    private String password;

    @JsonIgnore
    /** 敏感操作密码哈希 */
    private String operationPassword;

    /** 姓名 */
    private String realName;

    /** 所属部门 */
    private Long deptId;

    /** 岗位 */
    private String post;

    /** 邮箱 */
    private String email;

    /** ENABLED/DISABLED */
    private String status;

    /** 个人数据范围微调 */
    private String dataScope;

    /** 连续登录失败次数 */
    private Integer failCount;

    /** 锁定截止时间 */
    private LocalDateTime lockUntil;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 更新时间 */
    private LocalDateTime updatedAt;

}
