package com.aiclm.controller;

import com.aiclm.common.ApiResponse;
import com.aiclm.dto.OrgDtos.CandidateVO;
import com.aiclm.dto.OrgDtos.CreateUserRequest;
import com.aiclm.dto.OrgDtos.DataScopeRequest;
import com.aiclm.dto.OrgDtos.DeptNode;
import com.aiclm.dto.OrgDtos.RoleVO;
import com.aiclm.dto.OrgDtos.UpdateUserRequest;
import com.aiclm.dto.OrgDtos.UserDataScopeRequest;
import com.aiclm.dto.OrgDtos.UserVO;
import com.aiclm.service.OrgService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 组织与账号：部门树、账号、角色绑定与数据范围
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class OrgController {

    private final OrgService orgService;

    @GetMapping("/depts")
    public ApiResponse<List<DeptNode>> depts() {
        return ApiResponse.ok(orgService.deptTree());
    }

    @PreAuthorize("hasAuthority('org:write')")
    @GetMapping("/roles")
    public ApiResponse<List<RoleVO>> roles() {
        return ApiResponse.ok(orgService.roles());
    }

    @PreAuthorize("hasAuthority('org:write')")
    @PutMapping("/roles/{id}/data-scope")
    public ApiResponse<RoleVO> updateRoleDataScope(@PathVariable Long id,
                                                   @Valid @RequestBody DataScopeRequest request) {
        return ApiResponse.ok(orgService.updateRoleDataScope(id, request.dataScope()));
    }

    @PreAuthorize("hasAuthority('org:write')")
    @GetMapping("/users")
    public ApiResponse<List<UserVO>> users() {
        return ApiResponse.ok(orgService.users());
    }

    @PreAuthorize("hasAuthority('org:write')")
    @PostMapping("/users")
    public ApiResponse<UserVO> createUser(@Valid @RequestBody CreateUserRequest request) {
        return ApiResponse.ok(orgService.createUser(request));
    }

    @PreAuthorize("hasAuthority('org:write')")
    @PutMapping("/users/{id}")
    public ApiResponse<UserVO> updateUser(@PathVariable Long id, @Valid @RequestBody UpdateUserRequest request) {
        return ApiResponse.ok(orgService.updateUser(id, request));
    }

    @PreAuthorize("hasAuthority('org:write')")
    @PutMapping("/users/{id}/unlock")
    public ApiResponse<UserVO> unlock(@PathVariable Long id) {
        return ApiResponse.ok(orgService.unlock(id));
    }

    @PreAuthorize("hasAuthority('org:write')")
    @PutMapping("/users/{id}/data-scope")
    public ApiResponse<UserVO> updateUserDataScope(@PathVariable Long id,
                                                   @Valid @RequestBody UserDataScopeRequest request) {
        return ApiResponse.ok(orgService.updateUserDataScope(id, request.dataScope()));
    }

    /** 转办与加签候选人：按角色与部门筛选 */
    @PreAuthorize("hasAuthority('approval:write')")
    @GetMapping("/users/candidates")
    public ApiResponse<List<CandidateVO>> candidates(@RequestParam String roleCode,
                                                     @RequestParam(required = false) Long deptId) {
        return ApiResponse.ok(orgService.candidates(roleCode, deptId));
    }
}
