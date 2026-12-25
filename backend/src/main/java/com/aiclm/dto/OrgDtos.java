package com.aiclm.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * 组织与账号相关请求与响应
 */
public final class OrgDtos {

    private OrgDtos() {
    }

    public record DeptNode(Long id, String name, Long parentId, Integer sortNo, List<DeptNode> children) {
    }

    public record RoleVO(Long id, String code, String name, String dataScope, String permissions, String remark) {
    }

    public record UserVO(Long id, String username, String realName, Long deptId, String deptName, String post,
                         String email, String status, String dataScope, List<Long> roleIds, List<String> roleNames,
                         Integer failCount, String lockUntil) {
    }

    public record CreateUserRequest(@NotBlank String username, @NotBlank String password,
                                    @NotBlank String operationPassword, @NotBlank String realName,
                                    @NotNull Long deptId, String post, String email,
                                    @NotEmpty List<Long> roleIds, String dataScope) {
    }

    public record UpdateUserRequest(String realName, Long deptId, String post, String email, String status,
                                    List<Long> roleIds, String dataScope, String password,
                                    String operationPassword) {
    }

    public record DataScopeRequest(@NotBlank String dataScope) {
    }

    public record CandidateVO(Long id, String username, String realName, Long deptId, String deptName,
                              List<String> roles) {
    }
}
