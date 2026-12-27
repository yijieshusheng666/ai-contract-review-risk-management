package com.aiclm.service;

import com.aiclm.common.AuditService;
import com.aiclm.common.BizException;
import com.aiclm.common.Consts;
import com.aiclm.common.DateUtils;
import com.aiclm.dto.OrgDtos.CandidateVO;
import com.aiclm.dto.OrgDtos.CreateUserRequest;
import com.aiclm.dto.OrgDtos.DeptNode;
import com.aiclm.dto.OrgDtos.RoleVO;
import com.aiclm.dto.OrgDtos.UpdateUserRequest;
import com.aiclm.dto.OrgDtos.UserVO;
import com.aiclm.entity.SysDept;
import com.aiclm.entity.SysRole;
import com.aiclm.entity.SysUser;
import com.aiclm.entity.SysUserRole;
import com.aiclm.mapper.SysDeptMapper;
import com.aiclm.mapper.SysRoleMapper;
import com.aiclm.mapper.SysUserMapper;
import com.aiclm.mapper.SysUserRoleMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 组织与账号：部门树、岗位、账号、角色绑定与数据范围
 */
@Service
@RequiredArgsConstructor
public class OrgService {

    private final SysUserMapper userMapper;
    private final SysDeptMapper deptMapper;
    private final SysRoleMapper roleMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    public List<DeptNode> deptTree() {
        List<SysDept> all = deptMapper.selectList(new QueryWrapper<SysDept>().orderByAsc("sort_no", "id"));
        Map<Long, List<SysDept>> byParent = all.stream()
                .collect(Collectors.groupingBy(d -> d.getParentId() == null ? 0L : d.getParentId()));
        return buildTree(0L, byParent);
    }

    private List<DeptNode> buildTree(Long parentId, Map<Long, List<SysDept>> byParent) {
        return byParent.getOrDefault(parentId, List.of()).stream()
                .map(d -> new DeptNode(d.getId(), d.getName(), d.getParentId(), d.getSortNo(),
                        buildTree(d.getId(), byParent)))
                .toList();
    }

    public List<RoleVO> roles() {
        return roleMapper.selectList(new QueryWrapper<SysRole>().orderByAsc("id")).stream()
                .map(this::toRoleVO)
                .toList();
    }

    public List<UserVO> users() {
        return userMapper.selectList(new QueryWrapper<SysUser>().orderByAsc("id")).stream()
                .map(this::toUserVO)
                .toList();
    }

    @Transactional
    public UserVO createUser(CreateUserRequest request) {
        Long exists = userMapper.selectCount(new QueryWrapper<SysUser>().eq("username", request.username()));
        if (exists != null && exists > 0) {
            throw BizException.conflict("登录名已存在：" + request.username());
        }
        if (deptMapper.selectById(request.deptId()) == null) {
            throw BizException.badRequest("部门不存在：" + request.deptId());
        }
        SysUser user = new SysUser();
        user.setUsername(request.username());
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setOperationPassword(passwordEncoder.encode(request.operationPassword()));
        user.setRealName(request.realName());
        user.setDeptId(request.deptId());
        user.setPost(request.post());
        user.setEmail(request.email());
        user.setStatus("ENABLED");
        user.setDataScope(request.dataScope() == null || request.dataScope().isBlank() ? null : request.dataScope());
        user.setFailCount(0);
        userMapper.insert(user);
        bindRoles(user.getId(), request.roleIds());
        auditService.record(Consts.AUDIT_EDIT, "user", user.getId(), "创建账号：" + user.getUsername());
        return toUserVO(user);
    }

    @Transactional
    public UserVO updateUser(Long id, UpdateUserRequest request) {
        SysUser user = requireUser(id);
        if (request.realName() != null) {
            user.setRealName(request.realName());
        }
        if (request.deptId() != null) {
            user.setDeptId(request.deptId());
        }
        if (request.post() != null) {
            user.setPost(request.post());
        }
        if (request.email() != null) {
            user.setEmail(request.email());
        }
        if (request.status() != null) {
            user.setStatus(request.status());
        }
        // updateById 默认跳过 null，恢复角色范围时必须显式清空个人覆盖。
        if (request.dataScope() != null && request.dataScope().isBlank()) {
            user.setDataScope(null);
            userMapper.update(user, new UpdateWrapper<SysUser>().eq("id", id).set("data_scope", null));
        } else {
            user.setDataScope(request.dataScope());
            userMapper.updateById(user);
        }
        if (request.password() != null && !request.password().isBlank()) {
            userMapper.update(null, new UpdateWrapper<SysUser>().eq("id", id)
                    .set("password", passwordEncoder.encode(request.password())));
        }
        if (request.operationPassword() != null && !request.operationPassword().isBlank()) {
            userMapper.update(null, new UpdateWrapper<SysUser>().eq("id", id)
                    .set("operation_password", passwordEncoder.encode(request.operationPassword())));
        }
        if (request.roleIds() != null) {
            userRoleMapper.delete(new QueryWrapper<SysUserRole>().eq("user_id", id));
            bindRoles(id, request.roleIds());
        }
        auditService.record(Consts.AUDIT_EDIT, "user", id, "修改账号：" + user.getUsername());
        return toUserVO(requireUser(id));
    }

