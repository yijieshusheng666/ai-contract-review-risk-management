package com.aiclm.common;

import java.util.List;

/**
 * 业务异常：携带业务状态码与 HTTP 状态码
 */
public class BizException extends RuntimeException {

    private final int code;
    private final int httpStatus;
    private final List<FieldIssue> issues;

    public BizException(int code, int httpStatus, String message, List<FieldIssue> issues) {
        super(message);
        this.code = code;
        this.httpStatus = httpStatus;
        this.issues = issues;
    }

    public int getCode() {
        return code;
    }

    public int getHttpStatus() {
        return httpStatus;
    }

    public List<FieldIssue> getIssues() {
        return issues;
    }

    public static BizException badRequest(String message) {
        return new BizException(ApiResponse.CODE_BAD_REQUEST, 400, message, null);
    }

    public static BizException validation(List<FieldIssue> issues) {
        return new BizException(ApiResponse.CODE_BAD_REQUEST, 400, "要素校验未通过", issues);
    }

    public static BizException unauthorized(String message) {
        return new BizException(ApiResponse.CODE_UNAUTHORIZED, 401, message, null);
    }

    public static BizException forbidden(String message) {
        return new BizException(ApiResponse.CODE_FORBIDDEN, 403, message, null);
    }

    public static BizException notFound(String message) {
        return new BizException(ApiResponse.CODE_NOT_FOUND, 404, message, null);
    }

    public static BizException conflict(String message) {
        return new BizException(ApiResponse.CODE_CONFLICT, 409, message, null);
    }

    public static BizException error(String message) {
        return new BizException(ApiResponse.CODE_ERROR, 500, message, null);
    }
}
