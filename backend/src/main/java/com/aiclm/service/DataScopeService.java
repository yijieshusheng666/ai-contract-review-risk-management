package com.aiclm.service;

import com.aiclm.common.AuditService;
import com.aiclm.common.BizException;
import com.aiclm.common.Consts;
import com.aiclm.common.UserContextHolder;
import com.aiclm.entity.Contract;
import com.aiclm.security.LoginUser;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Objects;

/**
 * 数据范围校验：本人、本部门、全公司三级，防止越权访问他人合同
 */
@Service
@RequiredArgsConstructor
public class DataScopeService {

    private final AuditService auditService;

    public boolean canAccess(LoginUser user, Contract contract) {
        return switch (user.getDataScope()) {
            case Consts.SCOPE_ALL -> true;
            case Consts.SCOPE_DEPT -> Objects.equals(user.getDeptId(), contract.getDeptId());
            default -> Objects.equals(user.getUserId(), contract.getOwnerId());
        };
    }

    /** 越权访问时记录审计日志并返回无权限（AC-11） */
    public void assertContractAccess(Contract contract) {
        LoginUser user = UserContextHolder.require();
        if (!canAccess(user, contract)) {
            auditService.record(Consts.AUDIT_ACCESS_DENIED, "contract", contract.getId(),
                    "数据范围越权访问合同：" + contract.getContractNo());
            throw BizException.forbidden("无权限访问该合同");
        }
    }

    public void applyScope(QueryWrapper<Contract> wrapper) {
        LoginUser user = UserContextHolder.require();
        switch (user.getDataScope()) {
            case Consts.SCOPE_ALL -> {
                // 全公司范围无需附加条件
            }
            case Consts.SCOPE_DEPT -> wrapper.eq("dept_id", user.getDeptId());
            default -> wrapper.eq("owner_id", user.getUserId());
        }
    }
}