    /** 管理员手工解锁（AC-17） */
    public UserVO unlock(Long id) {
        SysUser user = requireUser(id);
        userMapper.update(null, new UpdateWrapper<SysUser>().eq("id", id)
                .set("fail_count", 0)
                .set("lock_until", null));
        auditService.record(Consts.AUDIT_UNLOCK, "user", id, "管理员解锁账号：" + user.getUsername());
        return toUserVO(requireUser(id));
    }

    public UserVO updateUserDataScope(Long id, String dataScope) {
        SysUser user = requireUser(id);
        userMapper.update(null, new UpdateWrapper<SysUser>().eq("id", id)
                .set("data_scope", dataScope.isBlank() ? null : dataScope));
        auditService.record(Consts.AUDIT_EDIT, "user", id, "调整数据范围：" + (dataScope.isBlank() ? "继承角色" : dataScope));
        return toUserVO(requireUser(id));
    }

    public RoleVO updateRoleDataScope(Long id, String dataScope) {
        SysRole role = roleMapper.selectById(id);
        if (role == null) {
            throw BizException.notFound("角色不存在：" + id);
        }
        role.setDataScope(dataScope);
        roleMapper.updateById(role);
        auditService.record(Consts.AUDIT_EDIT, "role", id, "调整角色数据范围：" + dataScope);
        return toRoleVO(role);
    }

    /** 转办、加签候选人：按角色与部门筛选启用状态的账号 */
    public List<CandidateVO> candidates(String roleCode, Long deptId) {
        return findUsersByRole(roleCode, deptId).stream()
                .map(u -> new CandidateVO(u.getId(), u.getUsername(), u.getRealName(), u.getDeptId(),
                        deptName(u.getDeptId()), roleCodes(u.getId())))
                .toList();
    }

    public boolean roleExists(String roleCode) {
        if (roleCode == null || roleCode.isBlank()) {
            return false;
        }
        Long count = roleMapper.selectCount(new QueryWrapper<SysRole>().eq("code", roleCode));
        return count != null && count > 0;
    }

    public List<SysUser> findUsersByRole(String roleCode, Long deptId) {
        SysRole role = roleMapper.selectOne(new QueryWrapper<SysRole>().eq("code", roleCode));
        if (role == null) {
            return List.of();
        }
        List<SysUserRole> bindings = userRoleMapper.selectList(
                new QueryWrapper<SysUserRole>().eq("role_id", role.getId()));
        List<Long> userIds = bindings.stream().map(SysUserRole::getUserId).toList();
        if (userIds.isEmpty()) {
            return List.of();
        }
        QueryWrapper<SysUser> wrapper = new QueryWrapper<SysUser>()
                .in("id", userIds)
                .eq("status", "ENABLED");
        if (deptId != null) {
            wrapper.eq("dept_id", deptId);
        }
        return userMapper.selectList(wrapper);
    }

    /** 审批超时升级对象：审批人所在部门的上级部门负责人 */
    public List<SysUser> findParentDeptHeads(Long deptId) {
        SysDept dept = deptId == null ? null : deptMapper.selectById(deptId);
        if (dept == null || dept.getParentId() == null) {
            return List.of();
        }
        return findUsersByRole("DEPT_HEAD", dept.getParentId());
    }

    public String userName(Long userId) {
        if (userId == null) {
            return null;
        }
        SysUser user = userMapper.selectById(userId);
        return user == null ? null : user.getRealName();
    }

    public SysUser requireUser(Long id) {
        SysUser user = userMapper.selectById(id);
        if (user == null) {
            throw BizException.notFound("账号不存在：" + id);
        }
        return user;
    }

    private void bindRoles(Long userId, List<Long> roleIds) {
        for (Long roleId : roleIds) {
            if (roleMapper.selectById(roleId) == null) {
                throw BizException.badRequest("角色不存在：" + roleId);
            }
            SysUserRole binding = new SysUserRole();
            binding.setUserId(userId);
            binding.setRoleId(roleId);
            userRoleMapper.insert(binding);
        }
    }

    private RoleVO toRoleVO(SysRole role) {
        return new RoleVO(role.getId(), role.getCode(), role.getName(), role.getDataScope(),
                role.getPermissions(), role.getRemark());
    }

    private UserVO toUserVO(SysUser user) {
        List<Long> roleIds = userRoleMapper.selectList(new QueryWrapper<SysUserRole>().eq("user_id", user.getId()))
                .stream().map(SysUserRole::getRoleId).toList();
        List<String> roleNames = roleIds.isEmpty() ? List.of()
                : roleMapper.selectBatchIds(roleIds).stream().map(SysRole::getName).toList();
        return new UserVO(user.getId(), user.getUsername(), user.getRealName(), user.getDeptId(),
                deptName(user.getDeptId()), user.getPost(), user.getEmail(), user.getStatus(), user.getDataScope(),
                roleIds, roleNames, user.getFailCount(), DateUtils.format(user.getLockUntil()));
    }

    private List<String> roleCodes(Long userId) {
        List<Long> roleIds = userRoleMapper.selectList(new QueryWrapper<SysUserRole>().eq("user_id", userId))
                .stream().map(SysUserRole::getRoleId).toList();
        if (roleIds.isEmpty()) {
            return List.of();
        }
        List<String> codes = new ArrayList<>();
        roleMapper.selectBatchIds(roleIds).forEach(r -> codes.add(r.getCode()));
        return codes;
    }

    private String deptName(Long deptId) {
        if (deptId == null) {
            return null;
        }
        SysDept dept = deptMapper.selectById(deptId);
        return dept == null ? null : dept.getName();
    }
}
