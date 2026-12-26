package com.aiclm.common;

import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.util.List;

/**
 * 全局异常处理：统一返回 code/message/data
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BizException.class)
    public ResponseEntity<ApiResponse<Object>> handleBiz(BizException e) {
        Object data = e.getIssues();
        return ResponseEntity.status(e.getHttpStatus())
                .body(ApiResponse.fail(e.getCode(), e.getMessage(), data));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Object>> handleInvalid(MethodArgumentNotValidException e) {
        List<FieldIssue> issues = e.getBindingResult().getFieldErrors().stream()
                .map(this::toIssue)
                .toList();
        return ResponseEntity.badRequest()
                .body(ApiResponse.fail(ApiResponse.CODE_BAD_REQUEST, "请求参数校验未通过", issues));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<Object>> handleConstraint(ConstraintViolationException e) {
        return ResponseEntity.badRequest()
                .body(ApiResponse.fail(ApiResponse.CODE_BAD_REQUEST, e.getMessage(), null));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiResponse<Object>> handleMissingParam(MissingServletRequestParameterException e) {
        return ResponseEntity.badRequest()
                .body(ApiResponse.fail(ApiResponse.CODE_BAD_REQUEST, "缺少参数：" + e.getParameterName(), null));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Object>> handleUnreadable(HttpMessageNotReadableException e) {
        return ResponseEntity.badRequest()
                .body(ApiResponse.fail(ApiResponse.CODE_BAD_REQUEST, "请求体格式不正确", null));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Object>> handleUpload(MaxUploadSizeExceededException e) {
        return ResponseEntity.badRequest()
                .body(ApiResponse.fail(ApiResponse.CODE_BAD_REQUEST, "上传文件超过 50MB 限制", null));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<Object>> handleDenied(AccessDeniedException e) {
        return ResponseEntity.status(403)
                .body(ApiResponse.fail(ApiResponse.CODE_FORBIDDEN, "无权限执行该操作", null));
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiResponse<Object>> handleAuth(AuthenticationException e) {
        return ResponseEntity.status(401)
                .body(ApiResponse.fail(ApiResponse.CODE_UNAUTHORIZED, "未登录或令牌已失效", null));
    }

    @ExceptionHandler({org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,
            org.springframework.web.bind.MissingRequestHeaderException.class,
            org.springframework.web.multipart.support.MissingServletRequestPartException.class,
            org.springframework.dao.DataIntegrityViolationException.class})
    public ResponseEntity<ApiResponse<Object>> handleBadInput(Exception e) {
        log.warn("参数或数据约束校验失败：{}", e.getClass().getSimpleName());
        return ResponseEntity.badRequest().body(ApiResponse.fail(ApiResponse.CODE_BAD_REQUEST,
                "请检查必填参数、数值范围和是否重复提交", null));
    }

    @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
    public ResponseEntity<ApiResponse<Object>> handleNotFound() {
        return ResponseEntity.status(404).body(ApiResponse.fail(404, "接口不存在", null));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Object>> handleOther(Exception e) {
        log.error("系统异常", e);
        return ResponseEntity.status(500)
                .body(ApiResponse.fail(ApiResponse.CODE_ERROR, "系统内部错误，请联系管理员查看日志", null));
    }

    private FieldIssue toIssue(FieldError error) {
        return new FieldIssue(error.getField(), error.getDefaultMessage());
    }
}
