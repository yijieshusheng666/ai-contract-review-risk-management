package com.aiclm.dto;

import jakarta.validation.constraints.NotBlank;

import java.util.List;
import java.util.Set;

/**
 * 鉴权相关请求与响应
 */
public final class AuthDtos {

    private AuthDtos() {
    }

    public record LoginRequest(@NotBlank String username, @NotBlank String password) {
    }

    public record RefreshRequest(@NotBlank String refreshToken) {
    }

    public record UserInfo(Long id, String username, String realName, Long deptId, String deptName,
                           List<String> roles, Set<String> permissions, String dataScope) {
    }

    public record TokenResponse(String accessToken, String refreshToken, int expiresInSeconds, UserInfo user) {
    }
}
