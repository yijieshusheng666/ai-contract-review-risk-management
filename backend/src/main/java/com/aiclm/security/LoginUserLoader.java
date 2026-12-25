package com.aiclm.security;

import com.aiclm.common.Consts;
import com.aiclm.entity.SysRole;
import com.aiclm.entity.SysUser;
import com.aiclm.entity.SysUserRole;
import com.aiclm.mapper.SysRoleMapper;
import com.aiclm.mapper.SysUserMapper;
import com.aiclm.mapper.SysUserRoleMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 按用户标识加载角色、权限与数据范围（权限取并集，数据范围取最宽）
 */
@Component
@RequiredArgsConstructor
public class LoginUserLoader {

    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysRoleMapper roleMapper;

    public LoginUser load(Long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null || !"ENABLED".equals(user.getStatus())) {
            return null;
        }
        if (user.getLockUntil() != null && user.getLockUntil().isAfter(LocalDateTime.now())) {
            return null;
        }
        List<SysUserRole> bindings = userRoleMapper.selectList(
                new QueryWrapper<SysUserRole>().eq("user_id", userId));
        List<Long> roleIds = bindings.stream().map(SysUserRole::getRoleId).toList();
        List<SysRole> roles = roleIds.isEmpty() ? List.of() : roleMapper.selectBatchIds(roleIds);

        List<String> roleCodes = new ArrayList<>();
        Set<String> permissions = new LinkedHashSet<>();
        String widest = Consts.SCOPE_SELF;
        for (SysRole role : roles) {
            roleCodes.add(role.getCode());
            if (role.getPermissions() != null) {
                Arrays.stream(role.getPermissions().split(","))
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .forEach(permissions::add);
            }
            widest = wider(widest, role.getDataScope());
        }
        String dataScope = user.getDataScope() != null && !user.getDataScope().isBlank()
                ? user.getDataScope() : widest;

        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(user.getId());
        loginUser.setUsername(user.getUsername());
        loginUser.setRealName(user.getRealName());
        loginUser.setDeptId(user.getDeptId());
        loginUser.setRoles(roleCodes);
        loginUser.setPermissions(permissions);
        loginUser.setDataScope(dataScope);
        return loginUser;
    }

    private String wider(String current, String candidate) {
        if (candidate == null) {
            return current;
        }
        return rank(candidate) > rank(current) ? candidate : current;
    }

    private int rank(String scope) {
        return switch (scope) {
            case Consts.SCOPE_ALL -> 3;
            case Consts.SCOPE_DEPT -> 2;
            default -> 1;
        };
    }
}
