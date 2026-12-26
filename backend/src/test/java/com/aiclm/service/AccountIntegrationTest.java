package com.aiclm.service;

import com.aiclm.common.BizException;
import com.aiclm.dto.AuthDtos.LoginRequest;
import com.aiclm.entity.SysUser;
import com.aiclm.mapper.SysUserMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = "jdbc:mysql://(localhost|127[.]0[.]0[.]1):3306/aiclm_check_[a-f0-9]{8}([?].*)?")
@Transactional
class AccountIntegrationTest {
    @Autowired AuthService auth;
    @Autowired OrgService org;
    @Autowired SysUserMapper users;
    @Autowired PasswordEncoder encoder;

    @Test
    void fiveFailedAttemptsLockOnlyTheTestAccountUntilAdminUnlocksIt() {
        String password = UUID.randomUUID().toString();
        var user = new SysUser();
        user.setUsername("test-" + UUID.randomUUID());
        user.setPassword(encoder.encode(password));
        user.setOperationPassword(encoder.encode(UUID.randomUUID().toString()));
        user.setStatus("ENABLED");
        user.setDeptId(1L);
        user.setRealName("锁定策略测试");
        users.insert(user);
        var start = LocalDateTime.now();
        for (int i = 1; i <= 5; i++) {
            assertThatThrownBy(() -> auth.login(new LoginRequest(user.getUsername(), "invalid-fixture")))
                    .isInstanceOf(BizException.class);
            if (i < 5) assertThat(users.selectById(user.getId()).getFailCount()).isEqualTo(i);
        }
        assertThat(users.selectById(user.getId()).getLockUntil())
                .isBetween(start.plusMinutes(30).minusSeconds(1), LocalDateTime.now().plusMinutes(30).plusSeconds(1));
        var valid = new LoginRequest(user.getUsername(), password);
        assertThatThrownBy(() -> auth.login(valid)).hasMessageContaining("锁定");
        org.unlock(user.getId());
        assertThat(auth.login(valid).user().id()).isEqualTo(user.getId());
    }
}
