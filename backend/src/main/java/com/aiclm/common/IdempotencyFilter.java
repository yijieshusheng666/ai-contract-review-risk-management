package com.aiclm.common;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 幂等键过滤器：所有写接口需携带 Idempotency-Key 请求头，重复提交返回首次响应。
 * 本期为单实例内存实现，多实例部署时应替换为 Redis 等共享存储。
 */
@Component
@Order(0) // 由 Spring Security 完成认证和 CORS 处理后再读取用户上下文
public class IdempotencyFilter extends OncePerRequestFilter {

    private static final String HEADER = "Idempotency-Key";
    private static final long TTL_SECONDS = 600;

    private final Map<String, Entry> store = new ConcurrentHashMap<>();

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String method = request.getMethod();
        String uri = request.getRequestURI();
        if (!requiresIdempotency(method, uri)) {
            chain.doFilter(request, response);
            return;
        }
        String key = request.getHeader(HEADER);
        if (key == null || key.isBlank()) {
            writeError(response, 400, ApiResponse.CODE_BAD_REQUEST, "写接口必须携带 Idempotency-Key 请求头");
            return;
        }
        sweep();
        var user = UserContextHolder.require();
        String storeKey = user.getUserId() + "|" + user.getDeptId() + "|" + user.getDataScope()
                + "|" + user.getPermissions() + "|" + method + "|" + uri + "|" + key;
        Entry existing = store.putIfAbsent(storeKey, Entry.inProgress());
        if (existing != null) {
            if (existing.inProgress) {
                writeError(response, 409, ApiResponse.CODE_CONFLICT, "相同幂等键的请求正在处理中，请勿重复提交");
                return;
            }
            response.setStatus(existing.status);
            response.setContentType("application/json;charset=UTF-8");
            response.setHeader("X-Idempotent-Replay", "true");
            response.getWriter().write(existing.body);
            return;
        }
        ContentCachingResponseWrapper wrapper = new ContentCachingResponseWrapper(response);
        try {
            chain.doFilter(request, wrapper);
            String body = new String(wrapper.getContentAsByteArray(), StandardCharsets.UTF_8);
            if (wrapper.getStatus() >= 200 && wrapper.getStatus() < 300) {
                store.put(storeKey, Entry.done(wrapper.getStatus(), body));
            } else {
                store.remove(storeKey);
            }
        } catch (Exception e) {
            store.remove(storeKey);
            throw e;
        } finally {
            wrapper.copyBodyToResponse();
        }
    }

    private boolean requiresIdempotency(String method, String uri) {
        if (!uri.startsWith("/api/")) {
            return false;
        }
        if (!"POST".equals(method) && !"PUT".equals(method) && !"PATCH".equals(method) && !"DELETE".equals(method)) {
            return false;
        }
        // 登录与刷新令牌属于鉴权前置流程
        return !uri.startsWith("/api/auth/");
    }

    private void sweep() {
        Instant now = Instant.now();
        store.entrySet().removeIf(e -> e.getValue().expireAt.isBefore(now));
    }

    private void writeError(HttpServletResponse response, int status, int code, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(JsonUtils.toJson(ApiResponse.fail(code, message, null)));
    }

    private static final class Entry {
        private final boolean inProgress;
        private final int status;
        private final String body;
        private final Instant expireAt;

        private Entry(boolean inProgress, int status, String body) {
            this.inProgress = inProgress;
            this.status = status;
            this.body = body;
            this.expireAt = Instant.now().plusSeconds(TTL_SECONDS);
        }

        static Entry inProgress() {
            return new Entry(true, 0, null);
        }

        static Entry done(int status, String body) {
            return new Entry(false, status, body);
        }
    }
}
