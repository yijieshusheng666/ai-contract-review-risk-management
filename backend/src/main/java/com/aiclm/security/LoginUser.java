package com.aiclm.security;

import lombok.Data;

import java.util.List;
import java.util.Set;

/**
 * 登录用户上下文：用户标识、角色、权限码与数据范围
 */
@Data
public class LoginUser {

    private Long userId;
    private String username;
    private String realName;
    private Long deptId;
    private List<String> roles;
    private Set<String> permissions;
    private String dataScope;

    public boolean hasPerm(String perm) {
        return permissions != null && permissions.contains(perm);
    }

    public boolean hasRole(String role) {
        return roles != null && roles.contains(role);
    }
}
