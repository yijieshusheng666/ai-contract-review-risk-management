package com.aiclm.service;

import com.aiclm.common.DateUtils;
import com.aiclm.entity.AuditLog;
import com.aiclm.mapper.AuditLogMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 审计日志查询（管理员）
 */
@Service
@RequiredArgsConstructor
public class AuditQueryService {

    private final AuditLogMapper auditLogMapper;

    public Page<AuditLog> query(int page, int size, Long userId, String action, String targetType,
                                String from, String to) {
        QueryWrapper<AuditLog> wrapper = new QueryWrapper<>();
        if (userId != null) {
            wrapper.eq("user_id", userId);
        }
        if (action != null && !action.isBlank()) {
            wrapper.eq("action", action);
        }
        if (targetType != null && !targetType.isBlank()) {
            wrapper.eq("target_type", targetType);
        }
        if (from != null && !from.isBlank()) {
            wrapper.ge("created_at", DateUtils.parseDate(from, "from"));
        }
        if (to != null && !to.isBlank()) {
            wrapper.le("created_at", DateUtils.parseDate(to, "to").plusDays(1));
        }
        wrapper.orderByDesc("id");
        return auditLogMapper.selectPage(new Page<>(page, size), wrapper);
    }
}
