package com.aiclm.service;

import com.aiclm.common.AuditService;
import com.aiclm.common.BizException;
import com.aiclm.common.Consts;
import com.aiclm.dto.AuthDtos.LoginRequest;
import com.aiclm.dto.AuthDtos.RefreshRequest;
import com.aiclm.dto.AuthDtos.TokenResponse;
import com.aiclm.dto.AuthDtos.UserInfo;
import com.aiclm.entity.SysDept;
import com.aiclm.entity.SysUser;
import com.aiclm.mapper.SysDeptMapper;
import com.aiclm.mapper.SysUserMapper;
import com.aiclm.security.JwtService;
import com.aiclm.security.LoginUser;
import com.aiclm.security.LoginUserLoader;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDateTime;

/**
 * 鉴权：登录、令牌刷新、密码策略（连续失败锁定）
 */
@Service
@RequiredArgsConstructor
public class AuthService {

    private final SysUserMapper userMapper;
    private final SysDeptMapper deptMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final LoginUserLoader loginUserLoader;
    private final ConfigService configService;
    private final AuditService auditService;

    @org.springframework.transaction.annotation.Transactional(noRollbackFor = BizException.class)
    public TokenResponse login(LoginRequest request) {
        SysUser user = userMapper.selectOne(new QueryWrapper<SysUser>().eq("username", request.username()).last("FOR UPDATE"));
        if (user == null && request.username().contains("@")) {
            var matches = userMapper.selectList(new QueryWrapper<SysUser>()
                    .eq("email", request.username()).last("LIMIT 2 FOR UPDATE"));
            if (matches.size() == 1) user = matches.get(0);
        }
        if (user == null) {
            auditService.recordAs(null, Consts.AUDIT_LOGIN_FAIL, "user", null, "账号不存在：" + request.username());
            throw BizException.unauthorized("用户名或密码错误");
        }
        LocalDateTime now = LocalDateTime.now();
        if (user.getLockUntil() != null && user.getLockUntil().isAfter(now)) {
            auditService.recordAs(user.getId(), Consts.AUDIT_LOGIN_LOCKED, "user", user.getId(), "账号处于锁定状态");
            throw BizException.unauthorized("账号已锁定，请联系管理员解锁");
        }
        if (!"ENABLED".equals(user.getStatus())) {
            throw BizException.unauthorized("账号已停用");
        }
        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            handleLoginFailure(user, now);
            throw BizException.unauthorized("用户名或密码错误");
        }
        userMapper.update(null, new UpdateWrapper<SysUser>()
                .eq("id", user.getId())
                .set("fail_count", 0)
                .set("lock_until", null));
        LoginUser loginUser = loginUserLoader.load(user.getId());
        auditService.recordAs(user.getId(), Consts.AUDIT_LOGIN_SUCCESS, "user", user.getId(), "登录成功");
        return issue(loginUser);
    }

    public TokenResponse refresh(RefreshRequest request) {
        Claims claims;
        try {
            claims = jwtService.parse(request.refreshToken());
        } catch (Exception e) {
            throw BizException.unauthorized("刷新令牌无效或已过期");
        }
        if (!"refresh".equals(claims.get("type", String.class))) {
            throw BizException.unauthorized("令牌类型错误");
        }
        long lastActive = claims.get("lastActive", Long.class);
        long idleSeconds = configService.getInt("session.idle_minutes", 30) * 60L;
        if (Instant.now().getEpochSecond() - lastActive > idleSeconds) {
            throw BizException.unauthorized("会话空闲超时，请重新登录");
        }
        LoginUser loginUser = loginUserLoader.load(Long.parseLong(claims.getSubject()));
        if (loginUser == null) {
            throw BizException.unauthorized("账号不可用，请重新登录");
        }
        return issue(loginUser);
    }

    public UserInfo currentUserInfo() {
        LoginUser loginUser = com.aiclm.common.UserContextHolder.require();
        return toUserInfo(loginUser);
    }

    private void handleLoginFailure(SysUser user, LocalDateTime now) {
        int fails = (user.getFailCount() == null ? 0 : user.getFailCount()) + 1;
        int maxFail = configService.getInt("login.max_fail", 5);
        UpdateWrapper<SysUser> update = new UpdateWrapper<SysUser>().eq("id", user.getId());
        if (fails >= maxFail) {
            int lockMinutes = configService.getInt("login.lock_minutes", 30);
            update.set("fail_count", 0).set("lock_until", now.plusMinutes(lockMinutes));
            userMapper.update(null, update);
            auditService.recordAs(user.getId(), Consts.AUDIT_LOGIN_LOCKED, "user", user.getId(),
                    "连续登录失败达到 " + maxFail + " 次，锁定 " + lockMinutes + " 分钟");
            throw BizException.unauthorized("连续登录失败已达上限，账号已锁定 " + lockMinutes + " 分钟");
        }
        update.set("fail_count", fails);
        userMapper.update(null, update);
        auditService.recordAs(user.getId(), Consts.AUDIT_LOGIN_FAIL, "user", user.getId(),
                "密码错误，连续失败次数：" + fails);
    }

    private TokenResponse issue(LoginUser loginUser) {
        String accessToken = jwtService.createAccessToken(loginUser.getUserId(), loginUser.getUsername(),
                loginUser.getRoles());
        String refreshToken = jwtService.createRefreshToken(loginUser.getUserId(), loginUser.getUsername());
        int expiresIn = configService.getInt("session.idle_minutes", 30) * 60;
        return new TokenResponse(accessToken, refreshToken, expiresIn, toUserInfo(loginUser));
    }

    private UserInfo toUserInfo(LoginUser loginUser) {
        SysDept dept = deptMapper.selectById(loginUser.getDeptId());
        return new UserInfo(loginUser.getUserId(), loginUser.getUsername(), loginUser.getRealName(),
                loginUser.getDeptId(), dept == null ? null : dept.getName(), loginUser.getRoles(),
                loginUser.getPermissions(), loginUser.getDataScope());
    }
}
