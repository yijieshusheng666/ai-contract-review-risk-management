package com.aiclm.common;

import com.aiclm.entity.AuditLog;
import com.aiclm.mapper.AuditLogMapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 操作审计：记录登录、查看、修改、导出、越权访问等敏感操作
 */
@Service
@RequiredArgsConstructor
public class AuditService {

    private final AuditLogMapper auditLogMapper;

    @org.springframework.transaction.annotation.Transactional(
            propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW)
    public void denied(String targetType, Long targetId, String detail) {
        record(Consts.AUDIT_ACCESS_DENIED, targetType, targetId, detail);
    }

    public void record(String action, String targetType, Long targetId, String detail) {
        Long userId = UserContextHolder.currentUserId();
        recordAs(userId, action, targetType, targetId, detail);
    }

    public void recordAs(Long userId, String action, String targetType, Long targetId, String detail) {
        AuditLog log = new AuditLog();
        log.setUserId(userId);
        log.setAction(action);
        log.setTargetType(targetType);
        log.setTargetId(targetId);
        log.setDetail(detail);
        log.setIp(currentIp());
        auditLogMapper.insert(log);
    }

    private String currentIp() {
        ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs == null) {
            return null;
        }
        HttpServletRequest request = attrs.getRequest();
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
